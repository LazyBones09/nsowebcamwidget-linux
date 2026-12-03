#include <QGuiApplication>
#include <QCursor>
#include <QDir>
#include <QFileInfo>
#include <QQmlApplicationEngine>
#include <QQmlContext>
#include <QQuickWindow>
#include <QStandardPaths>
#include <QObject>
#include <QVariantList>

class WindowControl final : public QObject {
    Q_OBJECT
public:
    using QObject::QObject;

    void setWindow(QQuickWindow *window) { window_ = window; }

    Q_INVOKABLE void setCursorHidden(bool hidden) const {
        if (!window_)
            return;
        if (hidden)
            window_->setCursor(QCursor(Qt::BlankCursor));
        else
            window_->unsetCursor();
    }

    Q_INVOKABLE bool beginSystemMove() const {
        if (!window_)
            return false;
        return window_->startSystemMove();
    }

private:
    QQuickWindow *window_ = nullptr;
};

int main(int argc, char *argv[]) {
    QGuiApplication app(argc, argv);
    QGuiApplication::setApplicationName(QStringLiteral("ame-webcam-widget"));
    QGuiApplication::setApplicationDisplayName(QStringLiteral("Ame Webcam Widget"));
    QGuiApplication::setDesktopFileName(QStringLiteral("ame-webcam-widget"));
    QGuiApplication::setOrganizationName(QStringLiteral("AmeWebcamWidget"));

    WindowControl windowControl;
    QQmlApplicationEngine engine;
    engine.rootContext()->setContextProperty(QStringLiteral("windowControl"), &windowControl);

    QString mediaRoot = qEnvironmentVariable("AME_WIDGET_MEDIA");
    const QString userDataMedia = QStandardPaths::writableLocation(QStandardPaths::GenericDataLocation)
        + QStringLiteral("/ame-webcam-widget/media");
    const QStringList candidates = {
        mediaRoot,
        userDataMedia,
        QCoreApplication::applicationDirPath() + QStringLiteral("/../share/ame-webcam-widget/media"),
        QStringLiteral(AME_WIDGET_SOURCE_MEDIA_DIR),
        QDir::current().filePath(QStringLiteral("media")),
    };
    for (const auto &candidate : candidates) {
        if (!candidate.isEmpty() && QFileInfo::exists(candidate + QStringLiteral("/ame_sprites"))) {
            mediaRoot = QDir(candidate).absolutePath();
            break;
        }
    }
    engine.rootContext()->setContextProperty(QStringLiteral("mediaRoot"), QUrl::fromLocalFile(mediaRoot));
    QString musicPath = qEnvironmentVariable("AME_WIDGET_MUSIC");
    if (musicPath.isEmpty())
        musicPath = mediaRoot + QStringLiteral("/other/mainloop_normal.ogg");
    const QStringList musicPaths = {
        musicPath,
        mediaRoot + QStringLiteral("/other/internet_angel.mp3"),
    };
    QVariantList musicSources;
    for (const auto &path : musicPaths) {
        if (QFileInfo::exists(path))
            musicSources.push_back(QUrl::fromLocalFile(path));
    }
    engine.rootContext()->setContextProperty(QStringLiteral("musicSources"), musicSources);
    const QUrl mainUrl(QStringLiteral("qrc:/AmeWidget/qml/Main.qml"));
    QObject::connect(&engine, &QQmlApplicationEngine::objectCreationFailed,
                     &app, [] { QCoreApplication::exit(EXIT_FAILURE); },
                     Qt::QueuedConnection);
    engine.load(mainUrl);
    if (!engine.rootObjects().isEmpty()) {
        auto *window = qobject_cast<QQuickWindow *>(engine.rootObjects().constFirst());
        windowControl.setWindow(window);
#ifdef Q_OS_WIN
        // Keep the character widget visible over other windows on Windows.
        if (window)
            window->setFlag(Qt::WindowStaysOnTopHint, true);
#endif
    }
    return app.exec();
}

#include "main.moc"
