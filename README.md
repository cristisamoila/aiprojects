# YouTube Downloader & Trimmer

An Android application for downloading YouTube videos and trimming custom audio/video clips (`HH:MM:SS` format) directly on your device.

The trimmed files are automatically saved to `Movies/SoundEmoticons` and are specially formatted to be used seamlessly with the **SoundEmoticonGenerator** app.

---

## ✨ Features

- 📥 **Download & Trim YouTube Videos**: Extract specific video or audio sections by specifying a Start Time and End Time (e.g., `00:00:05` to `00:00:30`).
- 🎵 **SoundEmoticonGenerator Integration**: Trimmed clips saved in `Movies/SoundEmoticons` are designed for direct use with the **SoundEmoticonGenerator** application.
- 📲 **Android Share Intent Support**: Share links directly from the YouTube app or browser to YouTube Downloader.
- 🎬 **Quick Actions**:
  - **Deschide fișierul** (*Open File*): Open the newly downloaded clip instantly in your default media player.
  - **Distribuie** (*Share*): Easily share the generated video clip with other apps (WhatsApp, Email, Telegram, etc.).
- 🔍 **Detailed Error Diagnostics**: Real-time error messages, diagnostic logs, and troubleshooting tips if trimming or downloading fails.
- ⌨️ **Smart UX**: Auto-hiding soft keyboard when initiating downloads and clear progress indicators.

---

## 🛠️ Architecture & Tech Stack

- **Language**: [Kotlin](https://kotlinlang.org/)
- **UI & Layout**: Material Design 3, ViewBinding, ScrollView
- **Engine**: [youtubedl-android](https://github.com/junkfood02/youtubedl-android) with FFmpeg post-processing
- **Concurrency**: Kotlin Coroutines & `lifecycleScope`
- **Target SDK**: Android 15 (API level 35 / 37)
- **Build System**: Gradle Version Catalogs (`libs.versions.toml`) & AGP 9.2.1

---

## 📂 Output Folder Structure

Downloaded files are stored in the public `Movies` directory:

```text
/storage/emulated/0/Movies/SoundEmoticons/<video_name>.mp4
```

These files can be scanned by Android's MediaScanner and accessed directly by media players or external apps like **SoundEmoticonGenerator**.

---

## 🚀 Getting Started

1. Clone the repository:
   ```bash
   git clone https://github.com/cristisamoila/aiprojects.git
   ```
2. Open the project in **Android Studio**.
3. Build and run on an Android device or emulator running Android 7.0 (API 24) or higher.

---

## 📄 License

This project is open-source under the MIT License.
