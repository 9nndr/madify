# Madify -> Android Replica Recon Map

**Target App:** Madify v1.2.1 (Windows 10/11 native Rust browser)
**Target Platform:** Android (Kotlin + Android WebView + Jetpack/Material or native Canvas)
**Workflow:** `Jakeschincariol/replica-skill` (`recon -> architect -> design -> build -> test -> diff`)

## Sources

| Source | URL | What it provides |
| --- | --- | --- |
| Release & Docs repo | https://github.com/madriztra/Madify | Feature overview, screenshots, README |
| Open Source repo | https://github.com/madriztra/Madify-Source | Exact Rust logic (`ui.rs`, `store.rs`, `scene.rs`, `lang.rs`, `engine.rs`, `dl.rs`, `media.rs`, `translate.rs`), assets (`lang.txt`, `icon.png`, `logo.png`, `skrip.js`, `kode.js`) |
| Reference screenshots | `upstream/Madify-Source/screenshot/*.png` | 7 reference PNGs (`1-home-kawah.png`..`7-semua-tema.png`) |

## Screen Inventory

| ID | Screen | Route / Trigger | Purpose | Key Components | States Seen |
| --- | --- | --- | --- | --- | --- |
| S01 | Welcome / Intro | First run (`!welcomed`) | Theme, wallpaper, language, search engine onboarding | Hero logo, language selector, theme swatches, finish button | Default, RTL |
| S02 | Start Page (Home) | New tab / `madify://home` | Living Crater / 6 procedural wallpapers, clock, greeting, search bar, bookmark tiles, quick chips | Procedural canvas (`scene.rs`), clock (12h/24h), greeting + date, search pill, bookmark grid, bottom action chips | Morning/noon/evening/night sky, low/med/high memory heat, empty bookmarks, custom wallpaper, RTL |
| S03 | Active Browser View | Navigating to URL | Render web pages with top/bottom address bar, progress bar, tab switcher, Fire Meter pill | WebView, SSL/lock indicator, URL bar, reload/stop, star, translate, media download, Fire Meter badge | Loading, loaded, offline/error, dark/light, compact mode, find-in-page bar |
| S04 | Tab Switcher & Groups | Tab count button | Manage normal, pinned, grouped, sleeping, and Ember (self-burning) tabs | Tab cards, group color headers (1..6), collapse toggle, pin badge, sleep indicator, Ember countdown timer | Empty, filled, grouped, collapsed, Ember burning countdown, sleeping tab |
| S05 | Fire Meter / Memory Sheet | Tap Fire Meter badge | Show live RAM usage, ceiling limit, sleep all background tabs button, never-sleep site list | Radial/bar gauge, MB counter, ceiling chips (Off/500/800/1500), "Sleep other tabs" button, awake list | Cool, warm, hot (>limit), no limit |
| S06 | Main Menu Sheet | Menu button | Gradient ribbon header, quick action tiles, zoom controls (-/100%/+), shortcuts to pages | Gradient banner, tiles (New Tab, Ember Tab, Private, History, Bookmarks, Downloads, Settings), zoom row | Dark, light, AMOLED, RTL |
| S07 | Settings (9 sections) | Menu -> Settings | Configure Appearance, Madify Signature, Performance, Privacy, General, Shortcuts, Account/Profiles, DNS, About | Section tabs/list (Tampilan, Khas Madify, Performa, Privasi, Umum, Pintasan, Akun, DNS, Tentang), toggles, chips, swatches | All 9 sections, custom wallpaper picker, custom DoH field |
| S08 | Bookmarks Manager | Menu / Bar / Home | View, search, add, edit, delete, reorder, folder filter, import/export HTML bookmarks | Folder chips, draggable/reorderable rows, add/rename dialogs, import/export buttons | Empty, filled, inside folder, search active |
| S09 | History | Menu -> History | Browse grouped visit history, search, delete single entry or clear all | Date headers, search box, favicon badge, swipe/delete, clear all confirm | Empty, filled, search empty |
| S10 | Downloads & Media | Menu -> Downloads / Media button | Track downloads with real speed, ETA, pause/resume/cancel; detect direct video/audio/HLS streams | Progress cards, speed/ETA text (`hold_units` for RTL), pause/resume/open/delete, media detector sheet | Empty, downloading, paused, completed, failed |
| S11 | Page Translate Bar | Translate button / quick selection | Translate page content in-place across 10 target languages | Language picker dropdown, progress spinner, revert button | Idle, translating, done, error |
| S12 | Profiles Sheet | Settings -> Account / Menu | Create, switch, rename, and delete isolated browser profiles | Profile list, active check, create/rename dialog | Single profile, multiple profiles |

## User Flows

- **F01 First-run onboarding:** `S01 -> pick language/theme/engine -> S02` (3 taps)
- **F02 Open & search a site:** `S02 -> type query in search pill -> S03` (1 tap + enter)
- **F03 Create Ember self-burning tab:** `S06 -> Ember Tab -> S03 (timer ticking) -> auto-burn & wipe cookies/history at expiry`
- **F04 Cool down memory with Fire Meter:** `S03 -> tap Fire Meter -> S05 -> tap Sleep Other Tabs` (2 taps)
- **F05 Switch theme & live wallpaper:** `S06 -> S07 (Appearance) -> pick 1 of 12 themes + 1 of 6 wallpapers -> instant recolor`
- **F06 Manage bookmarks in folders:** `S03 -> star -> S08 -> create folder / reorder / export HTML`
- **F07 Download file or HLS media:** `S03 -> download trigger -> S10 -> pause / resume / open`
- **F08 Switch language to Arabic (RTL):** `S07 (General) -> اللغة العربية -> entire UI mirrors RTL`

## Components

- Theme-aware gradient pill button, segmented chip selector, toggle switch, swatch picker (12 gradients), wallpaper preview card (6 procedural), favicon letter badge (hash -> theme gradient), tab card (normal/pinned/sleeping/Ember), download progress card, bottom sheet/modal dialog, RTL-safe unit formatter (`hold_units`).

## Data Model (from `src/store.rs`)

- **Settings:** `engine` (0..4), `adblock` (bool), `sleep_secs` (15/30/60/300), `discard_min` (0/5/15/30), `restore` (bool), `bookmark_bar` (bool), `bar_home` (bool), `wallpaper` (`tema:0..5` | `file:...`), `accent` (0..11), `mode` (0=system, 1=dark, 2=light, 3=amoled), `live_wall` (bool), `mem_limit` (0/500/800/1500), `burn_min` (5/10/30/60), `lang` (0..5), `dns` (0..7), `dns_own` (String), `updates` (bool), `welcomed` (bool), `compact` (bool), `tools` (u32 bitmask), `home` (u32 bitmask), `awake` (`Vec<String>`), `tr_lang` (String), `tr_quick` (bool), `no_autoplay` (bool), `downloads` (String).
- **Bookmark:** `url`, `title`, `folder`.
- **Visit:** `url`, `title`, `time` (epoch secs).
- **SavedTab / Tab:** `id`, `url`, `title`, `pinned`, `group` (0..6), `ember_expires_at` (optional), `private`, `sleeping`, `discarded`, `zoom`.
- **Group:** `color` (1..6), `name`, `collapsed`.
- **Profile:** `id`, `name`, `active`.
- **DownloadItem:** `id`, `url`, `filename`, `mime`, `total_bytes`, `downloaded_bytes`, `speed_bps`, `eta_secs`, `state` (running/paused/done/failed), `is_hls`.

## Platform Constraints (Cannot Be 1:1 on Standard Android WebView)

1. **Chrome Web Store `.crx` / unpacked extensions (`crx.rs`, `ext.rs`)** — Marked `skip`: Android's built-in `WebView` has no Chromium Extension runtime API; supporting CRX3 requires shipping a full GeckoView/Chromium fork (100+ MB APK).
2. **Low-level Win32/GDI+/WinHTTP (`gfx.rs`, `shell.rs`)** — Replaced natively with Android Canvas / Kotlin / `HttpURLConnection`.
3. **Direct DoH resolver inside WebView** — Marked `partial`: Android `WebView` uses system DNS / Private DNS; our app stores the DoH preset, provides a one-tap link to Android Private DNS settings, and supports an optional in-app DoH-preflight / resolver guide.
