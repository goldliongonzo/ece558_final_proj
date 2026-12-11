cmake_minimum_required(VERSION 3.20.0)

find_package(Zephyr REQUIRED HINTS $ENV{ZEPHYR_BASE})
project(ece558_final_project)

target_sources(app PRIVATE
    src/main.c
    src/motor_controller/motor_controller.c
    src/drive_controller/drive_controller.c
    src/wifi_manager/wifi_manager.c
    src/mqtt_service/mqtt_service.c
    src/ultrasonic_sensor/ultrasonic_sensor.c
    src/battery_monitor/battery_monitor.c
)

target_include_directories(app PRIVATE
    src
    src/motor_controller
    src/drive_controller
    src/wifi_manager
    src/mqtt_service
    src/ultrasonic_sensor
    src/battery_monitor
)