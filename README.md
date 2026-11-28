# Ame Webcam Widget for Linux

A standalone Qt Quick version of the Needy Streamer Overload webcam widget. It runs as a normal Wayland window, so it works with Niri and other Linux desktop environments without KDE Plasma.

This is an unofficial Linux port inspired by [nsowebcamwidget by incognitoman032](https://github.com/incognitoman032/nsowebcamwidget), originally made for KDE Plasma. It is not affiliated with the original creator or the Needy Streamer Overload rights holders.

## Showcase

[Watch the 34-second Ame widget demo](showcase/ame-widget-showcase.mp4) (1080p, 60 fps).

It keeps the original animated scenes, random scene cycling, headpat interaction and sound, custom cursor, configurable music behavior, and saved settings. Right-click the widget to open settings; middle-drag it to move the borderless window on Wayland. The game cursor replaces the system cursor while the pointer is over Ame. Music always plays in the background by default at 35% volume; focus Ame and press **M** to mute or resume it.

The original artwork and sound files are not included in this repository. To use the widget, download the original project from [its GitHub page](https://github.com/incognitoman032/nsowebcamwidget), then copy its `contents/media` folder into this project as `media/` before building. Keep those original files local; they are not part of this Linux port's public repository. The first launch downloads the background track to your user data directory. If that download fails, Ame still opens without music; rerun `ame` while online to try again.

## Build and run

Install Qt 6 development packages with Quick, Quick Controls, and Multimedia modules, plus CMake and a C++20 compiler. On Arch Linux and CachyOS:

```sh
sudo pacman -S --needed base-devel cmake qt6-base qt6-declarative qt6-multimedia
cp -r /path/to/nsowebcamwidget/contents/media ./media
cmake -S . -B build -DCMAKE_BUILD_TYPE=Release
cmake --build build
./build/ame-webcam-widget
```

To install for the current user:

```sh
cmake --install build --prefix "$HOME/.local"
```

After installation, run `ame` to open the standalone widget. The terminal prompt returns immediately. The first launch downloads the soundtrack; **M** mutes or resumes it while Ame is focused.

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
