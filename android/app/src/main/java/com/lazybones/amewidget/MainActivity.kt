package com.lazybones.amewidget

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.ProgressBar
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import kotlin.math.roundToInt

/** The settings screen. Every change is saved and applied to the floating widget immediately. */
class MainActivity : Activity() {

    companion object {
        private const val REQ_NOTIFICATIONS = 1
        private const val REQ_IMPORT_TRACK = 2

        @Volatile
        private var downloading = false
    }

    private lateinit var prefs: Prefs
    private val ui = Handler(Looper.getMainLooper())

    private fun <T : View> v(id: Int): T = findViewById(id)

    private val statusText by lazy { v<TextView>(R.id.statusText) }
    private val progress by lazy { v<ProgressBar>(R.id.progress) }
    private val downloadButton by lazy { v<Button>(R.id.downloadButton) }
    private val overlayButton by lazy { v<Button>(R.id.overlayButton) }
    private val toggleButton by lazy { v<Button>(R.id.toggleButton) }
    private val sizeLabel by lazy { v<TextView>(R.id.sizeLabel) }
    private val sizeSeek by lazy { v<SeekBar>(R.id.sizeSeek) }
    private val musicSwitch by lazy { v<Switch>(R.id.musicSwitch) }
    private val muteSwitch by lazy { v<Switch>(R.id.muteSwitch) }
    private val musicVolumeLabel by lazy { v<TextView>(R.id.musicVolumeLabel) }
    private val musicVolumeSeek by lazy { v<SeekBar>(R.id.musicVolumeSeek) }
    private val trackLabel by lazy { v<TextView>(R.id.trackLabel) }
    private val prevButton by lazy { v<Button>(R.id.prevButton) }
    private val nextButton by lazy { v<Button>(R.id.nextButton) }
    private val importButton by lazy { v<Button>(R.id.importButton) }
    private val patAnywhereSwitch by lazy { v<Switch>(R.id.patAnywhereSwitch) }
    private val patVolumeLabel by lazy { v<TextView>(R.id.patVolumeLabel) }
    private val patVolumeSeek by lazy { v<SeekBar>(R.id.patVolumeSeek) }
    private val patDelayLabel by lazy { v<TextView>(R.id.patDelayLabel) }
    private val patDelaySeek by lazy { v<SeekBar>(R.id.patDelaySeek) }
    private val cycleLabel by lazy { v<TextView>(R.id.cycleLabel) }
    private val cycleSeek by lazy { v<SeekBar>(R.id.cycleSeek) }
    private val homeButton by lazy { v<Button>(R.id.homeButton) }
    private val widgetAnimateSwitch by lazy { v<Switch>(R.id.widgetAnimateSwitch) }
    private val widgetQualityGroup by lazy { v<RadioGroup>(R.id.widgetQualityGroup) }

    private val stateListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == Prefs.K_STATE_TICK || key == Prefs.K_MUSIC_MUTED || key == Prefs.K_TRACK) refresh()
    }

    private fun SeekBar.onUserChange(block: (Int) -> Unit) {
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) block(progress)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)

        // Initial control positions from saved settings.
        sizeSeek.progress = (prefs.scale * 100).roundToInt() - 25
        musicSwitch.isChecked = prefs.musicEnabled
        muteSwitch.isChecked = prefs.musicMuted
        musicVolumeSeek.progress = (prefs.musicVolume * 100).roundToInt()
        patAnywhereSwitch.isChecked = prefs.patAnywhere
        patVolumeSeek.progress = (prefs.patVolume * 100).roundToInt()
        patDelaySeek.progress = prefs.patDelayMs / 100
        cycleSeek.progress = prefs.cycleIntervalMs / 1000 - 5
        widgetAnimateSwitch.isChecked = prefs.widgetAnimate
        widgetQualityGroup.check(
            when (prefs.widgetQuality) {
                1 -> R.id.widgetQualityBalanced
                2 -> R.id.widgetQualitySharp
                else -> R.id.widgetQualitySmooth
            }
        )
        updateLabels()

        // Changes.
        sizeSeek.onUserChange { prefs.scale = (it + 25) / 100f; updateLabels() }
        musicVolumeSeek.onUserChange { prefs.musicVolume = it / 100f; updateLabels() }
        patVolumeSeek.onUserChange { prefs.patVolume = it / 100f; updateLabels() }
        patDelaySeek.onUserChange { prefs.patDelayMs = it * 100; updateLabels() }
        cycleSeek.onUserChange { prefs.cycleIntervalMs = (it + 5) * 1000; updateLabels() }
        widgetQualityGroup.setOnCheckedChangeListener { _, checkedId ->
            val quality = when (checkedId) {
                R.id.widgetQualityBalanced -> 1
                R.id.widgetQualitySharp -> 2
                else -> 0
            }
            if (prefs.widgetQuality != quality) {
                prefs.widgetQuality = quality
                Thread { HomeWidget.refresh(this) }.start()
            }
        }
        widgetAnimateSwitch.setOnCheckedChangeListener { _, checked ->
            if (prefs.widgetAnimate != checked) {
                prefs.widgetAnimate = checked
                Thread { HomeWidget.refresh(this) }.start()
            }
        }
        musicSwitch.setOnCheckedChangeListener { _, checked -> prefs.musicEnabled = checked }
        muteSwitch.setOnCheckedChangeListener { _, checked -> prefs.musicMuted = checked }
        patAnywhereSwitch.setOnCheckedChangeListener { _, checked ->
            if (prefs.patAnywhere != checked) {
                prefs.patAnywhere = checked
                Thread { HomeWidget.refresh(this) }.start() // the home screen widget's tap area follows this
            }
        }

        downloadButton.setOnClickListener { startDownload() }
        overlayButton.setOnClickListener {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        }
        toggleButton.setOnClickListener { toggleWidget() }
        homeButton.setOnClickListener { turnIntoHomeWidget() }
        prevButton.setOnClickListener { changeTrack(-1) }
        nextButton.setOnClickListener { changeTrack(1) }
        importButton.setOnClickListener {
            val pick = Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("audio/*")
            startActivityForResult(pick, REQ_IMPORT_TRACK)
        }
    }

    override fun onResume() {
        super.onResume()
        prefs.sp.registerOnSharedPreferenceChangeListener(stateListener)
        refresh()
        // Opening the app is a safe moment to bring the home screen widget to life.
        if (HomeWidget.hasWidgets(this) && AmeMedia.isReady(this) && !HomeWidgetService.running) {
            HomeWidgetService.start(this)
        }
    }

    override fun onPause() {
        prefs.sp.unregisterOnSharedPreferenceChangeListener(stateListener)
        super.onPause()
    }

    private fun updateLabels() {
        sizeLabel.text = "Widget size: ${(prefs.scale * 100).roundToInt()}%"
        musicVolumeLabel.text = "Music volume: ${(prefs.musicVolume * 100).roundToInt()}%"
        patVolumeLabel.text = "Headpat volume: ${(prefs.patVolume * 100).roundToInt()}%"
        patDelayLabel.text = "Headpat duration: ${prefs.patDelayMs / 1000.0} s"
        cycleLabel.text = "Scene changes every ${prefs.cycleIntervalMs / 1000} s (floating Ame and home screen)"
    }

    /** Refreshes everything that depends on state outside this screen. */
    private fun refresh() {
        val ready = AmeMedia.isReady(this)
        val overlayOk = Settings.canDrawOverlays(this)

        statusText.text = when {
            downloading -> "Downloading Ame's media…"
            ready -> "Ame's media is installed."
            else -> "Ame's artwork and sounds need to be downloaded once (about 6 MB)."
        }
        progress.visibility = if (downloading) View.VISIBLE else View.GONE
        downloadButton.visibility = if (ready || downloading) View.GONE else View.VISIBLE
        overlayButton.visibility = if (overlayOk) View.GONE else View.VISIBLE
        toggleButton.isEnabled = ready && overlayOk
        toggleButton.text = if (OverlayService.running) "Hide Ame" else "Show Ame"

        if (muteSwitch.isChecked != prefs.musicMuted) muteSwitch.isChecked = prefs.musicMuted

        val tracks = AmeMedia.musicTracks(this)
        if (tracks.isEmpty()) {
            trackLabel.text = "No music track found yet"
        } else {
            val index = prefs.track.mod(tracks.size)
            trackLabel.text = "Track ${index + 1} of ${tracks.size}"
        }
        val canSwitch = tracks.size >= 2
        prevButton.isEnabled = canSwitch
        nextButton.isEnabled = canSwitch
        importButton.isEnabled = ready
        homeButton.isEnabled = ready
    }

    private fun startDownload() {
        if (downloading) return
        downloading = true
        refresh()
        Thread {
            var error: String? = null
            try {
                MediaDownloader.download(this) { count ->
                    ui.post { statusText.text = "Downloading Ame's media… $count files" }
                }
            } catch (e: Exception) {
                error = e.message ?: e.javaClass.simpleName
            }
            if (error == null) {
                HomeWidget.refresh(this)
                if (HomeWidget.hasWidgets(this)) HomeWidgetService.start(this)
            }
            ui.post {
                downloading = false
                refresh()
                if (error != null) {
                    statusText.text = "Download failed: $error. Check your connection and try again."
                }
            }
        }.start()
    }

    private fun toggleWidget() {
        val serviceIntent = Intent(this, OverlayService::class.java)
        if (OverlayService.running) {
            stopService(serviceIntent)
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFICATIONS)
        }
        startForegroundService(serviceIntent)
    }

    /** Hides the floating Ame and puts her on the home screen instead. */
    private fun turnIntoHomeWidget() {
        if (!AmeMedia.isReady(this)) {
            Toast.makeText(this, "Download Ame's media first", Toast.LENGTH_SHORT).show()
            return
        }
        if (OverlayService.running) stopService(Intent(this, OverlayService::class.java))
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFICATIONS)
        }

        val manager = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, AmeWidgetProvider::class.java)
        when {
            manager.getAppWidgetIds(provider).isNotEmpty() -> {
                HomeWidgetService.start(this)
                Toast.makeText(this, "Floating Ame is hidden. Ame is already on your home screen.", Toast.LENGTH_LONG).show()
            }
            manager.isRequestPinAppWidgetSupported ->
                manager.requestPinAppWidget(provider, null, null)
            else ->
                Toast.makeText(
                    this,
                    "Long-press your home screen, choose Widgets, then add Ame Webcam Widget.",
                    Toast.LENGTH_LONG
                ).show()
        }
    }

    private fun changeTrack(direction: Int) {
        val count = AmeMedia.musicTracks(this).size
        if (count < 2) return
        prefs.track = (prefs.track + direction).mod(count)
        refresh()
    }

    @Deprecated("Fine for a plain Activity; avoids adding AndroidX just for this.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_IMPORT_TRACK || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            val target = AmeMedia.secondTrack(this)
            target.parentFile?.mkdirs()
            val input = contentResolver.openInputStream(uri) ?: throw java.io.IOException("could not open the file")
            input.use { source -> target.outputStream().use { source.copyTo(it) } }
            Toast.makeText(this, "Second track added", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Couldn't add the track: ${e.message}", Toast.LENGTH_LONG).show()
        }
        refresh()
    }
}
