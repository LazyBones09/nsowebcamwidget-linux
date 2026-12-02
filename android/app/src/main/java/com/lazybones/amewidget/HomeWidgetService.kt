package com.lazybones.amewidget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.widget.RemoteViews
import java.util.concurrent.Executors

/**
 * Keeps the home screen widget alive the way the original plasmoid is: a scene
 * timer, instant headpat sounds, and the headpat animation. The rules live in
 * [SceneController]; this class wires them to the clock, the sound, and the widget.
 *
 * It holds a low-key notification (Android requires one for anything that keeps
 * running) and does almost nothing while the screen is off.
 */
class HomeWidgetService : Service(), SceneController.Listener, SceneController.Scheduler {

    companion object {
        const val ACTION_PAT = "com.lazybones.amewidget.home.PAT"
        const val ACTION_REFRESH = "com.lazybones.amewidget.home.REFRESH"
        private const val CHANNEL_ID = "ame_home_widget"
        private const val NOTIFICATION_ID = 2

        @Volatile
        var running = false

        @Volatile
        private var instance: HomeWidgetService? = null

        /** Starts the service. Returns false if Android refuses (e.g. from the background). */
        fun start(ctx: Context, action: String? = null): Boolean = try {
            ctx.startForegroundService(Intent(ctx, HomeWidgetService::class.java).setAction(action))
            true
        } catch (e: Exception) {
            false
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, HomeWidgetService::class.java))
        }

        /** Redraws through the running service. Returns false if it isn't running. */
        fun redrawRunning(): Boolean {
            val service = instance ?: return false
            service.handler.post { service.redraw() }
            return true
        }

        /** A tap on the widget. Android lets a widget tap start this service. */
        fun patPending(ctx: Context): PendingIntent =
            PendingIntent.getForegroundService(
                ctx,
                0,
                Intent(ctx, HomeWidgetService::class.java).setAction(ACTION_PAT),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
    }

    private lateinit var prefs: Prefs
    private lateinit var manager: AppWidgetManager
    private val handler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private var controller: SceneController? = null
    private var initialized = false

    // Pictures that are ready to send to the widget. Only touched on the worker thread.
    private val cache = LinkedHashMap<String, RemoteViews>(8, 0.75f, true)

    @Volatile
    private var renderVersion = 0

    // Pat sound: loaded once, so a tap plays it at once. Overlapping taps overlap sounds, as in the original.
    private var soundPool: SoundPool? = null
    private var patSoundId = 0
    private var soundLoaded = false
    private var soundWaiting = false

    private val tasks = HashMap<Int, Runnable>()

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    controller?.setScreenOn(false)
                    worker.execute { cache.clear() } // nobody is looking: free the memory
                }
                Intent.ACTION_SCREEN_ON -> {
                    controller?.setScreenOn(true)
                    warm()
                }
            }
        }
    }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            Prefs.K_CYCLE_INTERVAL -> controller?.onCycleIntervalChanged()
            Prefs.K_PAT_DELAY -> controller?.onPatDelayChanged()
        }
    }

    // ---- lifecycle --------------------------------------------------------

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        manager = AppWidgetManager.getInstance(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundWithNotification()
        if (!HomeWidget.hasWidgets(this) || !AmeMedia.isReady(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        val firstStart = !initialized
        if (firstStart) initialize()
        when (intent?.action) {
            ACTION_PAT -> controller?.onPat()
            ACTION_REFRESH -> redraw()
            else -> if (firstStart) redraw()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) worker.execute { cache.clear() }
    }

    override fun onDestroy() {
        running = false
        instance = null
        handler.removeCallbacksAndMessages(null)
        if (initialized) {
            prefs.sp.unregisterOnSharedPreferenceChangeListener(prefListener)
            try {
                unregisterReceiver(screenReceiver)
            } catch (e: IllegalArgumentException) {
                // Not registered.
            }
        }
        soundPool?.release()
        soundPool = null
        worker.shutdownNow()
        super.onDestroy()
    }

    private fun initialize() {
        initialized = true
        running = true
        instance = this

        val pool = SoundPool.Builder()
            .setMaxStreams(8)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
        pool.setOnLoadCompleteListener { _, _, status ->
            if (status == 0) {
                soundLoaded = true
                if (soundWaiting) {
                    soundWaiting = false
                    playPatNow()
                }
            }
        }
        patSoundId = pool.load(AmeMedia.patSound(this).path, 1)
        soundPool = pool

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenReceiver, filter)
        }
        prefs.sp.registerOnSharedPreferenceChangeListener(prefListener)

        val screenOn = getSystemService(PowerManager::class.java).isInteractive
        controller = SceneController(
            listener = this,
            scheduler = this,
            pickScene = { HomeWidget.randomSceneName(this) },
            patDelayMs = { prefs.patDelayMs.toLong() },
            cycleMs = { prefs.cycleIntervalMs.toLong() }
        ).also { it.start(HomeWidget.currentSceneName(this, prefs), screenOn) }
    }

    // ---- SceneController.Scheduler: timers on the main thread -------------

    override fun postDelayed(task: Int, delayMs: Long, action: () -> Unit) {
        cancel(task)
        val runnable = Runnable {
            tasks.remove(task)
            action()
        }
        tasks[task] = runnable
        handler.postDelayed(runnable, delayMs)
    }

    override fun cancel(task: Int) {
        tasks.remove(task)?.let { handler.removeCallbacks(it) }
    }

    // ---- SceneController.Listener -----------------------------------------

    override fun playPatSound() {
        if (!soundLoaded) {
            soundWaiting = true // first tap right after start: play as soon as the sound is ready
            return
        }
        playPatNow()
    }

    private fun playPatNow() {
        val volume = prefs.patVolume
        if (volume > 0f) soundPool?.play(patSoundId, volume, volume, 1, 0, 1f)
    }

    override fun show(scene: String, persist: Boolean) {
        if (persist) prefs.widgetSprite = scene
        val version = ++renderVersion
        val ids = HomeWidget.widgetIds(this)
        val animate = prefs.widgetAnimate
        val quality = prefs.widgetQuality
        val anywhere = prefs.patAnywhere
        worker.execute {
            for (id in ids) {
                if (version != renderVersion) return@execute // a newer scene replaced this one
                drawScene(id, scene, animate, quality, anywhere)
            }
            if (scene != SceneController.HEADPAT) warmHeadpat(ids, animate, quality, anywhere)
        }
    }

    // ---- drawing (worker thread) ------------------------------------------

    private fun cacheKey(id: Int, scene: String, animate: Boolean, quality: Int, anywhere: Boolean, w: Int, h: Int) =
        "$id|$scene|$animate|$quality|$anywhere|$w|$h"

    private fun drawScene(id: Int, scene: String, animate: Boolean, quality: Int, anywhere: Boolean) {
        val (w, h) = HomeWidget.boxSizePx(this, manager, id)
        val key = cacheKey(id, scene, animate, quality, anywhere, w, h)
        cache[key]?.let {
            try {
                manager.updateAppWidget(id, it)
                return
            } catch (e: Throwable) {
                cache.remove(key)
            }
        }
        val views = HomeWidget.draw(this, manager, id, HomeWidget.spriteFile(this, scene), animate, quality, anywhere)
            ?: return
        cache[key] = views
        trimCache()
    }

    /** Builds the headpat pictures ahead of time so the first tap is fast. */
    private fun warmHeadpat(ids: IntArray, animate: Boolean, quality: Int, anywhere: Boolean) {
        val sprite = HomeWidget.spriteFile(this, SceneController.HEADPAT) ?: return
        for (id in ids) {
            val (w, h) = HomeWidget.boxSizePx(this, manager, id)
            val key = cacheKey(id, SceneController.HEADPAT, animate, quality, anywhere, w, h)
            if (cache.containsKey(key)) continue
            try {
                cache[key] = HomeWidget.buildViews(this, sprite, w, h, HomeWidget.firstStep(animate), quality, anywhere)
                trimCache()
            } catch (e: Throwable) {
                // Built on demand later instead.
            }
        }
    }

    private fun trimCache() {
        val limit = 3 * maxOf(1, HomeWidget.widgetIds(this).size)
        while (cache.size > limit) {
            val oldest = cache.keys.first()
            cache.remove(oldest)
        }
    }

    /** Re-prepares the headpat pictures, e.g. after the screen turns on. */
    private fun warm() {
        val animate = prefs.widgetAnimate
        val quality = prefs.widgetQuality
        val anywhere = prefs.patAnywhere
        val ids = HomeWidget.widgetIds(this)
        worker.execute { warmHeadpat(ids, animate, quality, anywhere) }
    }

    /** Settings or widget size changed: drop prepared pictures and draw the current scene again. */
    private fun redraw() {
        val scene = controller?.current ?: return
        worker.execute { cache.clear() }
        show(scene, persist = false)
    }

    // ---- notification (required for a service that keeps running) ---------

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Ame on your home screen",
            NotificationManager.IMPORTANCE_MIN
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Ame is on your home screen")
            .setContentText("Keeps her animated and ready to pat")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    private fun startForegroundWithNotification() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }
}
