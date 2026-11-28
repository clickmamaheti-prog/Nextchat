# NexaChat — Modern Android AI Chat App

**NexaChat** adalah aplikasi AI Chat Android modern (setara pengalaman ChatGPT) yang dibangun dengan **Kotlin**, **Jetpack Compose**, **Material 3**, **MVVM**, **Room Database**, **OkHttp SSE Streaming**, **Android Keystore**, dan **Firebase AI Logic**.

---

## Arsitektur & Struktur Proyek

```text
app/src/main/java/com/example/
├── AppCheckInit.kt                   # Inisialisasi Firebase App Check (Debug & Release)
├── MainActivity.kt                   # Entry point edge-to-edge + Theme + NavHost
├── di/
│   └── AppContainer.kt               # Manual Dependency Injection container
├── data/
│   ├── local/
│   │   ├── Entities.kt               # Room Entities (Conversation, Message, ModelConfig, Preferences, Metadata)
│   │   ├── Daos.kt                   # DAO reactive Flow + pagination + search
│   │   └── NexaDatabase.kt           # Room Database + preset model default
│   ├── security/
│   │   └── SecureCredentialStore.kt  # Enkripsi API Key AES-256-GCM via AndroidKeyStore
│   ├── ai/
│   │   ├── AiModels.kt               # Interface AiProvider & stream events
│   │   ├── SseParser.kt              # Parser SSE real-time OpenAI/DeepSeek & Gemini REST
│   │   ├── FirebaseGeminiProvider.kt # Gemini built-in (Streaming, Vision, PDF, Google Search, Nano Banana)
│   │   ├── OpenAiCompatibleProvider.kt # OpenAI, DeepSeek, Groq, OpenRouter, Ollama, Custom
│   │   ├── DirectGeminiRestProvider.kt # Direct Gemini API (Custom Key & Base URL)
│   │   ├── WebSearchService.kt       # Tavily API + Live DuckDuckGo/Wikipedia fallback
│   │   └── AiProviderRouter.kt       # Modular routing & validasi konfigurasi provider
│   ├── repository/
│   │   └── ChatRepository.kt         # Orkestrasi Room, pagination, streaming anti-duplikasi
│   └── util/
│       ├── MediaAttachmentProcessor.kt # Downsampling gambar, PDF renderer, pembaca dokumen
│       ├── NetworkMonitor.kt         # Monitor koneksi internet real-time
│       └── VoiceAndSpeechManager.kt  # TextToSpeech & SpeechRecognizer
└── ui/
    ├── theme/                        # Obsidian & Electric Teal theme + Plus Jakarta Sans, Inter, JetBrains Mono
    ├── components/                   # MarkdownParser & MarkdownText (Syntax highlighting, Copy Code, Tables)
    ├── navigation/                   # NexaNavHost
    ├── viewmodel/                    # ChatViewModel, ProvidersViewModel, SettingsViewModel
    └── screens/                      # Splash, Onboarding, ChatScreen, Drawer, ModelSelector, Providers, Settings
```

---

## Fitur Utama

- **Real-time Streaming & Kontrol Penuh**: Streaming token via Firebase AI Logic & OkHttp SSE, Stop Generation, Regenerate, Error Retry, dan anti-duplikasi pesan.
- **Markdown & Code Syntax Highlighting**: Heading, bold/italic, tabel, blockquote, link klik-able, serta blok kode dengan syntax highlighting (`JetBrains Mono`) dan tombol **Salin**.
- **Multimodal Vision & Dokumen**: Pilih gambar via Android Photo Picker (tanpa izin storage luas), unggah PDF (dirender + dikirim langsung ke model vision/multimodal) dan file teks/kode.
- **Image Generation**: Pembuatan gambar AI menggunakan `gemini-nano-banana-2.1` (atau `/images/generations` pada provider OpenAI) lengkap dengan simpan lokal & bagikan.
- **Web Search**: Grounding Google Search untuk Gemini, serta pencarian web live (Tavily API / DuckDuckGo & Wikipedia) untuk provider OpenAI-compatible & DeepSeek.
- **Voice Input & Text-to-Speech**: Dikte suara langsung via `SpeechRecognizer` (izin runtime `RECORD_AUDIO`) dan pembacaan jawaban via `TextToSpeech` dengan kecepatan yang bisa diatur.
- **Modular AI Provider & Android Keystore**:
  - Gemini Built-in (`gemini-3.8-flash`, `gemini-4-argon`, `gemini-3.5-flash-lite`, `gemini-nano-banana-2.1`) siap pakai tanpa API Key.
  - OpenAI-compatible (`https://api.openai.com/v1`), DeepSeek (`https://api.deepseek.com`), Direct Gemini API, atau server custom (Groq, OpenRouter, Ollama, LM Studio).
  - Semua API Key dienkripsi dengan **AndroidKeyStore AES-256-GCM**.
- **Room Database Permanen & Pagination**: Menyimpan percakapan, pesan, konfigurasi model, preferensi tema (System/Dark/Light), system prompt, dan metadata secara permanen dengan pencarian & pagination.

---

## Panduan Instalasi & Build APK

### 1. Prasyarat
- Android Studio Ladybug / Meerkat atau Gradle 9+ dengan JDK 17+.
- Android SDK 36 (`minSdk = 24`, `targetSdk = 36`).

### 2. Konfigurasi Firebase & Provider API
- **Gemini Built-in**: Sudah terhubung melalui `app/google-services.json` dan Firebase App Check (`AppCheckInit.kt`). Tidak memerlukan API Key tambahan.
- **OpenAI / DeepSeek / Custom Provider**:
  1. Buka aplikasi **NexaChat** → buka Sidebar → pilih **AI Providers & API**.
  2. Pilih provider (mis. *OpenAI*, *DeepSeek*, atau tap tombol **+** untuk menambah provider custom seperti Groq/Ollama).
  3. Masukkan **Base URL**, **Model ID**, dan **API Key** Anda.
  4. Tap **Tes** untuk memverifikasi koneksi, lalu **Aktifkan**.
- **Tavily Web Search (Opsional)**: Dapat diisi di bagian bawah halaman **AI Providers & API** untuk pencarian web tingkat lanjut pada provider non-Gemini.

### 3. Perintah Build & Pengujian

```bash
# Menjalankan unit test & Robolectric integration test
gradle :app:testDebugUnitTest

# Build Debug APK
gradle :app:assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk

# Build Release APK (membutuhkan KEYSTORE_PATH, STORE_PASSWORD, KEY_PASSWORD untuk upload signing)
gradle :app:assembleRelease
# Output: app/build/outputs/apk/release/app-release.apk
```
