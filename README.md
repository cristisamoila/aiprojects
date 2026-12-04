# Apometre Noi — Water Meter Index & Consumption Tracker

> **Status:** ✅ **Working Fine** — Tested, fully functional, and verified build.

**Apometre Noi** is a modern Android application built with **Jetpack Compose** and **Material 3** designed to make water meter index tracking, monthly consumption calculation, and history monitoring fast, effortless, and precise.

---

## 🌟 Key Features & Implementation Details

### 1. 📊 Meter Readings & Instant Calculations (`HomeScreen.kt`)
* **Room-by-Room Tracking**: Configurable rooms (Kitchen, Bathroom, WC, etc.) tracking both **Cold Water** (*Apă Rece*) and **Hot Water** (*Apă Caldă*) meters.
* **Instant Consumption Math**: Automatically calculates consumption in cubic meters (`mc`) per room and total apartment consumption.
* **Automatic Current Year Display**: Always shows and assigns the current system year (e.g. **2026**).
* **Smart Month Autocomplete**: Automatically suggests the next sequential month (e.g. if the last entry was June, it suggests July; if December, it wraps around to January).

### 2. 🎙️ Real-Time Voice Input (`VoiceInputHelper.kt`)
* **On-Device Live Speech Recognition**: Uses Android's native `SpeechRecognizer` API with `onPartialResults` streaming.
* **Real-Time On-Screen Updates**: Formats and types digits directly onto the screen as you speak (e.g. speaking *"123 virgula 45"* formats instantly as `123.45`).
* **Smart Numeric Parser**: Converts spoken terms (*virgula*, *punct*, *dot*, *comma*, spaces) into clean decimal numbers.
* **Blinking Indicator & 1-Second Silence Auto-Stop**: Smooth black pulsing animation while listening, automatically stopping after 1 second of silence.
* **Keyboard Integration**: Configured with `KeyboardType.Decimal` for full compatibility with soft keyboard voice typing (Gboard / Samsung Keyboard).

### 3. 📈 Graphical Bar Chart History (`ChartScreen.kt`)
* **Color-Coded Bar Visualizations**:
  * 🟦 **Cold Water (*Apă Rece*)**: Blue bars (`#2196F3`)
  * 🟥 **Hot Water (*Apă Caldă*)**: Red bars (`#F44336`)
* **Value Tags & Horizontal Scrolling**: Displays exact consumption values above each bar with smooth horizontal scrolling for all historical months.
* **Year Filter Chips**: Easily filter chart data by year (e.g. *All Years*, *2026*, *2025*).
* **Averages & Statistics**: Shows average monthly cold and hot water consumption.

### 4. 📜 Historical Records (`HistoryScreen.kt`)
* Card-based monthly list detailing cold/hot water meter index changes (`Old → New`) and consumption breakdowns.
* Ability to edit and update past monthly records.

### 5. ☁️ Cloud Backup & Cross-Device Sync (`CloudSyncDialog.kt` & `FirebaseSyncManager.kt`)
* **Unique 6-Character Backup Code**: Automatically generates an instant code (e.g. `K9B3M7`) per device.
* **1-Tap Clipboard Copy**: Copy code instantly with visual feedback.
* **Cloud Restore**: Enter the 6-character Backup Code on any device to retrieve and load all history and room configurations.

---

## 🛠️ Technology Stack

* **Language**: Kotlin 2.1.0
* **UI Framework**: Jetpack Compose with Material 3
* **Architecture**: Unidirectional Data Flow with Coroutines & StateFlow
* **Persistence**: Jetpack DataStore Preferences + Kotlinx Serialization
* **Speech Recognition**: Android Native `SpeechRecognizer` API
* **Cloud & Networking**: Firebase SDKs (Auth, Firestore) + HTTPS REST Cloud Engine

---

## 📋 TODO List

- [ ] **Automated Firebase Project Integration**:
  - [ ] Add real `google-services.json` from Firebase Console to `app/google-services.json`.
  - [ ] Configure production Cloud Firestore security rules.
- [ ] **Seamless Auto-Load on New Installation**:
  - [ ] Implement Google Sign-In or automatic cloud data load on app reinstall.
  - [ ] Add background auto-sync so changes upload silently without tapping "Sync Now".
- [ ] **PDF & CSV Export**:
  - [ ] Export monthly consumption tables as PDF reports or CSV spreadsheets for building management submission.
