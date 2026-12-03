cmake_minimum_required(VERSION 3.21)
project(ame-webcam-widget-windows VERSION 0.1.0 LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_AUTOMOC ON)

find_package(Qt6 6.5 REQUIRED COMPONENTS Quick QuickControls2 Multimedia)

qt_add_executable(ame-webcam-widget
    ../src/main.cpp
)

qt_add_qml_module(ame-webcam-widget
    URI AmeWidget
    VERSION 1.0
    QML_FILES ../qml/Main.qml
)

target_link_libraries(ame-webcam-widget PRIVATE
    Qt6::Quick
    Qt6::QuickControls2
    Qt6::Multimedia
)

target_compile_definitions(ame-webcam-widget PRIVATE
    AME_WIDGET_SOURCE_MEDIA_DIR="${CMAKE_CURRENT_SOURCE_DIR}/../media"
)

install(TARGETS ame-webcam-widget RUNTIME DESTINATION .)
