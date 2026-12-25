# Madify Android — Architecture (`replica-architect`)

## Platform Decision

- **Framework:** Native Android (Kotlin, `minSdk = 24`, `targetSdk = 35`) using **Android `WebView`** (Chromium) + **AndroidX** (`appcompat`, `material`, `recyclerview`, `webkit`) with minimal footprint (~2–4 MB APK).
- **Build Path:** Standard Gradle project (`settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts`) + **GitHub Actions workflow** (`.github/workflows/build-apk.yml`) to compile the debug/release APK cleanly in the cloud (since Android SDK/JDK/Gradle are not installed on-device).

## Module Map (1:1 mapping from `Madify-Source/src/*.rs`)

| Madify Rust Module | Android Kotlin Class | Responsibility |
| --- | --- | --- |
| `src/ui.rs` | `ThemeRegistry.kt` + `MainActivity.kt` + `res/layout/*` | 12 exact gradient themes (`Api`..`Grafit`), Dark/Light/AMOLED/System modes, 9 Settings sections, Main Menu sheet, Fire Meter sheet |
| `src/scene.rs` | `LivingCraterView.kt` | Procedural Canvas view implementing `Kawah`, `Bara`, `Aurora`, `Batik Api`, `Samudra`, `Nebula` + `phase(hour)` sky + memory-driven `heat` eruption |
| `src/lang.rs` + `assets/lang.txt` | `LangManager.kt` + `assets/lang.txt` | Loads Madify's exact 6-language dictionary (`en`, `id`, `es`, `zh`, `ar`, `vi`), RTL mirroring for Arabic, and `holdUnits()` fix |
| `src/store.rs` | `BrowserStore.kt` | JSON persistence (`settings.json`, `bookmarks.json`, `history.json`, `session.json`, `profiles.json`), `ENGINES` (5), `BLOCKED` ad/tracker list, `isBlocked(url)` |
| `src/engine.rs` | `TabManager.kt` + `MadifyWebViewClient.kt` | Tab lifecycle, pinned/grouped/sleeping/discarded states, Ember self-burning countdown timers, ad/tracker blocking via `shouldInterceptRequest`, no-autoplay, zoom, find-in-page |
| `src/dl.rs` + `src/media.rs` | `DownloadManager.kt` | Resumable HTTP downloader with real-time speed/ETA, pause/resume, notifications, and `.mp4`/`.webm`/`.mp3`/`.m3u8` media sniffer |
| `src/translate.rs` | `TranslateBridge.kt` | In-place DOM translation injection script supporting 10 languages |
| `src/intro.rs` | `IntroActivity.kt` | First-run onboarding (language, theme, wallpaper, search engine) |
| `assets/skrip.js`, `kode.js` | `app/src/main/assets/` | Copied directly from `Madify-Source/assets/` |

## Data Flow & Privacy

- All data stays local in `context.filesDir/profiles/<profileId>/`.
- Private tabs and **Ember tabs** use isolated non-persisted state; when an Ember timer expires (`burn_min`: 5/10/30/60), the tab is destroyed, its WebView cache/history are cleared, and cookies for its session are wiped.
- **Fire Meter** polls `ActivityManager.getMemoryInfo` + `Runtime.getRuntime()` + `Debug.MemoryInfo` and updates both the toolbar badge and `LivingCraterView.heat`.
