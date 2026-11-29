import QtQuick
import QtQuick.Controls
import QtQuick.Window
import Qt.labs.folderlistmodel
import Qt.labs.settings
import QtMultimedia

Window {
    id: root

    width: 362
    height: 256
    minimumWidth: 181
    minimumHeight: 128
    visible: true
    title: "Ame Webcam"
    color: "transparent"
    flags: Qt.Window | Qt.FramelessWindowHint

    readonly property real scaleFactor: preferences.scale
    readonly property int cursorScale: preferences.cursorScale
    readonly property int musicStyle: preferences.musicMode
    readonly property real patVolume: preferences.patVolume
    readonly property real musicVolume: preferences.musicLevel
    readonly property var musicTracks: musicSources
    readonly property bool musicStop: preferences.musicStop
    readonly property bool musicMuted: preferences.musicMuted
    readonly property int patDelay: preferences.patDelay
    readonly property int cycleInterval: preferences.cycleInterval
    readonly property bool windowActive: active

    property url normalCursor: mediaRoot + "/other/cursor.png"
    property url patCursor: mediaRoot + "/other/cursor_hand.png"
    property url rootCursorSource: normalCursor
    property bool mouseInside: false
    property bool isPatted: false
    property bool hasBeenPatted: false
    property int currentTrack: 0
    property string previousGif: ""
    property var gifList: []
    property var soundPool: []
    property int remainingTime: cycleInterval

    Settings {
        id: preferences
        category: "General"
        // Use a fresh key so old saved "on hover" settings don't override the new default.
        property int musicMode: 3
        property real scale: 1.0
        property int cursorScale: 24
        property real patVolume: 1.0
        // A new key resets the old full-volume value to a quieter default.
        property real musicLevel: 0.35
        property bool musicStop: false
        property bool musicMuted: false
        property int patDelay: 2000
        property int cycleInterval: 20000
    }

    function stopMusic() {
        if (musicStop)
            themePlayer.stop()
        else
            themePlayer.pause()
    }

    function updateMusicState() {
        if (musicMuted || musicStyle === 0) {
            if (themePlayer.playbackState === MediaPlayer.PlayingState)
                themePlayer.stop()
            return
        }
        if (musicStyle === 3 || (musicStyle === 2 && active)) {
            if (themePlayer.playbackState !== MediaPlayer.PlayingState)
                themePlayer.play()
        } else if (musicStyle === 2 && themePlayer.playbackState === MediaPlayer.PlayingState) {
            stopMusic()
        }
    }

    function toggleMusic() {
        preferences.musicMuted = !preferences.musicMuted
        if (preferences.musicMuted) {
            themePlayer.stop()
        } else if (musicStyle === 2 || musicStyle === 3) {
            updateMusicState()
        } else if (musicStyle === 1 && hoverTracker.hovered) {
            themePlayer.play()
        }
    }

    function changeTrack(direction) {
        if (!mouseInside || musicTracks.length < 2)
            return
        const wasPlaying = themePlayer.playbackState === MediaPlayer.PlayingState
        themePlayer.stop()
        currentTrack = (currentTrack + direction + musicTracks.length) % musicTracks.length
        if (wasPlaying)
            themePlayer.play()
    }

    function playPatSound() {
        for (let i = 0; i < soundPool.length; ++i) {
            if (!soundPool[i].playing) {
                soundPool[i].play()
                return
            }
        }
        const sound = patSoundComponent.createObject(root)
        if (sound) {
            soundPool.push(sound)
            sound.play()
        }
    }

    function chooseRandomScene() {
        if (gifList.length === 0)
            return ""
        return gifList[Math.floor(Math.random() * gifList.length)]
    }

    FolderListModel {
        id: spriteFiles
        folder: mediaRoot + "/ame_sprites"
        nameFilters: ["*.gif", "*.GIF"]
        showDirs: false
        onCountChanged: {
            if (count === 0)
                return
            let files = []
            for (let i = 0; i < count; ++i)
                files.push(get(i, "fileUrl"))
            root.gifList = files
            if (scene.source.toString() === "")
                scene.source = root.chooseRandomScene()
        }
    }

    AnimatedImage {
        id: scene
        width: root.width * root.scaleFactor
        height: root.height * root.scaleFactor
        smooth: false
        fillMode: Image.PreserveAspectFit
        source: ""

        MouseArea {
            id: headpatArea
            x: parent.width * (106 / 362)
            y: parent.height * (20 / 256)
            width: parent.width * (153 / 362)
            height: parent.height * (89 / 256)
            z: 1
            acceptedButtons: Qt.LeftButton
            hoverEnabled: true
            cursorShape: Qt.BlankCursor

            onClicked: {
                root.playPatSound()
                if (!root.isPatted)
                    root.previousGif = scene.source.toString()
                if (!root.hasBeenPatted) {
                    scene.playing = false
                    scene.source = mediaRoot + "/ame_sprites/ame_content.gif"
                    scene.playing = true
                }
                root.hasBeenPatted = true
                root.isPatted = true
                patTimer.restart()
            }
            onEntered: root.rootCursorSource = root.patCursor
            onExited: root.rootCursorSource = root.normalCursor
        }

        HoverHandler {
            id: hoverTracker
            cursorShape: Qt.BlankCursor
            onHoveredChanged: {
                root.mouseInside = hovered
                windowControl.setCursorHidden(hovered)
                if (root.musicStyle !== 1)
                    return
                if (hovered && !root.musicMuted) {
                    if (themePlayer.playbackState !== MediaPlayer.PlayingState)
                        themePlayer.play()
                } else {
                    root.stopMusic()
                }
            }
            onPointChanged: {
                if (root.mouseInside) {
                    fakeCursor.x = point.position.x - fakeCursor.width / 2
                    fakeCursor.y = point.position.y - fakeCursor.height / 2
                }
            }
        }
    }

    // Middle-drag lets Wayland compositors move the frameless window.
    MouseArea {
        anchors.fill: parent
        z: 2
        acceptedButtons: Qt.MiddleButton
        onPressed: windowControl.beginSystemMove()
    }

    Image {
        id: fakeCursor
        width: root.cursorScale
        height: root.cursorScale
        z: 10
        source: root.rootCursorSource
        visible: root.mouseInside
        smooth: false
    }

    MediaPlayer {
        id: themePlayer
        source: root.musicTracks.length > 0 ? root.musicTracks[root.currentTrack] : ""
        audioOutput: AudioOutput { volume: root.musicVolume }
        loops: MediaPlayer.Infinite
    }

    Component {
        id: patSoundComponent
        SoundEffect {
            source: mediaRoot + "/other/nadenade_1.wav"
            volume: root.patVolume
        }
    }

    Timer {
        interval: 2000
        repeat: true
        running: root.musicStyle === 2 || root.musicStyle === 3
        onTriggered: root.updateMusicState()
    }

    Timer {
        id: musicOffCheck
        interval: 2000
        repeat: true
        running: true
        onTriggered: {
            if (root.musicStyle === 0 || root.musicMuted)
                themePlayer.stop()
        }
    }

    Timer {
        id: sceneTimer
        interval: root.remainingTime
        repeat: false
        running: !root.isPatted
        onTriggered: {
            const next = root.chooseRandomScene()
            if (next !== "")
                scene.source = next
            root.remainingTime = root.cycleInterval
            restart()
        }
    }

    Timer {
        id: patTimer
        interval: root.patDelay
        repeat: false
        onTriggered: {
            root.isPatted = false
            if (root.previousGif !== "")
                scene.source = root.previousGif
            root.hasBeenPatted = false
        }
    }

    onCycleIntervalChanged: {
        remainingTime = cycleInterval
        sceneTimer.restart()
    }
    onPatDelayChanged: if (isPatted) patTimer.restart()
    onMusicStyleChanged: updateMusicState()
    onActiveChanged: updateMusicState()
    Component.onCompleted: updateMusicState()

    Menu {
        id: settingsMenu
        MenuItem { text: "Settings…"; onTriggered: settingsDialog.open() }
        MenuItem {
            text: "Mute music (M)"
            checkable: true
            checked: root.musicMuted
            onTriggered: root.toggleMusic()
        }
        MenuItem { text: "Move window (middle-drag)"; enabled: false }
        MenuSeparator {}
        MenuItem { text: "Quit"; onTriggered: Qt.quit() }
    }

    TapHandler {
        acceptedButtons: Qt.RightButton
        onTapped: settingsMenu.popup(point.position.x, point.position.y)
    }

    Item {
        anchors.fill: parent
        focus: true
        Keys.onPressed: event => {
            if (event.key === Qt.Key_M) {
                root.toggleMusic()
                event.accepted = true
            } else if (root.mouseInside && event.key === Qt.Key_N) {
                root.changeTrack(1)
                event.accepted = true
            } else if (root.mouseInside && event.key === Qt.Key_B) {
                root.changeTrack(-1)
                event.accepted = true
            }
        }
    }

    Dialog {
        id: settingsDialog
        title: "Ame Webcam Settings"
        modal: true
        anchors.centerIn: Overlay.overlay
        width: Math.min(360, root.width - 16)

        contentItem: Column {
            spacing: 10
            ComboBox {
                width: parent.width
                model: ["Music off", "Music on hover", "Music while focused", "Always in background"]
                currentIndex: root.musicStyle
                onActivated: index => preferences.musicMode = index
            }
            Row {
                width: parent.width
                spacing: 8
                Label { text: "Image scale"; width: 96; anchors.verticalCenter: parent.verticalCenter }
                ComboBox {
                    model: ["0.5×", "1×", "1.25×", "1.5×", "2×", "2.5×", "3×", "4×"]
                    currentIndex: [0.5, 1, 1.25, 1.5, 2, 2.5, 3, 4].indexOf(root.scaleFactor)
                    onActivated: index => preferences.scale = [0.5, 1, 1.25, 1.5, 2, 2.5, 3, 4][index]
                }
            }
            Row {
                width: parent.width
                spacing: 8
                Label { text: "Cursor size"; width: 96; anchors.verticalCenter: parent.verticalCenter }
                ComboBox {
                    model: ["16", "24", "32", "48"]
                    currentIndex: [16, 24, 32, 48].indexOf(root.cursorScale)
                    onActivated: index => preferences.cursorScale = [16, 24, 32, 48][index]
                }
            }
            Label { text: "Headpat volume: " + Math.round(root.patVolume * 100) + "%" }
            Slider { width: parent.width; from: 0; to: 1; value: root.patVolume; onMoved: preferences.patVolume = value }
            Label { text: "Music volume: " + Math.round(root.musicVolume * 100) + "%" }
            Slider { width: parent.width; from: 0; to: 1; value: root.musicVolume; onMoved: preferences.musicLevel = value }
            CheckBox { text: "Stop music instead of pausing"; checked: root.musicStop; onToggled: preferences.musicStop = checked }
            Row {
                width: parent.width
                spacing: 8
                Label { text: "Headpat duration"; width: 120; anchors.verticalCenter: parent.verticalCenter }
                SpinBox { from: 0; to: 10000; stepSize: 100; value: root.patDelay; onValueModified: preferences.patDelay = value }
            }
            Row {
                width: parent.width
                spacing: 8
                Label { text: "Scene duration"; width: 120; anchors.verticalCenter: parent.verticalCenter }
                SpinBox { from: 0; to: 120000; stepSize: 500; value: root.cycleInterval; onValueModified: preferences.cycleInterval = value }
            }
        }

        standardButtons: Dialog.Close
    }
}
