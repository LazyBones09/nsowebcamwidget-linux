# Ame Webcam Widget for Android

An Android version of the Needy Streamer Overload webcam widget. Ame floats over your other apps. Tap her to pat her, drag her to move her, and resize her with a slider or by pinching. All settings are in the app.

This is an unofficial fan-made port inspired by [nsowebcamwidget by incognitoman032](https://github.com/incognitoman032/nsowebcamwidget). It is not affiliated with the original creator or the Needy Streamer Overload rights holders.

> **Status:** The floating widget has been run on a phone and works. The **home screen widget** has been run on a phone; its newest changes (the live service, which makes it behave like the original) have not been run yet. Its GIF reader was tested on a computer against all 33 of Ame's animations (every frame pixel-identical to a reference decoder), but the widget itself has only been checked against the Android API.

## What it does

- **Floating widget** with the original animated scenes, cycling at random.
- **Headpat:** tap Ame to play the pat sound and switch to her headpat animation. After the headpat duration she goes back to what she was doing. By default you can tap anywhere on her; turn that off to pat only her head, like the desktop widget.
- **Move and resize:** drag with one finger to move, pinch with two fingers to resize, or use the size slider (25%–150%).
- **Home screen widget (optional):** Ame can sit on your home screen instead, resizable and always in proportion. See below.
- **Music:** plays in the background at 35% volume by default. Music on/off, mute, and volume are in the app. The notification also has **Mute** and **Hide Ame** buttons.
- **Settings in the app:** widget size, music, mute, music volume, headpat volume, headpat duration, scene change interval, and pat-anywhere. Changes apply to the widget right away.
- **Second track (optional):** use **Add second track** in the app to pick an audio file you have permission to use. **Previous** and **Next** then switch tracks.

## Home screen widget

Ame can also stay on your home screen instead of following you around. It follows the original widget's behavior as closely as Android allows.

1. In the app, tap **Turn Ame into a home screen widget**. This hides the floating Ame and asks your launcher to add the widget. If your launcher doesn't show that prompt, long-press the home screen, choose **Widgets**, and add **Ame Webcam Widget**.
2. **Resize it** by long-pressing the widget and dragging its edges. Ame is always scaled evenly and centered, so she is never squashed or stretched. Her picture is wider than it is tall (about 7:5, close to a 3×2 widget), so a differently shaped widget leaves empty space around her.
3. **Same rules as the original:**
   - The scene changes to a random one every **20 seconds** (the default; set it in the app under Scenes). It pauses while she is being patted and starts a full interval again afterwards.
   - **Every tap** plays the pat sound right away, even if you tap fast, and restarts the pat timer. The first tap switches to the headpat animation; further taps don't reload it.
   - When the pat time runs out (default 2 seconds after your last tap) she **returns to the scene she was on**.
   - With **Pat anywhere** turned off in the app, only her head area reacts to taps, the same zone as the original.
4. The home screen widget uses the same scene timing, headpat duration, and headpat volume settings as the floating Ame.

How it stays responsive: a small background service keeps the pat sound loaded and the pictures ready, so a tap reacts immediately. Android requires such a service to show a notification; it uses the lowest-priority kind, and you can hide it from the notification settings without stopping the service. While the screen is off, the scene timer is paused and the prepared pictures are freed. The service starts when you open the app, tap the widget, or after the phone restarts. If Android refuses to start it in the background, the widget still shows Ame and comes alive the next time you tap it or open the app.

Limits of a home screen widget:
- **No music.** A widget can't hold a music player. Music is part of the floating Ame.
- **The animation is rebuilt from pictures.** Android widgets can't play GIFs, so each animation is cut into up to 48 steps, and the launcher flips through them by itself. Long animations are shortened to loops under 6 seconds. Frames are stored in a 16-bit color format, which halves the memory they need and changes colors by about 3% at most. Ame's pictures have no transparency, so nothing else is lost.
- **Quality choices.** Android limits how many pictures a widget can hold, so there is a trade-off: **Smooth** keeps every animation step at the original picture size, **Sharp** enlarges the picture up to 2× (crisper on big widgets) but keeps only about 12 steps, so motion is choppier, and **Balanced** is in between. **Animate Ame on the home screen** off gives a full-color still picture at the widget's exact size.
- If your launcher refuses an update as too big, the app automatically retries with smaller pictures, and finally a still one.

## Build it (Android Studio)

You need [Android Studio](https://developer.android.com/studio) and an Android 9 (API 28) or newer phone.

1. Open Android Studio, choose **Open**, and select this `android` folder.
2. Wait for "Gradle sync" to finish. The first time it downloads tools, which can take a few minutes. If Studio offers to update the Android Gradle Plugin, you can accept or ignore it.
3. Put the app on your phone, either way:
   - **USB:** on the phone, turn on Developer options and USB debugging, plug it in, and press the green **Run** button in Android Studio.
   - **APK file:** choose **Build → Build Bundle(s) / APK(s) → Build APK(s)**, copy the APK to your phone, and open it. You'll need to allow installing from that source.

## First use

1. Open **Ame Webcam Widget** and tap **Download Ame's media**. This needs internet once (about 6 MB).
2. Tap **Allow display over other apps**, switch the permission on, and go back.
3. Tap **Show Ame**. Allow notifications if asked. Android needs a notification for the widget to keep running.

To hide Ame, use **Hide Ame** in the app or in the notification.

## Media and licensing

The original repository has no license file, so this app does not include Ame's artwork or sounds. On first use it downloads the original project's media from GitHub and stores it privately on your phone, the same way the Linux port does. Get permission from the rights holders before redistributing that media.

## Differences from the Linux widget

| Linux | Android |
|---|---|
| Music modes: off / on hover / while focused / always | On or off, plus mute |
| M, N, B keys | Mute switch and notification button; Previous/Next buttons |
| Custom game cursor | Not applicable on touch |
| "Stop music instead of pausing" | Music pauses and resumes |
| Window moved with middle-drag | Drag with one finger |
| Image scale list (0.5×–4×) | Size slider and pinch |

## Technical notes

- Kotlin, no third-party libraries. Minimum Android 9 (API 28).
- `OverlayService` is a foreground service that draws the widget with `TYPE_APPLICATION_OVERLAY` and runs the pat, scene, and music logic ported from the Linux widget's `Main.qml`.
- `HomeWidgetService` runs the home screen widget live. `SceneController` is a direct port of the original widget's scene and headpat timers (tested on its own with simulated time), `HomeWidget` draws the pictures, and `AmeWidgetProvider` and `BootReceiver` start things up. `GifDecoder` reads a GIF's frames and `FrameSampler` picks which to use, because widgets can only flip between pictures; the launcher does the flipping, so the app does no work while she animates.
- `MainActivity` is the settings screen. It talks to the service through shared preferences, so changes apply live.
- The head-zone geometry and defaults are copied from the Linux port.
