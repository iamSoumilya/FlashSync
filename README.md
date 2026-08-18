# FlashSync 🔦⚡

<div align="center">

![Android](https://img.shields.io/badge/Platform-Android-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Language-Kotlin%202.2-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20%2F%20Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)
![Google Nearby Connections](https://img.shields.io/badge/Networking-Google%20Nearby%20API-FF6F00?style=for-the-badge&logo=google&logoColor=white)
![Min SDK](https://img.shields.io/badge/Min%20SDK-24%20(Android%207.0)-informational?style=for-the-badge)
![Target SDK](https://img.shields.io/badge/Target%20SDK-36%20(Android%2015)-blue?style=for-the-badge)

**A high-performance Android application for local hardware flashlight control and zero-configuration peer-to-peer nearby multi-device flashlight synchronization.**

</div>

---

## 📖 Table of Contents

- [Overview](#-overview)
- [Key Features](#-key-features)
  - [1. Hardware Flashlight Control](#1--hardware-flashlight-control)
  - [2. Zero-Configuration P2P Mesh](#2--zero-configuration-peer-to-peer-mesh)
  - [3. Modern Material 3 UI](#3--modern-material-3-user-interface)
  - [4. Background & Lock Screen Execution](#4--background--lock-screen-execution)
- [System Architecture](#-system-architecture)
- [Network Protocol & Payloads](#-network-protocol--payloads)
- [Permissions Breakdown](#-permissions-breakdown)
- [Project Structure](#-project-structure)
- [Getting Started](#-getting-started)
  - [Prerequisites](#prerequisites)
  - [Building the Project](#building-the-project)
  - [Running Unit Tests](#running-unit-tests)
- [Testing & Usage Workflow](#-testing--usage-workflow)
- [Contributing](#-contributing)
- [License](#-license)

---

## 🌟 Overview

**FlashSync** is an advanced Android application engineered with two primary capabilities:
1. **Local Hardware Torch Controller**: Direct, low-latency control of the device's camera LED flash with multiple illumination modes (Constant, Strobe, Emergency SOS, and Breathing Pulse).
2. **Peer-to-Peer Multi-Device Synchronizer**: Uses **Google Play Services Nearby Connections API** (`Strategy.P2P_CLUSTER`) to automatically discover, connect, and remotely trigger the flashlights of all nearby Android devices running the app—with **zero manual Bluetooth pairing** and **no Wi-Fi router or internet access required**.

---

## ✨ Key Features

### 1. 🔦 Hardware Flashlight Control
- **Camera2 `CameraManager` Core**: Direct hardware access for instantaneous on/off response without camera preview overhead.
- **Hardware State Synchronization (`TorchCallback`)**: Automatically detects and reflects flashlight state changes if toggled externally via Android Quick Settings or third-party apps.
- **Illumination Modes**:
  - **Constant Mode**: Steady continuous beam.
  - **Precision Strobe**: Adjustable frequency from **1.0 Hz to 20.0 Hz** (60 to 1,200 flashes per minute) with quick presets (*Slow*, *Medium*, *Fast*, *Hyper*).
  - **Emergency SOS**: Standard Morse code distress signal (`... --- ...` with standard dot, dash, and inter-character timings).
  - **Breathing Pulse**: Smooth periodic illumination rhythm.
- **Screen Flash Fallback**: Maximum brightness white display fallback for devices without a rear physical LED flash or for front-facing illumination.

### 2. ⚡ Zero-Configuration Peer-to-Peer Mesh
- **Google Play Services Nearby Connections API**: Powered by `Strategy.P2P_CLUSTER`, seamlessly arbitrating between **Bluetooth Low Energy (BLE)**, **Bluetooth Classic**, **Wi-Fi Direct**, and **Local Wi-Fi Hotspots** under the hood.
- **Offline & Router-Free**: Operates anywhere without cellular data, active internet, or a shared Wi-Fi access point.
- **Master Broadcast Controls**:
  - **"Turn ON All" / "Turn OFF All"**: Broadcast commands to toggle all connected devices simultaneously.
  - **"Mirror My Flashlight"**: Real-time mirroring where every local power toggle is instantly replicated across all connected devices.
  - **"Party Light Show"**: Synchronized multi-phone strobe flashing.
  - **"Broadcast SOS"**: Emergency distress mode triggered on all nearby devices.
- **Individual Peer Control**: Dedicated remote toggle switches for each device in the discovered devices list.

### 3. 🎨 Modern Material 3 User Interface
- **Glowing Power Switch**: Interactive central button with animated pulsing radial illumination glow, haptic feedback, and dynamic active/inactive states.
- **Radar Scanner Animation**: Visual pulsing radar indicating active peer discovery.
- **Discovered Peers List**: Real-time cards displaying device names, connection badges, and remote torch status.
- **Live Activity Log**: Interactive event feed showing connection handshakes and incoming/outgoing commands with timestamps.
- **Permission Onboarding Banner**: Clear, non-intrusive permission requester for Android 12+ and 13+ runtime permissions.

### 4. 🛡️ Background & Lock Screen Execution
- **Foreground Service (`FlashSyncService`)**: Keeps strobe timers and peer-to-peer mesh connections alive when the phone screen is turned off or when switching apps.
- **Ongoing Notification**: Displays live status (`Flashlight Active • 3 device(s) connected`) with quick action buttons (`Stop Service`).

---

## 🏗️ System Architecture

```mermaid
graph TD
    subgraph UI ["Jetpack Compose UI (Material 3)"]
        MS[FlashSyncMainScreen]
        HeroSwitch[Glowing Flashlight Button]
        ModeSelect[Mode & Strobe Speed Selector]
        RemoteDeck[Master Remote & Mirror Controls]
        PeerList[Connected Peers & Individual Toggles]
        LogFeed[Real-time Activity Log]
    end

    subgraph VM ["Architecture & State Management"]
        FSVM[FlashSyncViewModel]
        State[FlashSyncUiState (StateFlow)]
    end

    subgraph Core ["Hardware & Networking Core"]
        FLM[FlashlightManager <br/> CameraManager + TorchCallback]
        NMM[NearbyMeshManager <br/> Google Nearby Connections API]
        FSS[FlashSyncService <br/> Foreground Service with Notification]
    end

    MS --> FSVM
    HeroSwitch --> FSVM
    ModeSelect --> FSVM
    RemoteDeck --> FSVM
    PeerList --> FSVM
    FSVM --> State
    FSVM --> FLM
    FSVM --> NMM
    FSVM --> FSS
    NMM <-->|P2P JSON Payload| RemotePeers[Nearby Android Devices Running FlashSync]
    FLM <-->|setTorchMode / Callback| CameraHW[Device Flashlight LED]
```

---

## 📡 Network Protocol & Payloads

Communication between devices is handled via lightweight, JSON-serialized byte payloads (`kotlinx.serialization`):

### Payload Schema (`FlashSyncPayload.kt`)

```json
{
  "command": "TOGGLE_FLASH | SET_MODE | STATE_BROADCAST | PARTY_SYNC | PING | PONG",
  "senderId": "4a8b1c2d",
  "senderName": "Samsung Galaxy S23",
  "targetId": "ALL",
  "isTorchOn": true,
  "mode": "CONSTANT | STROBE | SOS | PULSE",
  "frequencyHz": 8.0,
  "timestamp": 1771465200000,
  "message": "Optional log message"
}
```

### Command Types

| Command | Target | Action |
| :--- | :--- | :--- |
| `TOGGLE_FLASH` | `ALL` or Endpoint ID | Sets the target device's flashlight to `isTorchOn` (true/false). |
| `SET_MODE` | `ALL` or Endpoint ID | Updates the target device's torch mode (`CONSTANT`, `STROBE`, `SOS`, `PULSE`). |
| `PARTY_SYNC` | `ALL` | Initiates synchronized strobe flashing at the specified `frequencyHz`. |
| `STATE_BROADCAST` | `ALL` | Reports local torch state and frequency back to peers to update UI indicators. |
| `PING` / `PONG` | Endpoint ID | Keep-alive and latency measurement. |

---

## 🔐 Permissions Breakdown

| Permission | Minimum API | Purpose |
| :--- | :--- | :--- |
| `android.permission.CAMERA` | API 1+ | Required to access the camera hardware for flashlight / torch mode. |
| `android.permission.FLASHLIGHT` | API 1+ | Standard flashlight hardware access. |
| `android.permission.BLUETOOTH_SCAN` | API 31+ (Android 12) | Discovers nearby Bluetooth beacons and endpoints (`neverForLocation`). |
| `android.permission.BLUETOOTH_ADVERTISE` | API 31+ (Android 12) | Broadcasts device presence to nearby phones. |
| `android.permission.BLUETOOTH_CONNECT` | API 31+ (Android 12) | Establishes P2P connections to nearby phones. |
| `android.permission.NEARBY_WIFI_DEVICES` | API 33+ (Android 13) | Enables Wi-Fi Direct and Wi-Fi hotspot P2P discovery without location. |
| `android.permission.ACCESS_FINE_LOCATION` | API 24–30 | Required on older Android versions for Bluetooth & Wi-Fi scanning. |
| `android.permission.POST_NOTIFICATIONS` | API 33+ (Android 13) | Displays foreground service status notification. |
| `android.permission.FOREGROUND_SERVICE` | API 28+ | Keeps synchronization and strobing active in background. |
| `android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE` | API 34+ | Declares connected-device foreground service type. |

---

## 📁 Project Structure

```
AndroidProject/
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/example/flashsync/
│       │   │   ├── MainActivity.kt                  # Main entry point & Edge-to-Edge setup
│       │   │   ├── Navigation.kt                    # Composable navigation root
│       │   │   ├── core/
│       │   │   │   ├── flashlight/
│       │   │   │   │   └── FlashlightManager.kt     # CameraManager hardware controller
│       │   │   │   └── nearby/
│       │   │   │       ├── FlashSyncPayload.kt      # P2P command & payload models
│       │   │   │       ├── PeerDevice.kt            # Discovered endpoint model
│       │   │   │       └── NearbyMeshManager.kt     # Google Nearby Connections manager
│       │   │   ├── service/
│       │   │   │   └── FlashSyncService.kt          # Background foreground service
│       │   │   ├── theme/
│       │   │   │   ├── Color.kt                     # Dark theme & amber/neon palette
│       │   │   │   ├── Theme.kt                     # Material 3 Theme definition
│       │   │   │   └── Type.kt                      # Typography configurations
│       │   │   └── ui/
│       │   │       ├── FlashSyncViewModel.kt        # Unified state holder & command dispatcher
│       │   │       └── FlashSyncMainScreen.kt       # Complete Jetpack Compose UI
│       │   └── res/
│       │       └── values/strings.xml
│       └── test/
│           └── java/com/example/flashsync/
│               ├── core/
│               │   ├── flashlight/TorchStateTest.kt
│               │   └── nearby/FlashSyncPayloadTest.kt
│               └── ui/FlashSyncUiStateTest.kt
├── gradle/
│   └── libs.versions.toml                           # Version Catalog for dependencies
├── build.gradle.kts
├── settings.gradle.kts
└── README.md
```

---

## 🚀 Getting Started

### Prerequisites
- **JDK**: Java Development Kit 17 or 19 (e.g. OpenJDK 17+)
- **Android SDK**: Compile SDK 36, Target SDK 36, Min SDK 24
- **Google Play Services**: Installed on target physical devices

### Building the Project

1. **Clone the repository**:
   ```bash
   git clone https://github.com/iamSoumilya/FlashSync.git
   cd FlashSync
   ```

2. **Build Debug APK**:
   ```bash
   ./gradlew assembleDebug
   ```
   The APK will be generated at:
   `app/build/outputs/apk/debug/app-debug.apk`

3. **Install on connected device via ADB**:
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

### Running Unit Tests

Run local unit tests for payloads, state models, and serialization:
```bash
./gradlew testDebugUnitTest
```

---

## 📲 Testing & Usage Workflow

### 1. Single Device Flashlight Testing
1. Launch **FlashSync** and tap **"Grant Permissions"** if prompted.
2. Tap the large circular **Power Button** in the center:
   - Verify the rear camera flashlight LED turns ON/OFF instantly.
   - Observe the ambient radial illumination glow and haptic feedback.
3. Switch between modes:
   - **Constant**: Steady beam.
   - **Strobe**: Drag the slider from 1.0 Hz to 20.0 Hz or tap presets (*Slow, Medium, Fast, Hyper*) to test variable flashing speeds.
   - **SOS**: Verify the standard Morse code emergency signal (`... --- ...`).
   - **Pulse**: Verify rhythmic breathing pulse.

### 2. Multi-Device Synchronization Testing
1. Install and open **FlashSync** on **2 or more Android phones**.
2. Keep both phones within Bluetooth/Wi-Fi proximity (up to ~30 meters).
3. Within 3–5 seconds, both devices will automatically discover each other and display under **"Discovered Nearby Devices"**.
4. **Master Control**:
   - On Phone A, tap **"Turn ON All"**: Verify Phone B's flashlight turns ON.
   - On Phone A, tap **"Turn OFF All"**: Verify Phone B's flashlight turns OFF.
5. **Mirror Sync**:
   - On Phone A, enable **"Mirror My Flashlight"**.
   - Press Phone A's main power button: Phone B will replicate every toggle in real time.
6. **Individual Control**:
   - On Phone A, find Phone B in the list and tap **"Turn ON" / "Turn OFF"** to control only that specific phone.
7. **Party Light Show**:
   - Tap **"Party Sync"** to start synchronized strobe flashing across all phones simultaneously.

---

## 🤝 Contributing

Contributions, issues, and feature requests are welcome! Feel free to check the issues page or submit a pull request.

1. Fork the repository
2. Create your feature branch (`git checkout -b feature/AmazingFeature`)
3. Commit your changes (`git commit -m 'Add some AmazingFeature'`)
4. Push to the branch (`git push origin feature/AmazingFeature`)
5. Open a Pull Request

---

## 📄 License

This project is licensed under the terms of the [LICENSE](file:///c:/MyFiles/development/Projects/AndroidProject/LICENSE).
