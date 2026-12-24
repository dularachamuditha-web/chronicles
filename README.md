# 🌲 Chronicle - Private Offline Journal App

> **Your quiet place to write.**  
> *Chronicle* is a secure, feature-packed, 100% offline Android journal application designed with privacy, aesthetics, and user experience at its core.

---

## ✨ Features

### 🔒 Privacy & Military-Grade Security
* **100% Offline & Local Storage**: Zero cloud or server dependencies. All entries, memories, photos, and settings remain strictly inside the app's encrypted sandbox on your device.
* **PBKDF2 & 256-bit AES-GCM Encryption**: Journal data is encrypted locally using PBKDF2 (600,000 key derivation iterations) and AES-GCM encryption.
* **Biometric Fingerprint & 6-Digit PIN**:
  * Fingerprint prompt pops up **first** automatically when launching the app.
  * 6-Digit PIN password fallback.
  * Instant app lock whenever switching apps or backgrounding.
  * Biometric features automatically disappear on devices without fingerprint hardware.

### 📸 Instagram-Style Photo Memories
* **Photo Attachments**: Attach single or multiple high-quality photos to any journal entry.
* **Instagram-Style Feed**: Photos render in a horizontal swipeable post gallery above your written memory.
* **Full-Screen Lightbox**: Tap any photo to view it in full-screen detail.
* **Automatic On-Device Compression**: Photos are compressed locally using HTML5 canvas before AES-GCM encryption.

### 🎙️ Offline Voice Typing
* **On-Device Speech Recognition**: Dictate your daily journal entries hands-free using Android's native offline `SpeechRecognizer` without needing an internet connection.

### 🎨 7 Color Themes & 3D Interactive Hero
* **7 Theme Palettes**:
  * 🌲 **Night Forest** (Classic Dark Green & Gold)
  * 🌫️ **Morning Mist** (Crisp Sage & Light White)
  * 🌊 **Ocean Dusk** (Deep Ocean Blue & Soft Peach)
  * 🍇 **Plum Twilight** (Rich Plum & Warm Copper)
  * 🍂 **Autumn Woods** (Warm Amber & Woodsy Ochre)
  * 📜 **Warm Paper** (Vintage Cream & Terracotta)
  * 🌸 **Blossom Morning** (Soft Rose & Forest Green)
* **Theme-Adaptive UI**: Every element — including cards, statistics, tab icons, date badges, and the floating write button — changes colors dynamically with your selected theme.
* **3D Parallax Forest Hero**: Interactive 3D perspective hero section that tilts dynamically with touch drag or device gyroscope orientation.

### ⏰ Daily Reminders & Calendar View
* **Scheduled Notifications**: Schedule daily writing reminders directly in the Calendar tab powered by Android `AlarmManager` and `NotificationManager`.
* **Streak Tracking**: Built-in streak counter seal and 7-day visual trail.
* **Moods & Search**: Filter entries by moods (*Calm, Joy, Neutral, Tired, Heavy*), text tags, favorites, or search terms.

### 📦 Password-Protected Backup & Recovery
* **Encrypted File Export**: Export a password-protected `.chronicle.zip` backup file containing all text, photos, and settings to your device storage.
* **PIN Recovery / Restore on Login**: Forgot your PIN? Restore your backup file on the login page using your separate Backup Password to regain access and set a new PIN.
* **In-App PIN Change**: Change your 6-digit PIN anytime in Settings.

---

## 🏗️ Technical Architecture & Tech Stack

* **Language**: Kotlin & JavaScript (HTML5/CSS3)
* **UI Engine**: Android `WebView` with Hardware Acceleration & Safe Area Insets
* **Security**: `androidx.biometric.BiometricPrompt`, Web Crypto API (`crypto.subtle`), PBKDF2 SHA-256, AES-GCM 256-bit
* **Speech**: `android.speech.SpeechRecognizer` (Offline / On-Device Recognition)
* **Background Services**: `AlarmManager`, `BroadcastReceiver`, `NotificationManager`
* **Build System**: Android Gradle Plugin (AGP 9+)

---

## 🚀 How to Build & Run

### Prerequisites
* Android Studio (2024.2+ / Ladybug or newer)
* Android SDK (API 35 / 37)
* JDK 17+

### Build Steps

1. **Clone the Repository**:
   ```bash
   git clone https.github.com/dularachamuditha-web/chronicles.git
   cd chronicles
   ```

2. **Open in Android Studio**:
   Open the project folder in Android Studio and let Gradle sync automatically.

3. **Build the APK**:
   ```bash
   ./gradlew assembleDebug
   ```

4. **Locate the APK**:
   The output APK is named `chronicle.apk` and saved at:
   * `chronicle.apk` (Root project directory)
   * `app/build/outputs/apk/debug/chronicle.apk`

---

## 👤 Author

Developed with care by **Dulara Chamuditha** ([@dularachamuditha-web](https://github.com/dularachamuditha-web)).

---

## 📄 License

Copyright © 2026 Chronicle. All rights reserved.
