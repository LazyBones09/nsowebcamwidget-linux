# Windows 10/11

A native Qt 6 desktop build of the Ame webcam widget. The window is frameless and stays on top so Ame can sit over other apps. It shares the Linux app's animated scenes, headpat interaction, music controls, and saved settings.

## Requirements

- Windows 10 version 1809 or newer, or Windows 11
- Visual Studio 2022 with the C++ desktop workload
- CMake 3.21 or newer
- Qt 6.5 or newer for MSVC 2022, with Quick, Quick Controls 2, and Multimedia

## Build

Open PowerShell in the repository folder. Set `Qt6_DIR` to the Qt MSVC package's CMake folder, then run:

```powershell
$env:Qt6_DIR = 'C:\Qt\6.8.3\msvc2022_64\lib\cmake\Qt6'
.\windows\build.ps1
```

The executable and Qt runtime files are placed beside the executable in `windows\build`. Visual Studio generators put the executable in `windows\build\Release`; single-configuration generators such as Ninja put it directly in `windows\build`. The build script runs `windeployqt` and includes the MSVC runtime files.

## Media

The original repository does not provide a license for its artwork or sounds, so media is fetched at first setup and is not included in this repository. From the repository folder, run:

```powershell
.\windows\setup-media.ps1
```

The app checks `%APPDATA%\ame-webcam-widget\media` for media. You can pass a different destination to the setup script and point `AME_WIDGET_MEDIA` at that folder before launching.

Music controls: focus the widget and press **M** to mute or resume. While the pointer is over Ame, press **N** for next track or **B** for previous track. Right-click for settings. Drag with the middle mouse button to move the window.

The project is an unofficial fan-made port and is not affiliated with the original creator or the Needy Streamer Overload rights holders.
