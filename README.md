# NewsReader

An Android application built with Jetpack Compose that extracts, summarizes, translates, and reads aloud web news articles using Text-to-Speech (TTS).

---

## 📱 Features

- **Web Article Extraction:** Parses web page URLs using Jsoup, stripping ads, banners, and layout clutter to display clean article text.
- **Article Summarization:** Generates bulleted key highlights for quick reading.
- **Text-to-Speech (TTS):** Reads articles or summaries out loud with live word highlighting.
- **Language Translation:** Translates articles to English using Google ML Kit Translate.

---

## 📊 Current Status

- ✅ **BBC Articles:** Working fine! Content extraction, summarization, and TTS reading work smoothly.
- ⚠️ **CNN Articles:** Currently not summarized properly due to CNN's specific HTML layout and dynamic script structure.

---

## 📝 TODO List

- [ ] **Reader Voice Customization:** Add options to change TTS reader voices and language profiles easily.
- [ ] **Speed & Delay Control:** Add controls for speech rate speed and pauses/delays between sentences.
- [ ] **Site Crawler / Batch Reading:** Add feature to fetch and read all top articles automatically from news sites like BBC.

---

## 🛠️ Tech Stack

- **Kotlin** & **Jetpack Compose** (Material 3)
- **Jsoup** (Web Scraping & Parsing)
- **Android Text-to-Speech (TTS)**
- **Google ML Kit Translate**
