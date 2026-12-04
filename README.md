# Sound Emoticon Generator

**SoundEmoticonGenerator** is an Android application designed to create, customize, export, and share sound-enhanced emoticons and video clips. Users can pair custom images with audio tracks, overlay text, trim audio timing, generate AI images, and share or save the resulting media.

---

## 🚀 Features & Architecture

### 1. 🏠 Main Home Hub (`MainActivity`)
- Central launchpad for the application.
- Navigation shortcuts to **AI Image Generator** and **Video Emoticon Creator**.
- **Direct Dual-File Share**: Pair an image with a sound file (MP3/MP4) and share both files simultaneously via system intent chooser (`ACTION_SEND_MULTIPLE`).
- **Audio Exporter**: Save MP3 audio files directly to the public `Downloads` directory.

### 2. 🎨 AI Image Generator (`GenerateImageActivity`)
- **Prompt-to-Image Generation**: Type natural language prompts to generate matching pictures.
- **Dedicated Share Image Button**: Share generated `.png` images directly to messaging apps.
- **Save to Storage**: Export pictures directly to `Pictures/SoundEmoticons`.
- **Use in Video Emoticon**: One-click transfer of generated images into the Video Emoticon Creator.

### 3. 🎬 Video Emoticon Creator (`VideoEmoticonActivity`)
- **Image + Audio Pairing**: Combine selected images with custom audio tracks.
- **Text Overlay & Trimming**: Add text overlay captions and specify exact start/end trimming times.
- **MP4 Video Export**: Render single `.mp4` video emoticons using **Jetpack Media3 Transformer** saved to `Movies/SoundEmoticons`.
- **Dedicated Share Video Button**: Share generated `.mp4` videos directly to external apps.

---

## ⚠️ Known Issues

- **AI Image Generation Mapping**:
  - Prompts are not always generated exactly as requested. For example, requesting *"a cat and a ball"* may occasionally generate an unrelated background image or a city photo if exact tag matches fail.

---

## 📌 TODO / Roadmap

- [ ] **Animated GIFs Support**: Add support for animated GIF emoticon generation and sharing with audio.
- [ ] **3 Image Candidates**: Offer 3 candidate image choices during AI image generation so users can pick the best result.
- [ ] **Open File Location**: Add an option/button to open saved MP4/MP3 files directly in their File Manager location.
- [ ] **Detailed UI Guidance**: Add more details/guidance on each screen to make feature workflows clear even after long periods of non-use.

---

## 🛠️ Built With

- **Language**: Kotlin
- **Media Engine**: Jetpack Media3 Transformer (`androidx.media3:media3-transformer`)
- **AI Integration**: Google Generative AI (Gemini) & Pollinations AI Engine
- **File Sharing**: Android `FileProvider` (`androidx.core.content.FileProvider`)
- **Storage Management**: Android `MediaStore` API
