# Ame Webcam Widget for Linux

## Windows 10 and 11

The shared Qt app also has a Windows build. See [windows/README.md](windows/README.md) for requirements, build instructions, and media setup. You can download a ready-to-run x64 build from the [Actions tab](https://github.com/LazyBones09/nsowebcamwidget-linux/actions): open the latest successful **Windows build** run and download its artifact.

A standalone Qt Quick version of the Needy Streamer Overload webcam widget. It runs as a normal Wayland window, so it works with Niri and other Linux desktop environments without KDE Plasma.

This is an unofficial Linux port inspired by [nsowebcamwidget by incognitoman032](https://github.com/incognitoman032/nsowebcamwidget), originally made for KDE Plasma. It is not affiliated with the original creator or the Needy Streamer Overload rights holders.

It keeps the original animated scenes, random scene cycling, headpat interaction and sound, custom cursor, configurable music behavior, and saved settings. Right-click the widget to open settings; middle-drag it to move the borderless window on Wayland. The game cursor replaces the system cursor while the pointer is over Ame.

Music plays in the background by default at 35% volume. Focus Ame and press **M** to mute or resume. With the pointer over Ame, press **N** for the next track or **B** for the previous track. Ame must have keyboard focus for these shortcuts.

On first launch, `ame` downloads the original widget's artwork, cursor, and headpat sound directly from [the original project](https://github.com/incognitoman032/nsowebcamwidget) into your user data folder. Nothing from that media folder is stored in this repository. This needs an internet connection once; you can also run `scripts/setup-media.sh` yourself. The first launch also downloads the background music. The optional second track is not included here. To use it, copy an MP3 you have permission to use to `other/internet_angel.mp3` inside your Ame media folder, usually `~/.local/share/ame-webcam-widget/media/other/`.

## Android version

There is also a version for Android phones, in the [`android`](android/) folder. Ame can float over your other apps or sit on your home screen as a widget you can resize, and every setting (size, music, mute, volume, headpat, scene timing) is in the app. Tap her to pat her. It is also an unofficial fan-made port.

**Download:** get the latest APK from the [Releases page](https://github.com/LazyBones09/nsowebcamwidget-linux/releases/latest), open it on your phone, and allow installing from your browser or file manager when Android asks. See [android/README.md](android/README.md) for how to use it and how to build it yourself. Like the Linux version, it downloads Ame's artwork and sounds from [the original project](https://github.com/incognitoman032/nsowebcamwidget) on first use instead of including them.

## Showcase

[Watch the 34-second Ame widget demo](showcase/ame-widget-showcase.mp4) (1080p, 60 fps).

https://github.com/user-attachments/assets/e5cdfe16-6455-4795-814b-9cddfd8dcf4e

## Install and run

On Arch Linux or CachyOS, download this repository using **Code → Download ZIP**, extract it, and open a terminal in the extracted folder. Then run:

```sh
bash install.sh
```

The installer asks for your password to install the required packages, then builds and installs Ame for your user. After it finishes, start the widget with:

```sh
ame
```

The first launch downloads the artwork and first soundtrack. It needs an internet connection. On other Linux distributions, install CMake, a C++20 compiler, Qt 6 with Quick, Quick Controls, and Multimedia, plus `curl` and `tar`; then run `bash install.sh` from the extracted folder.

Music controls: focus Ame and press **M** to mute or resume. With the pointer over Ame, press **N** for the next track or **B** for the previous track. The second track is optional; put an MP3 you have permission to use at `~/.local/share/ame-webcam-widget/media/other/internet_angel.mp3`.

## Niri

Add the supplied rule to `~/.config/niri/config.kdl` (or include `~/.local/share/ame-webcam-widget/ame-webcam-widget-niri.kdl` after installing under `~/.local`):

```kdl
window-rule {
    match app-id="^ame-webcam-widget$"
    open-floating true
    open-focused true
    default-column-width { fixed 362; }
    default-window-height { fixed 256; }
}
```

Reload Niri's configuration. Use middle-drag on Ame to move the floating window. Niri controls the window's placement and stacking. You can set a default floating position in your own Niri config if you want it to open at a particular place.

## Other Linux desktops

The app uses standard Qt 6 Wayland/X11 windows and does not depend on KDE. Compositors that support floating-window rules can use the same app ID, `ame-webcam-widget`, to make it float automatically. The install provides a desktop launcher. Original artwork and sound files are not bundled; see the media setup instructions above.

## Settings

- Music off, on hover, while focused, or always in the background
- Image scale and custom cursor size
- Headpat and music volume
- Pause or restart music when it stops
- Headpat duration and scene cycling interval

Settings are saved for the current user through Qt's standard settings store. The upstream repository has no license file. This repository does not grant permission to reuse the original project's code or media.

## Credits and media

- Original KDE Plasma widget and Ame artwork/sound effects: [incognitoman032/nsowebcamwidget](https://github.com/incognitoman032/nsowebcamwidget)
- Needy Streamer Overload is owned by its respective rights holders. This is an unofficial fan-made Linux port.

The original GitHub repository does not include a license file. This Linux port does not include the original artwork or sound files. Get permission from the relevant rights holders before redistributing those materials.
