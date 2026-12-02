package com.lazybones.amewidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.View
import android.widget.RemoteViews
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Draws Ame on the home screen. A widget can't run a GIF, so each animation is cut
 * into frames that the launcher flips through by itself. The picture is always scaled
 * uniformly and centered, so resizing the widget never squashes or stretches her.
 * The live behavior (scene timer, headpat) is in [HomeWidgetService].
 */
object HomeWidget {
    private const val BASE_WIDTH = 362f
    private const val BASE_HEIGHT = 256f
    private const val MAX_TICKS = 48

    // Per quality setting (smooth, balanced, sharp): how many different pictures to
    // keep per loop, and how far the picture may be enlarged beyond its original size.
    private val QUALITY_FRAMES = intArrayOf(48, 24, 12)
    private val QUALITY_MAX_SCALE = floatArrayOf(1.0f, 1.5f, 2.0f)

    // Share of the launcher's picture memory limit to use, tried in order. If the
    // launcher refuses an update as too big, the next smaller share is used; 0.0 = still picture.
    private val BUDGET_STEPS = doubleArrayOf(0.7, 0.4, 0.2, 0.0)

    // ---- widgets on the home screen --------------------------------------

    fun widgetIds(ctx: Context): IntArray =
        AppWidgetManager.getInstance(ctx)
            .getAppWidgetIds(ComponentName(ctx, AmeWidgetProvider::class.java))

    fun hasWidgets(ctx: Context): Boolean = widgetIds(ctx).isNotEmpty()

    /** The space the launcher gives this widget, in pixels. */
    fun boxSizePx(ctx: Context, mgr: AppWidgetManager, id: Int): Pair<Int, Int> {
        val options = mgr.getAppWidgetOptions(id)
        val landscape = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        fun dp(key: String, fallback: Int): Int = options.getInt(key, 0).let { if (it > 0) it else fallback }
        val widthDp = if (landscape) dp(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 180)
        else dp(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180)
        val heightDp = if (landscape) dp(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 128)
        else dp(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 128)
        val density = ctx.resources.displayMetrics.density
        return Pair(
            (widthDp * density).roundToInt().coerceAtLeast(1),
            (heightDp * density).roundToInt().coerceAtLeast(1)
        )
    }

    // ---- scenes ----------------------------------------------------------

    fun spriteFile(ctx: Context, name: String?): File? =
        name?.let { File(AmeMedia.root(ctx), "ame_sprites/$it") }?.takeIf { it.isFile }

    /** A random scene, chosen the way the original does: any animation, repeats allowed. */
    fun randomSceneName(ctx: Context): String? =
        AmeMedia.spriteFiles(ctx).randomOrNull()?.name

    /** The saved scene, or a random one the first time. */
    fun currentSceneName(ctx: Context, prefs: Prefs): String? {
        val saved = prefs.widgetSprite
        if (spriteFile(ctx, saved) != null) return saved
        val pick = randomSceneName(ctx)
        prefs.widgetSprite = pick
        return pick
    }

    // ---- drawing ---------------------------------------------------------

    /**
     * Draws [sprite] on one widget, trying smaller picture sizes if the launcher refuses
     * the update as too big. Returns the views the launcher accepted, or null. Blocking.
     */
    fun draw(
        ctx: Context,
        mgr: AppWidgetManager,
        id: Int,
        sprite: File?,
        animate: Boolean,
        quality: Int,
        patAnywhere: Boolean
    ): RemoteViews? {
        val (boxW, boxH) = boxSizePx(ctx, mgr, id)
        val steps = if (animate) BUDGET_STEPS.toList() else listOf(0.0)
        for (step in steps) {
            try {
                val views = buildViews(ctx, sprite, boxW, boxH, step, quality, patAnywhere)
                mgr.updateAppWidget(id, views)
                return views
            } catch (e: Throwable) {
                // Too big for the launcher, or out of memory: try a smaller share.
            }
        }
        return null
    }

    /** Plain redraw of the saved scene, used when the live service isn't running. Blocking. */
    fun render(ctx: Context, ids: IntArray = widgetIds(ctx)) {
        if (ids.isEmpty()) return
        val prefs = Prefs(ctx)
        val sprite = spriteFile(ctx, currentSceneName(ctx, prefs))
        val mgr = AppWidgetManager.getInstance(ctx)
        for (id in ids) draw(ctx, mgr, id, sprite, prefs.widgetAnimate, prefs.widgetQuality, prefs.patAnywhere)
    }

    /** Redraws after a settings change: through the live service if it is running. Blocking. */
    fun refresh(ctx: Context) {
        if (!HomeWidgetService.redrawRunning()) render(ctx)
    }

    /** The first (largest) picture-memory step; used to prepare views ahead of time. */
    fun firstStep(animate: Boolean): Double = if (animate) BUDGET_STEPS[0] else 0.0

    fun buildViews(
        ctx: Context,
        sprite: File?,
        boxW: Int,
        boxH: Int,
        budgetShare: Double,
        quality: Int,
        patAnywhere: Boolean
    ): RemoteViews {
        val views = RemoteViews(ctx.packageName, R.layout.widget_ame)
        views.setViewVisibility(R.id.tapLayer, View.GONE)
        if (sprite == null) return views // the layout shows Ame's icon until media is downloaded

        // Taps. Like the original, "head only" limits the tap to her head area.
        val pat = HomeWidgetService.patPending(ctx)
        if (patAnywhere) {
            views.setOnClickPendingIntent(R.id.widgetRoot, pat)
        } else {
            val fit = min(boxW / BASE_WIDTH, boxH / BASE_HEIGHT)
            val padX = ((boxW - BASE_WIDTH * fit) / 2f).roundToInt().coerceAtLeast(0)
            val padY = ((boxH - BASE_HEIGHT * fit) / 2f).roundToInt().coerceAtLeast(0)
            views.setViewVisibility(R.id.tapLayer, View.VISIBLE)
            views.setViewPadding(R.id.tapLayer, padX, padY, padX, padY)
            views.setOnClickPendingIntent(R.id.headZone, pat)
        }

        val frames = buildFrames(ctx, sprite, boxW, boxH, budgetShare, quality)
        if (frames.size > 1) {
            views.setViewVisibility(R.id.widgetStill, View.GONE)
            views.setViewVisibility(R.id.widgetFlipper, View.VISIBLE)
            views.removeAllViews(R.id.widgetFlipper)
            for (frame in frames) {
                val child = RemoteViews(ctx.packageName, R.layout.widget_frame)
                child.setImageViewBitmap(R.id.frameImage, frame)
                views.addView(R.id.widgetFlipper, child)
            }
        } else {
            views.setViewVisibility(R.id.widgetFlipper, View.GONE)
            views.setViewVisibility(R.id.widgetStill, View.VISIBLE)
            views.setImageViewBitmap(R.id.widgetStill, frames[0])
        }
        return views
    }

    private fun scaledSize(info: GifInfo, scale: Float): Pair<Int, Int> = Pair(
        (info.width * scale).roundToInt().coerceAtLeast(1),
        (info.height * scale).roundToInt().coerceAtLeast(1)
    )

    /**
     * Makes one picture. Animated frames use the 16-bit format (half the memory; Ame's
     * pictures have no transparency and few colors, so it looks the same); a still
     * picture uses full color. Scaling is nearest-neighbor to keep pixel art crisp.
     */
    private fun frameBitmap(argb: IntArray, info: GifInfo, scale: Float, config: Bitmap.Config): Bitmap {
        val source = Bitmap.createBitmap(argb, info.width, info.height, Bitmap.Config.ARGB_8888)
        val (w, h) = scaledSize(info, scale)
        if (config == Bitmap.Config.ARGB_8888 && w == info.width && h == info.height) return source
        val result = Bitmap.createBitmap(w, h, config)
        Canvas(result).drawBitmap(source, Rect(0, 0, info.width, info.height), Rect(0, 0, w, h), Paint())
        source.recycle()
        return result
    }

    /**
     * Returns one bitmap per tick of the loop (repeated ticks reuse the same bitmap
     * object, so the launcher only stores each distinct picture once). A single
     * bitmap means a still picture.
     */
    private fun buildFrames(
        ctx: Context,
        file: File,
        boxW: Int,
        boxH: Int,
        budgetShare: Double,
        quality: Int
    ): List<Bitmap> {
        val data = file.readBytes()
        val info = GifDecoder.readInfo(data)
        if (info.delaysMs.isEmpty()) throw GifException("the animation has no frames")
        // One uniform scale for both directions keeps her proportions.
        val fit = min(boxW.toFloat() / info.width, boxH.toFloat() / info.height)

        if (budgetShare <= 0.0 || info.delaysMs.size == 1) {
            var still: Bitmap? = null
            val scale = fit.coerceIn(0.2f, 3f)
            GifDecoder.decode(data) { _, argb ->
                still = frameBitmap(argb, info, scale, Bitmap.Config.ARGB_8888)
                false
            }
            return listOf(still ?: throw GifException("could not read the first frame"))
        }

        // The launcher accepts at most about 6 bytes per screen pixel of pictures per
        // widget update; use a share of that and size the frames to fit it.
        val dm = ctx.resources.displayMetrics
        val budget = budgetShare * 6.0 * dm.widthPixels * dm.heightPixels
        val bytesPerPixel = 2.0 // RGB_565
        val q = quality.coerceIn(0, 2)
        val wanted = min(QUALITY_FRAMES[q], info.delaysMs.size)
        val byBudget = sqrt(budget / (wanted.toDouble() * info.width * info.height * bytesPerPixel)).toFloat()
        val scale = minOf(fit, QUALITY_MAX_SCALE[q], byBudget).coerceAtLeast(0.2f)
        val (w, h) = scaledSize(info, scale)
        val maxUnique = (budget / (w.toDouble() * h * bytesPerPixel)).toInt().coerceIn(4, 48)

        val plan = FrameSampler.plan(info.delaysMs, MAX_TICKS, maxUnique)
        val needed = plan.toSet()
        val lastNeeded = needed.max()
        val byIndex = HashMap<Int, Bitmap>()
        GifDecoder.decode(data) { i, argb ->
            if (i in needed) byIndex[i] = frameBitmap(argb, info, scale, Bitmap.Config.RGB_565)
            i < lastNeeded
        }
        return plan.map { byIndex[it] ?: throw GifException("missing frame $it") }
    }
}
