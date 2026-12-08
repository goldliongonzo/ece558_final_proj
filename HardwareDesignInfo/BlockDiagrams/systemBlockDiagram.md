``` mermaid
flowchart LR
    subgraph HW ["HARDWARE BLOCK"]
        direction TB
        PWR["<b>Power Subsystem</b><br/>• 2S 7.4V LiPo Battery<br/>• 3A Fuse & 5V/3A UBEC<br/>• 20kΩ/10kΩ Divider"]
        DRV_HW["<b>Drive Node Hardware</b><br/>• Standard ESP32<br/>• Adafruit TB6612FNG + DC Motors<br/>• SNx4AHCT125 + 1kΩ/2kΩ Divider<br/>• HC-SR04 Ultrasonic Sensors"]
        VIS_HW["<b>Vision Node Hardware</b><br/>• Freenove ESP32-S3-WROOM-1 N8R8<br/>• OV2640 Camera Module"]
    end

    subgraph FW ["FIRMWARE BLOCK"]
        direction TB
        DRV_FW["<b>Drive Node Firmware</b><br/>• Motor PWM Control<br/>• HC-SR04 Echo Sensing (GPIO 25/26)<br/>• Battery ADC Monitoring<br/>• Wi-Fi / MQTT Client"]
        VIS_FW["<b>Vision Node Firmware</b><br/>• ESP32S3_EYE Camera Init<br/>• OPI PSRAM / 24MHz XCLK<br/>• HTTP MJPEG Stream Server"]
    end

    subgraph NET ["BROKER & LOCAL NETWORK"]
        direction TB
        MQTT["<b>Message Broker (Mosquitto MQTT)</b><br/>• Port 1883<br/>• Drive Commands Topic<br/>• Telemetry & Battery Topic"]
        LAN["<b>Local Wi-Fi Router / LAN</b><br/>• Direct HTTP MJPEG Video Stream<br/>• Local IP Routing"]
    end

    subgraph APP ["ANDROID APP BLOCK"]
        direction TB
        UI["<b>UI Screens (Jetpack Compose)</b><br/>• HomeScreen<br/>• SettingsScreen<br/>• RemoteControlScreen (D-Pad)"]
        VID["<b>Video & Config Module</b><br/>• MjpegStreamView HTTP Decoder<br/>• CameraConfig + camera_config.json"]
        CTRL["<b>Control & Telemetry Client</b><br/>• MQTT Broker Pub/Sub Interface"]
    end

    %% Power & Hardware-to-Firmware Links
    PWR -.->|"7.4V / 5V Power"| DRV_HW
    PWR -.->|"5V Power"| VIS_HW
    PWR -.->|"Battery ADC"| DRV_FW
    DRV_HW <-->|"GPIO Control & Echo"| DRV_FW
    VIS_HW <-->|"Camera Bus & PSRAM"| VIS_FW

    %% Network & Broker Links
    DRV_FW <-->|"MQTT: Commands & Telemetry"| MQTT
    VIS_FW -->|"HTTP MJPEG (Port 80/81)"| LAN
    MQTT <-->|"MQTT: Commands & Telemetry"| CTRL
    LAN -->|"Live Video Stream"| VID

    %% Internal Android App Links
    CTRL <--> UI
    VID --> UI

    %% Column & Node Styling
    style HW fill:#e8f4fd,stroke:#4a90e2,stroke-width:2px,color:#1a365d
    style FW fill:#e6f7f5,stroke:#2a9d8f,stroke-width:2px,color:#134e4a
    style NET fill:#fff4e5,stroke:#f4a261,stroke-width:2px,color:#7c2d12
    style APP fill:#eaf7ea,stroke:#4caf50,stroke-width:2px,color:#1b4332

    classDef hwNode fill:#ffffff,stroke:#7cb5ec,stroke-width:1.5px,color:#1e293b
    classDef fwNode fill:#ffffff,stroke:#66c2b8,stroke-width:1.5px,color:#1e293b
    classDef netNode fill:#ffffff,stroke:#f6bd60,stroke-width:1.5px,color:#1e293b
    classDef appNode fill:#ffffff,stroke:#81c784,stroke-width:1.5px,color:#1e293b

    class PWR,DRV_HW,VIS_HW hwNode
    class DRV_FW,VIS_FW fwNode
    class MQTT,LAN netNode
    class UI,VID,CTRL appNode
    ```