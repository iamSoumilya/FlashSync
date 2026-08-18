# FlashSync - Android Flashlight & Nearby Multi-Device Synchronizer

The **FlashSync** Android application allows users to control the device's hardware flashlight (with multiple modes including Constant, Strobe, SOS, and Pulse) and connect peer-to-peer with nearby Android devices to remotely trigger and synchronize their flashlights simultaneously or individually.

---

## 🌟 Key Features Implemented

### 1. 🔦 Local Hardware Flashlight Control
- **Camera2 `CameraManager` Integration**: Direct hardware control with zero lag.
- **`CameraManager.TorchCallback`**: Real-time synchronization with Android's system torch state (even if toggled from Quick Settings).
- **Multiple Torch Modes**:
  - **Constant ON / OFF**: High-intensity continuous illumination.
  - **Precision Strobe**: Adjustable frequency from **1.0 Hz to 20.0 Hz** (60 to 1200 flashes per minute) with quick presets (*Slow, Medium, Fast, Hyper*).
  - **Emergency SOS**: Standard Morse code distress signal (`... --- ...`).
  - **Breathing Pulse**: Smooth periodic illumination rhythm.
- **Screen Flash Fallback**: Clean full-screen bright white display light for devices without a rear flash LED.

### 2. ⚡ Zero-Configuration Peer-to-Peer Mesh (Google Nearby Connections)
- **Automatic Discovery & Advertising**: Uses Google Play Services Nearby Connections API (`Strategy.P2P_CLUSTER`) across Bluetooth Low Energy, Bluetooth Classic, Wi-Fi Direct, and Hotspot.
- **No Pairing or Wi-Fi Router Required**: Devices find each other automatically when within physical proximity.
- **Master Remote Broadcast**:
  - **"Turn ON All"** / **"Turn OFF All"**: Broadcast commands to toggle all connected devices at once.
  - **"Mirror My Flashlight"**: When enabled, every toggle on your phone is instantly mirrored on all connected devices in real time.
  - **"Party Light Show"**: Synchronized multi-phone strobe flashing.
  - **"Broadcast SOS"**: Emergency distress mode triggered on all nearby phones.
- **Individual Peer Control**: Discovered devices list with live status indicators and dedicated toggle buttons for each phone.

### 3. 🎨 Modern Material 3 UI (Jetpack Compose)
- **Hero Glowing Power Button**: Giant circular switch with animated pulsing radial illumination beam, haptic feedback, and dynamic active/inactive states.
- **Radar Scanner Animation**: Visual pulsing radar indicating active peer discovery.
- **Peer Device Deck**: Real-time list of discovered devices with connection badges and remote torch status.
- **Live Activity Log**: Interactive event feed displaying connection events and remote commands with timestamps.
- **Permission Banner**: Seamless Android 12+ / 13+ permission requester for Camera, Bluetooth, and Nearby Wi-Fi.
- **Background Foreground Service**: `FlashSyncService` keeps flashlight strobes and mesh connections alive with an ongoing notification.

---

## 🏗️ Architecture & Codebase Map

| File / Component | Description |
| :--- | :--- |
| [FlashlightManager.kt](file:///c:/MyFiles/development/Projects/AndroidProject/app/src/main/java/com/example/flashsync/core/flashlight/FlashlightManager.kt) | CameraManager hardware controller with Strobe, SOS, and Pulse coroutine loops. |
| [FlashSyncPayload.kt](file:///c:/MyFiles/development/Projects/AndroidProject/app/src/main/java/com/example/flashsync/core/nearby/FlashSyncPayload.kt) | JSON-serializable P2P network command and status packet. |
| [PeerDevice.kt](file:///c:/MyFiles/development/Projects/AndroidProject/app/src/main/java/com/example/flashsync/core/nearby/PeerDevice.kt) | Data model tracking connected and discovered endpoints with remote torch states. |
| [NearbyMeshManager.kt](file:///c:/MyFiles/development/Projects/AndroidProject/app/src/main/java/com/example/flashsync/core/nearby/NearbyMeshManager.kt) | Google Nearby Connections mesh manager (Advertising, Discovery, Payloads, Endpoints). |
| [FlashSyncService.kt](file:///c:/MyFiles/development/Projects/AndroidProject/app/src/main/java/com/example/flashsync/service/FlashSyncService.kt) | Foreground service for background execution and ongoing status notification. |
| [FlashSyncViewModel.kt](file:///c:/MyFiles/development/Projects/AndroidProject/app/src/main/java/com/example/flashsync/ui/FlashSyncViewModel.kt) | Unified reactive state manager coordinating flashlight and mesh networking. |
| [FlashSyncMainScreen.kt](file:///c:/MyFiles/development/Projects/AndroidProject/app/src/main/java/com/example/flashsync/ui/FlashSyncMainScreen.kt) | Complete Material 3 Jetpack Compose UI with animated controls and radar. |
| [AndroidManifest.xml](file:///c:/MyFiles/development/Projects/AndroidProject/app/src/main/AndroidManifest.xml) | Declarations for Camera, Bluetooth Scan/Advertise/Connect, Nearby Wi-Fi, and Services. |

---

## 🧪 Verification & Build Results

### 1. Automated Unit Tests
Executed `./gradlew.bat testDebugUnitTest`:
```
> Task :app:compileDebugKotlin UP-TO-DATE
> Task :app:compileDebugUnitTestKotlin UP-TO-DATE
> Task :app:testDebugUnitTest UP-TO-DATE

BUILD SUCCESSFUL in 1s
24 actionable tasks: 24 up-to-date
```
- Tested payload serialization & deserialization (`FlashSyncPayloadTest`)
- Tested torch state defaults and mode switching (`TorchStateTest`)
- Tested initial UI state defaults (`FlashSyncUiStateTest`)

### 2. APK Build & Assembly
Executed `./gradlew.bat assembleDebug`:
```
BUILD SUCCESSFUL in 1m 14s
36 actionable tasks: 18 executed, 18 up-to-date
```
Output APK generated at:
`app/build/outputs/apk/debug/app-debug.apk` (Size: **19.7 MB**)

---

## 📱 How to Run and Test

1. **Install on Android Devices**:
   - Transfer `app/build/outputs/apk/debug/app-debug.apk` to two or more Android devices (or install via `adb install app/build/outputs/apk/debug/app-debug.apk`).
2. **Grant Permissions**:
   - When opened, tap **"Grant Permissions"** on each device to allow Camera and Nearby device discovery.
3. **Local Flashlight**:
   - Tap the large glowing circular power button to turn ON/OFF the local torch.
   - Switch between **Constant**, **Strobe** (adjust speed slider 1–20 Hz), **SOS**, and **Pulse** modes.
4. **Nearby Multi-Device Synchronization**:
   - With FlashSync open on two devices in proximity, both devices will discover each other automatically within seconds.
   - Tap **"Turn ON All"** on Device 1: Device 2's flashlight turns on.
   - Toggle **"Mirror My Flashlight"** on Device 1: Whenever you press Device 1's power button, Device 2 turns ON/OFF in real time.
   - In the **Discovered Nearby Devices** card, tap **"Turn ON" / "Turn OFF"** next to a specific phone to toggle its flashlight independently.
   - Tap **"Party Sync"** to start a synchronized strobe show across all phones simultaneously.
