# 📦 DropZone

**Offline Group File & Link Sharing Over Local Wi-Fi**

![Version](https://img.shields.io/badge/Version-1.0.0-blue)
![Platform](https://img.shields.io/badge/Platform-Android-green)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF)
![Minimum SDK](https://img.shields.io/badge/Min%20SDK-24-orange)

DropZone is a Kotlin-based Android application that enables nearby devices to exchange files and links through a local Wi-Fi network or mobile hotspot without requiring internet access or user accounts.

The Android Host device acts as a local HTTP server, allowing Joiners to access a password-protected sharing session through a web browser without installing an additional application.

---

## ✨ Key Features

- Offline file and link sharing
- Password-protected sharing sessions
- Local server link and QR code generation
- Multi-device connectivity
- File upload previews and upload history
- File transfer progress feedback on the Joiner website
- Automatic synchronization of shared items
- Current Session and Saved item management
- Individual and bulk removal or deletion of items
- Session disconnection notifications

## 🛠️ Technologies Used

| Component | Technology |
|---|---|
| Android Application | Kotlin, Jetpack Compose, Material 3 |
| Local HTTP Server | NanoHTTPD 2.3.1 |
| Joiner Website | HTML, CSS, JavaScript |
| QR Code Generation | ZXing Core 3.5.3 |
| Local Storage | Android Internal Storage, JSON, AtomicFile |
| Authentication | Session Password and Authentication Tokens |
| Communication | HTTP over Local Wi-Fi or Mobile Hotspot (Port 8080) |
| Development Environment | Android Studio |

## 📋 Requirements

- Android Host device running Android 7.0 (API 24) or above
- Joiner devices with a compatible web browser
- Shared Wi-Fi network or mobile hotspot
- Sufficient storage space on the Host device

## ⚙️ Installation

1. Clone this repository.
2. Open the `android-host` folder in Android Studio.
3. Sync the Gradle dependencies.
4. Build and run the application on an Android device.

Alternatively, build the APK and install it manually on a compatible Android device.

## 🚀 How to Use

### 📱 Host

1. Connect to a Wi-Fi network or enable a mobile hotspot.
2. Open DropZone and tap **TURN ON**.
3. Enter an optional session name and a required password, then tap **Save**.
4. Share the generated QR code or local URL with nearby devices.
5. Upload, download, and manage shared files and links.
6. Access **Saved** to share previously stored items again or permanently delete them.
7. Tap **TURN OFF** to end the session.

### 🌐 Joiner

1. Connect to the same Wi-Fi network or hotspot as the Host.
2. Scan the QR code or enter the local URL in a web browser.
3. Enter the session password.
4. Upload and download files or share links.
5. Select **Leave Session** when finished.

## ⚠️ Limitations

- All participating devices must be connected to the same local network.
- Remote file sharing and cloud storage are not supported.
- Each uploaded file is limited to 25 MiB (displayed as 25 MB in the application).
- Communication uses plain HTTP and is intended for trusted local networks.
- Background server operation is subject to Android system restrictions.
- The Host application does not display connected device counts or detailed transfer progress.
- Saved files and links are removed when the application is uninstalled or its data is cleared.
- Opening shared external links may require internet access.

## 🔮 Future Improvements

- Android foreground service for improved background sharing stability
- HTTPS or encrypted communication
- Connected device monitoring
- Detailed file transfer progress on the Host application

## 👥 Development Team

| Member | Contribution |
|---|---|
| Rheigne Ysabel M. Abril | Joiner Website |
| Angelica Joy G. Bautista | Project Leader, Local HTTP Server and Backend |
| Diane G. Cleofe | Android Host Application |

---

Developed as a final project for **CS 312 – Mobile Computing**.

**CS-3103 · Group 7 · 2026**

