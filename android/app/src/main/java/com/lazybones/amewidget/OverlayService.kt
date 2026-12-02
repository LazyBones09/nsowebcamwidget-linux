package com.lazybones.amewidget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.ImageDecoder
import android.graphics.PixelFormat
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * Keeps Ame floating over other apps. This is a port of the behavior in the
 * Linux widget's Main.qml: random scene cycling, headpat (sound + animation swap +
 * timed return), and background music with mute and volume.
 */
class OverlayService : Service(), AmeWidgetView.Listener {

    companion object {
        @Volatile
        var running = false

        const val ACTION_STOP = "com.lazybones.amewidget.action.STOP"
        const val ACTION_TOGGLE_MUTE = "com.lazybones.amewidget.action.TOGGLE_MUTE"

        // The original widget is 362 x 256; the app scales this.
        const val BASE_WIDTH_DP = 362f
        const val BASE_HEIGHT_DP = 256f

        // Ame's head area from the original widget, as fractions of the scene.
        private const val HEAD_LEFT = 106f / 362f
        private const val HEAD_RIGHT = (106f + 153f) / 362f
        private const val HEAD_TOP = 20f / 256f
        private const val HEAD_BOTTOM = (20f + 89f) / 256f

        private const val CHANNEL_ID = "ame_widget"
        private const val NOTIFICATION_ID = 1
    }

    private lateinit var prefs: Prefs
    private lateinit var windowManager: WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private val decoder = Executors.newSingleThreadExecutor()

    private var widget: AmeWidgetView? = null
    private var params: WindowManager.LayoutParams? = null
    private var liveScale = Prefs.DEFAULT_SCALE

    // Scene state (mirrors the QML properties of the same names).
    private var sprites: List<File> = emptyList()
    private var currentSprite: File? = null
    private var previousSprite: File? = null
    private var isPatted = false
    private var hasBeenPatted = false

    // Audio.
    private var soundPool: SoundPool? = null
    private var patSoundId = 0
    private var player: MediaPlayer? = null
    private var playerReady = false

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        onPrefChanged(key)
    }

    private val cycleRunnable = Runnable {
        if (!isPatted) loadSprite(randomSprite())
        scheduleCycle()
    }

    private val patEndRunnable = Runnable {
        isPatted = false
        hasBeenPatted = false
        previousSprite?.let { loadSprite(it) }
        scheduleCycle()
    }

    // ---- lifecycle --------------------------------------------------------

    override fun onCreate() {
        super.onCreate()
        running = true
        prefs = Prefs(this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        prefs.sp.registerOnSharedPreferenceChangeListener(prefListener)
        prefs.notifyState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundWithNotification()
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_MUTE -> {
                prefs.musicMuted = !prefs.musicMuted
                return START_NOT_STICKY
            }
        }
        if (widget == null) {
            if (!Settings.canDrawOverlays(this) || !AmeMedia.isReady(this)) {
                stopSelf()
                return START_NOT_STICKY
            }
            showWidget()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applySize(liveScale)
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        prefs.sp.unregisterOnSharedPreferenceChangeListener(prefListener)
        widget?.let {
            try {
                windowManager.removeView(it)
            } catch (e: IllegalArgumentException) {
                // Already gone.
            }
        }
        widget = null
        releasePlayer()
        soundPool?.release()
        soundPool = null
        decoder.shutdownNow()
        prefs.notifyState()
        super.onDestroy()
    }

    // ---- window -----------------------------------------------------------

    private fun sizePx(scale: Float): Pair<Int, Int> {
        val density = resources.displayMetrics.density
        val w = (BASE_WIDTH_DP * scale * density).roundToInt().coerceAtLeast(1)
        val h = (BASE_HEIGHT_DP * scale * density).roundToInt().coerceAtLeast(1)
        return Pair(w, h)
    }

    private fun showWidget() {
        sprites = AmeMedia.spriteFiles(this)
        soundPool = SoundPool.Builder()
            .setMaxStreams(4)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
            .also { patSoundId = it.load(AmeMedia.patSound(this).path, 1) }

        val view = AmeWidgetView(this, this)
        widget = view

        liveScale = prefs.scale
        val (w, h) = sizePx(liveScale)
        val lp = WindowManager.LayoutParams(
            w,
            h,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        val dm = resources.displayMetrics
        lp.x = if (prefs.posX >= 0) prefs.posX else dm.widthPixels - w - (16 * dm.density).toInt()
        lp.y = if (prefs.posY >= 0) prefs.posY else (dm.heightPixels * 0.2f).toInt()
        clamp(lp)
        params = lp
        windowManager.addView(view, lp)

        loadSprite(randomSprite())
        scheduleCycle()
        loadTrack()
    }

    private fun clamp(lp: WindowManager.LayoutParams) {
        val dm = resources.displayMetrics
        lp.x = lp.x.coerceIn(0, maxOf(0, dm.widthPixels - lp.width))
        lp.y = lp.y.coerceIn(0, maxOf(0, dm.heightPixels - lp.height))
    }

    private fun updateLayout() {
        val view = widget ?: return
        val lp = params ?: return
        try {
            windowManager.updateViewLayout(view, lp)
        } catch (e: IllegalArgumentException) {
            // View was removed.
        }
    }

    private fun applySize(scale: Float) {
        val lp = params ?: return
        val (w, h) = sizePx(scale)
        lp.width = w
        lp.height = h
        clamp(lp)
        updateLayout()
    }

    // ---- touch callbacks --------------------------------------------------

    override fun onTap(fx: Float, fy: Float) {
        val inHead = fx in HEAD_LEFT..HEAD_RIGHT && fy in HEAD_TOP..HEAD_BOTTOM
        if (prefs.patAnywhere || inHead) pat()
    }

    override fun onMove(dx: Int, dy: Int) {
        val lp = params ?: return
        lp.x += dx
        lp.y += dy
        clamp(lp)
        updateLayout()
    }

    override fun onMoveEnd() {
        val lp = params ?: return
        prefs.posX = lp.x
        prefs.posY = lp.y
    }

    override fun onScaleBy(factor: Float) {
        liveScale = (liveScale * factor).coerceIn(Prefs.MIN_SCALE, Prefs.MAX_SCALE)
        applySize(liveScale)
    }

    override fun onScaleEnd() {
        prefs.scale = liveScale
        onMoveEnd()
    }

    // ---- scenes and headpat ----------------------------------------------

    private fun randomSprite(): File = sprites.random()

    private fun scheduleCycle() {
        handler.removeCallbacks(cycleRunnable)
        if (!isPatted) handler.postDelayed(cycleRunnable, prefs.cycleIntervalMs.toLong())
    }

    private fun loadSprite(file: File) {
        currentSprite = file
        try {
            decoder.execute {
                val drawable: Drawable? = try {
                    ImageDecoder.decodeDrawable(ImageDecoder.createSource(file))
                } catch (e: Exception) {
                    null
                }
                handler.post {
                    if (drawable == null || currentSprite != file) return@post
                    val view = widget ?: return@post
                    (view.image.drawable as? AnimatedImageDrawable)?.stop()
                    drawable.setFilterBitmap(false) // pixel art, like "smooth: false" in the QML
                    view.image.setImageDrawable(drawable)
                    if (drawable is AnimatedImageDrawable) {
                        drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                        drawable.start()
                    }
                }
            }
        } catch (e: java.util.concurrent.RejectedExecutionException) {
            // Service is shutting down.
        }
    }

    private fun pat() {
        playPatSound()
        if (!isPatted) previousSprite = currentSprite
        if (!hasBeenPatted) loadSprite(AmeMedia.headpatSprite(this))
        hasBeenPatted = true
        isPatted = true
        handler.removeCallbacks(cycleRunnable)
        handler.removeCallbacks(patEndRunnable)
        handler.postDelayed(patEndRunnable, prefs.patDelayMs.toLong())
    }

    private fun playPatSound() {
        val v = prefs.patVolume
        if (v > 0f) soundPool?.play(patSoundId, v, v, 1, 0, 1f)
    }

    // ---- music ------------------------------------------------------------

    private fun releasePlayer() {
        playerReady = false
        try {
            player?.release()
        } catch (e: Exception) {
            // Ignore.
        }
        player = null
    }

    private fun loadTrack() {
        releasePlayer()
        val tracks = AmeMedia.musicTracks(this)
        if (tracks.isEmpty()) return
        val file = tracks[prefs.track.mod(tracks.size)]
        val p = MediaPlayer()
        try {
            p.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            p.setDataSource(file.path)
            p.isLooping = true
            p.setOnPreparedListener {
                playerReady = true
                applyMusicState()
            }
            p.setOnErrorListener { _, _, _ ->
                playerReady = false
                true
            }
            p.prepareAsync()
            player = p
        } catch (e: Exception) {
            p.release()
        }
    }

    /** Play when music is on and not muted; pause otherwise. Volume applies live. */
    private fun applyMusicState() {
        val p = player ?: return
        if (!playerReady) return
        try {
            val v = prefs.musicVolume
            p.setVolume(v, v)
            val shouldPlay = prefs.musicEnabled && !prefs.musicMuted
            if (shouldPlay && !p.isPlaying) {
                p.start()
            } else if (!shouldPlay && p.isPlaying) {
                p.pause()
            }
        } catch (e: Exception) {
            // Player in a bad state; the next track change recreates it.
        }
    }

    // ---- settings changes from the app screen -----------------------------

    private fun onPrefChanged(key: String?) {
        when (key) {
            Prefs.K_SCALE -> {
                liveScale = prefs.scale
                applySize(liveScale)
            }
            Prefs.K_MUSIC_VOLUME, Prefs.K_MUSIC_ENABLED -> applyMusicState()
            Prefs.K_MUSIC_MUTED -> {
                applyMusicState()
                updateNotification()
            }
            Prefs.K_TRACK -> loadTrack()
            Prefs.K_CYCLE_INTERVAL -> if (widget != null) scheduleCycle()
            Prefs.K_PAT_DELAY -> if (isPatted) {
                handler.removeCallbacks(patEndRunnable)
                handler.postDelayed(patEndRunnable, prefs.patDelayMs.toLong())
            }
        }
    }

    // ---- notification (required for a foreground service) ----------------

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Ame widget",
            NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun servicePending(action: String, requestCode: Int): PendingIntent =
        PendingIntent.getService(
            this,
            requestCode,
            Intent(this, OverlayService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val icon = Icon.createWithResource(this, R.drawable.ic_notification)
        val muteLabel = if (prefs.musicMuted) "Unmute" else "Mute"
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Ame is on your screen")
            .setContentText("Tap for settings")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(icon, muteLabel, servicePending(ACTION_TOGGLE_MUTE, 1)).build())
            .addAction(Notification.Action.Builder(icon, "Hide Ame", servicePending(ACTION_STOP, 2)).build())
            .build()
    }

    private fun startForegroundWithNotification() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification() {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
    }
}
