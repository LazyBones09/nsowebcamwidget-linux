package com.lazybones.amewidget

import android.content.Context
import android.content.SharedPreferences

/**
 * All widget settings. The app screen writes them; the floating widget service
 * listens for changes, so everything updates live.
 * Defaults match the Linux port (music 35%, headpat 2 s, scene change 20 s).
 */
class Prefs(context: Context) {
    val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("ame_settings", Context.MODE_PRIVATE)

    /** Widget size relative to the original 362x256 widget (0.25 = 25%). */
    var scale: Float
        get() = sp.getFloat(K_SCALE, DEFAULT_SCALE).coerceIn(MIN_SCALE, MAX_SCALE)
        set(v) = sp.edit().putFloat(K_SCALE, v.coerceIn(MIN_SCALE, MAX_SCALE)).apply()

    var musicEnabled: Boolean
        get() = sp.getBoolean(K_MUSIC_ENABLED, true)
        set(v) = sp.edit().putBoolean(K_MUSIC_ENABLED, v).apply()

    var musicMuted: Boolean
        get() = sp.getBoolean(K_MUSIC_MUTED, false)
        set(v) = sp.edit().putBoolean(K_MUSIC_MUTED, v).apply()

    var musicVolume: Float
        get() = sp.getFloat(K_MUSIC_VOLUME, 0.35f).coerceIn(0f, 1f)
        set(v) = sp.edit().putFloat(K_MUSIC_VOLUME, v.coerceIn(0f, 1f)).apply()

    var patVolume: Float
        get() = sp.getFloat(K_PAT_VOLUME, 1.0f).coerceIn(0f, 1f)
        set(v) = sp.edit().putFloat(K_PAT_VOLUME, v.coerceIn(0f, 1f)).apply()

    /** How long the headpat animation stays up, in milliseconds. */
    var patDelayMs: Int
        get() = sp.getInt(K_PAT_DELAY, 2000)
        set(v) = sp.edit().putInt(K_PAT_DELAY, v).apply()

    /** How often the scene changes on its own, in milliseconds. */
    var cycleIntervalMs: Int
        get() = sp.getInt(K_CYCLE_INTERVAL, 20000).coerceAtLeast(MIN_CYCLE_MS)
        set(v) = sp.edit().putInt(K_CYCLE_INTERVAL, v.coerceAtLeast(MIN_CYCLE_MS)).apply()

    /** true = tap anywhere on Ame to pat her; false = only her head, like the desktop widget. */
    var patAnywhere: Boolean
        get() = sp.getBoolean(K_PAT_ANYWHERE, true)
        set(v) = sp.edit().putBoolean(K_PAT_ANYWHERE, v).apply()

    var track: Int
        get() = sp.getInt(K_TRACK, 0)
        set(v) = sp.edit().putInt(K_TRACK, v).apply()

    /** Saved widget position in pixels; -1 means "not placed yet". */
    var posX: Int
        get() = sp.getInt(K_POS_X, -1)
        set(v) = sp.edit().putInt(K_POS_X, v).apply()

    var posY: Int
        get() = sp.getInt(K_POS_Y, -1)
        set(v) = sp.edit().putInt(K_POS_Y, v).apply()

    // ---- home screen widget ----

    /** Animate Ame on the home screen (off = a still picture, which uses less memory). */
    var widgetAnimate: Boolean
        get() = sp.getBoolean(K_WIDGET_ANIMATE, true)
        set(v) = sp.edit().putBoolean(K_WIDGET_ANIMATE, v).apply()

    /** 0 = smooth (most animation steps), 1 = balanced, 2 = sharp (fewer steps, bigger picture). */
    var widgetQuality: Int
        get() = sp.getInt(K_WIDGET_QUALITY, 0).coerceIn(0, 2)
        set(v) = sp.edit().putInt(K_WIDGET_QUALITY, v.coerceIn(0, 2)).apply()

    /** File name of the scene the home screen widget is on (not counting the headpat animation). */
    var widgetSprite: String?
        get() = sp.getString(K_WIDGET_SPRITE, null)
        set(v) = sp.edit().putString(K_WIDGET_SPRITE, v).apply()


    /** The service calls this when it starts or stops so the app screen can refresh. */
    fun notifyState() {
        sp.edit().putLong(K_STATE_TICK, System.nanoTime()).apply()
    }

    companion object {
        const val K_SCALE = "scale"
        const val K_MUSIC_ENABLED = "musicEnabled"
        const val K_MUSIC_MUTED = "musicMuted"
        const val K_MUSIC_VOLUME = "musicVolume"
        const val K_PAT_VOLUME = "patVolume"
        const val K_PAT_DELAY = "patDelayMs"
        const val K_CYCLE_INTERVAL = "cycleIntervalMs"
        const val K_PAT_ANYWHERE = "patAnywhere"
        const val K_TRACK = "track"
        const val K_POS_X = "posX"
        const val K_POS_Y = "posY"
        const val K_STATE_TICK = "stateTick"
        const val K_WIDGET_ANIMATE = "widgetAnimate"
        const val K_WIDGET_QUALITY = "widgetQuality"
        const val K_WIDGET_SPRITE = "widgetSprite"

        const val MIN_SCALE = 0.25f
        const val MAX_SCALE = 1.5f
        const val DEFAULT_SCALE = 0.5f
        const val MIN_CYCLE_MS = 3000
    }
}
