cmake_minimum_required(VERSION 3.24)
project(AMZWiFiGuard VERSION 0.1.0 LANGUAGES CXX)

if(NOT WIN32)
    message(FATAL_ERROR "AMZ WiFi Guard currently supports Windows 10/11 only.")
endif()

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_AUTOMOC ON)
set(CMAKE_AUTORCC ON)
set(CMAKE_AUTOUIC ON)

find_package(Qt6 6.6 REQUIRED COMPONENTS Widgets Network)

qt_add_executable(AMZWiFiGuard
    src/main.cpp
    src/MainWindow.h
    src/MainWindow.cpp
    src/NetworkScanner.h
    src/NetworkScanner.cpp
    src/RouterClient.h
    src/RouterClient.cpp
)

target_link_libraries(AMZWiFiGuard PRIVATE
    Qt6::Widgets
    Qt6::Network
    iphlpapi
    ws2_32
)

target_compile_definitions(AMZWiFiGuard PRIVATE
    WIN32_LEAN_AND_MEAN
    NOMINMAX
    UNICODE
    _UNICODE
)

if(MSVC)
    target_compile_options(AMZWiFiGuard PRIVATE /W4 /permissive- /utf-8)
endif()

set_target_properties(AMZWiFiGuard PROPERTIES
    WIN32_EXECUTABLE TRUE
    OUTPUT_NAME "AMZ WiFi Guard"
)
