# Qr Craft

**Qr Craft** (`com.bymusta.qrcraft`) is a fast, modern, **100% offline** Android QR code and barcode scanner & studio built with **Kotlin** and **Jetpack Compose**. It features a persistent Quick Settings Tile tailored for **Android 12 (API 31) and MIUI 14**, direct lock-screen scanning with secure unlock prompts, local encrypted-free Room history, a **14-type QR generator**, full visual customization (dot shapes, finder patterns, gradients, frames, captions, logos/icons), and multi-format export (**PNG / JPG / editable SVG**).

> **Zero Ads • Zero Tracking • Zero Subscriptions • Zero Internet Permission**

---

## Table of Contents

- [Highlights](#highlights)
- [Features](#features)
  - [Quick Settings TileService](#quick-settings-tileservice)
  - [Lock Screen Scanning & MIUI 14 Support](#lock-screen-scanning--miui-14-support)
  - [Offline Scanner](#offline-scanner)
  - [Local History](#local-history)
  - [14-Type QR Generator](#14-type-qr-generator)
  - [QR Visual Customization Studio](#qr-visual-customization-studio)
  - [Logos & Built-in Vector Icons](#logos--built-in-vector-icons)
  - [Multi-Format Export (PNG, JPG, SVG)](#multi-format-export-png-jpg-svg)
- [Privacy & Permissions](#privacy--permissions)
- [Tech Stack](#tech-stack)
- [Project Structure](#project-structure)
- [Build Configuration](#build-configuration)
- [Getting Started & Local Build](#getting-started--local-build)
- [GitHub Actions CI/CD](#github-actions-cicd)
- [MIUI 14 Setup Guide](#miui-14-setup-guide)
- [Recommended Physical Device Checks](#recommended-physical-device-checks)

---

## Highlights

- **100% Local Processing**: All scanning (ML Kit Barcode Scanning), QR encoding (ZXing Core), SVG rendering (AndroidSVG), and history storage (Room) run exclusively on-device.
- **Bilingual & Full RTL Support**: Seamless **English** and **Arabic (`values-ar`)** UI with full right-to-left layout support and locally bundled typography (`IBM Plex Sans Arabic` + `JetBrains Mono`).
- **Dark-First Material 3 UI**: Clean emerald & obsidian palette supporting System, Dark, and Light themes.
- **Zero Storage Permissions**: Gallery logo picking, document picking (`OpenDocument`), "Save As" (`CreateDocument`), `MediaStore`, and `FileProvider` sharing require no legacy storage permissions.
- **Android 12 & MIUI 14 Hardened**: Dedicated `TileService` and isolated lock-screen `ScannerActivity` designed to prevent disappearing tiles, reopen loops, torch leaks, or keyguard stalls.

---

## Features

### Quick Settings TileService
- Standalone `ScanQuickTileService` registered in `AndroidManifest.xml` with `BIND_QUICK_SETTINGS_TILE`.
- Syncs tile state using `TileService.requestListeningState()`.
- Uses `Build.VERSION.SDK_INT` guards to stay fully compatible with Android 12 (API 31) while safely supporting newer APIs.
- Launches `ScannerActivity` using immutable `PendingIntent` flags (`FLAG_IMMUTABLE | FLAG_UPDATE_CURRENT`).

### Lock Screen Scanning & MIUI 14 Support
- Dedicated `ScannerActivity` configured with:
  - `android:showOnLockScreen="true"`
  - `android:showWhenLocked="true"`
  - `android:turnScreenOn="true"`
  - `android:taskAffinity=""`
  - `android:excludeFromRecents="true"`
  - `android:launchMode="singleTop"`
  - `android:exported="false"`
- Isolating `ScannerActivity` prevents dragging `MainActivity` behind the keyguard or triggering reopen loops.
- When the device is locked and a scan requires an external or sensitive action (opening a URL, copying, sharing, saving), the result is kept safely and the user is prompted to unlock first.
- Built-in **MIUI & Lock Screen Setup** screen (`MiuiPermissionsScreen`) powered by `MiuiPermissionHelper`, providing direct shortcuts to MIUI **Other Permissions / Show on Lock Screen**, **Autostart**, **Battery Optimization**, **Notifications**, and **App Details**, with safe fallback to `Settings.ACTION_APPLICATION_DETAILS_SETTINGS` on standard Android devices.

### Offline Scanner
- Powered by **CameraX** + **ML Kit Barcode Scanning** (offline, on-device).
- Supports live camera scanning and gallery image scanning via the zero-permission Android **Photo Picker** (`PickVisualMedia`).
- **Torch (Flash)** toggle with automatic turn-off on pause/stop to prevent hardware lockups during quick lock-screen exits.
- Tap-to-focus support and optional sound/haptic feedback on detection.
- Safe analyzer lifecycle management to prevent memory leaks.

### Local History
- Stored offline in **Room** (`QuickScanDatabase` **v2** with non-destructive `MIGRATION_1_2` adding the `styleSummary` column).
- Search bar and filter chips: **All**, **Created**, **Links**, **Barcodes**, and **Text**.
- Clear **Created** vs **Scanned** badges, plus the saved QR design summary (`styleSummary`) displayed on generated items.
- Quick actions per item: **Open** (for openable links/actions), **Copy**, **Share**, **Delete**, and **Clear All** (with confirmation dialog).

### 14-Type QR Generator
Unified validation and encoding through `QrPayloadBuilder`:

| Type | Format / Payload |
| --- | --- |
| Plain Text | Raw UTF-8 text |
| Website URL | `https://...` (validated) |
| Wi-Fi | `WIFI:T:WPA/WEP/nopass;S:SSID;P:PASSWORD;H:true/false;;` |
| WhatsApp | `https://wa.me/<phone>?text=<encoded_text>` (sanitized international digits) |
| Phone | `tel:<number>` |
| SMS | `SMSTO:<number>:<message>` |
| Email | `mailto:<email>?subject=...&body=...` |
| vCard | `vCard 3.0` (name, phone, email, company/org) |
| Location | `geo:<lat>,<lng>` (validated bounds) |
| Calendar Event | `BEGIN:VEVENT ... END:VEVENT` |
| Telegram | Clean Telegram URL template |
| YouTube | Clean YouTube URL template |
| Instagram | Clean Instagram URL template |
| LinkedIn | Clean LinkedIn URL template |

Includes live preview of the final encoded payload with one-tap copy.

### QR Visual Customization Studio
Implemented across `QrStyleConfig`, `QrCustomRenderer`, and the tabbed `QrStyleEditor` UI (rendered directly from ZXing's raw `ByteMatrix`):

- **Shapes**
  - **Data Dot Shapes**: Square, Circle (Dots), Rounded, Horizontal Pill (connected), Vertical Pill (connected), Diamond.
  - **Finder Frame Shapes** (3 corners): Square, Circle, Rounded, Leaf (diagonal/asymmetric).
  - **Finder Pupil Shapes**: Square, Circle, Rounded Dot.
  - **Alignment Patterns**: Toggle whether alignment patterns match the chosen module shape.
  - **Timing Patterns**: Toggle rendering timing pattern modules as small dots.
- **Colors & Gradients**
  - Solid foreground, **Linear Gradient** (with `0°–360°` angle slider), or **Radial Gradient**.
  - Independent Finder Frame & Finder Pupil colors.
  - Curated high-contrast foreground & background swatches.
  - **Transparent Background** option (PNG & SVG) with a live checkerboard preview backdrop.
  - Automatic WCAG contrast check (`ColorUtils.calculateContrast`) with low-contrast scan warning (`< 3.5`).
- **Frame & Quiet Zone**
  - Optional rounded outer border frame with selectable color.
  - **Quiet Zone** slider enforced between **4 and 8 modules** for reliable scanning.
  - Optional caption/label below the QR code (up to 36 characters).
- **Error Correction & Sizing**
  - Selectable **ECC levels**: `L`, `M`, `Q`, `H`.
  - Automatically upgrades ECC to **`H` (30%)** when a center logo is active.
  - Output resolutions: **512px**, **1024px**, **2048px** (interactive preview capped at 768px for snappy performance).

### Logos & Built-in Vector Icons
Managed by `QrLogoAssets`:
- **6 Built-in Vector Icons**: Link, Wi-Fi, WhatsApp, Phone, Email, Location (rendered as native vector `<path>` in both Canvas and SVG exports).
- **Custom Logo Upload**: Uses `ActivityResultContracts.OpenDocument()` filtered to `image/svg+xml`, `image/png`, and `image/jpeg`.
- **Safe SVG Parsing**: Validates file size (`<= 2 MB` for SVG, `<= 12 MB` for raster images), strips `<script>` tags, XML/DOCTYPE prologs, and inline `on*` event handlers, ensures `viewBox` dimensions, and renders crisply via **AndroidSVG (`1.4`)**.
- **Controls**: Logo size ratio (`12%`–`22%`), padding ratio (`8%`–`28%`), background mask shape (**Rounded Square**, **Circle**, **None**), and one-tap **Remove Logo**.

### Multi-Format Export (PNG, JPG, SVG)
Managed by `QrSvgExporter` and `QrExportHelper`:

| Format | Details | Default MediaStore Location |
| --- | --- | --- |
| **PNG** | Lossless raster (`512` / `1024` / `2048px`), supports transparent background | `Pictures/QrCraft` |
| **JPG** | Compact JPEG (`95%` quality), automatically forces opaque solid background (white fallback) | `Pictures/QrCraft` |
| **SVG** | Pure editable vector generated directly from ZXing `ByteMatrix` with semantic layers | `Downloads/QrCraft` (API 29+) |

**Editable SVG Layer Structure** (compatible with Affinity Suite, Adobe Illustrator, and Inkscape):
- `<defs>` — linear / radial gradients
- `<g id="qr-background">` — optional solid background
- `<g id="qr-frame">` — optional outer border frame
- `<g id="qr-data-modules">` — single merged compound `<path>`
- `<g id="qr-finders">` — `evenodd` finder rings and pupils grouped for easy recoloring
- `<g id="qr-logo">` — vector `<path>` (built-in icons), sanitized nested `<svg>` (uploaded SVG), or Base64 `data:` `<image>` (uploaded PNG/JPG)
- `<g id="qr-caption">` — optional text label

Additional export actions:
- **Save As…** via `ActivityResultContracts.CreateDocument()` with exact format MIME type.
- **Share** via `FileProvider` (`cacheDir/qr_share/`) with automatic cleanup of old temporary files.
- **Save to History** stores the payload and visual style summary locally.

---

## Privacy & Permissions

Only two permissions are declared in `AndroidManifest.xml`:

| Permission | Purpose |
| --- | --- |
| `android.permission.CAMERA` | Runtime permission for live QR/barcode scanning |
| `android.permission.VIBRATE` | Install-time permission for optional scan haptic pulse |

**Not requested:** `INTERNET`, `ACCESS_NETWORK_STATE`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`.

Hardware features (`camera`, `camera.autofocus`, `camera.flash`) are marked `android:required="false"` so the app remains installable on devices without a camera or flash (gallery scanning still works).

---

## Tech Stack

| Category | Library / Tool | Version |
| --- | --- | --- |
| Language | Kotlin | `2.4.21` |
| UI | Jetpack Compose BOM / Material 3 | `2026.06.01` |
| Build System | Android Gradle Plugin (AGP) / Gradle | `9.1.1` / `9.3.1` |
| Symbol Processing | KSP | `2.3.14` |
| Camera | AndroidX CameraX (`core`, `camera2`, `lifecycle`, `view`) | `1.5.0` |
| Barcode Scanning | Google ML Kit Barcode Scanning (on-device) | `17.3.0` |
| QR Encoding | ZXing Core (`com.google.zxing:core`) | `3.5.3` |
| SVG Rendering | AndroidSVG (`com.caverock:androidsvg-aar`) | `1.4` |
| Persistence | AndroidX Room (`runtime`, `ktx`, `compiler`) | `2.7.0` |
| Async | Kotlinx Coroutines (`core`, `android`) | `1.10.2` |
| Lifecycle | AndroidX Lifecycle / ViewModel Compose | `2.8.7` |
| Testing | JUnit 4, Robolectric, Coroutines Test | `4.13.2` / `4.16.1` |

---

## Project Structure

> **Note on Identifiers:** The published app ID is **`com.bymusta.qrcraft`** (`applicationId`), while the internal resource/source namespace remains **`com.example`** (`namespace`) to preserve generated `R` references and directory layout safely.

```text
.
├── .github/
│   └── workflows/
│       └── build-apk.yml          # GitHub Actions CI/CD workflow
├── app/
│   ├── build.gradle.kts           # Module Gradle config & signingConfigs
│   ├── proguard-rules.pro         # Keep rules for ZXing & AndroidSVG
│   └── src/main/
│       ├── AndroidManifest.xml    # TileService, ScannerActivity, FileProvider
│       ├── res/
│       │   ├── values/strings.xml     # English strings
│       │   ├── values-ar/strings.xml  # Arabic (RTL) strings
│       │   └── xml/file_paths.xml     # FileProvider cache path (qr_share/)
│       └── java/com/example/
│           ├── MainActivity.kt
│           ├── QuickScanApp.kt
│           ├── ScanQuickTileService.kt
│           ├── ScannerActivity.kt
│           ├── data/
│           │   ├── AppPreferences.kt
│           │   ├── QuickScanDatabase.kt      # Room DB v2 + MIGRATION_1_2
│           │   ├── ScanHistoryDao.kt
│           │   ├── ScanHistoryEntity.kt      # Includes styleSummary
│           │   └── ScanHistoryRepository.kt
│           ├── qr/
│           │   ├── CreateQrScreen.kt         # Generator UI, picker, export actions
│           │   ├── CreateQrViewModel.kt      # State, preview, export builders
│           │   ├── QrCustomRenderer.kt       # Exact ByteMatrix Canvas renderer
│           │   ├── QrExportHelper.kt         # MediaStore, SAF Save As, FileProvider
│           │   ├── QrFormFields.kt           # Dynamic forms for all 14 types
│           │   ├── QrGenerator.kt            # Legacy/basic ZXing bitmap helper
│           │   ├── QrLogoAssets.kt           # Built-in vector icons & SVG/raster loader
│           │   ├── QrPayloadBuilder.kt       # Unified payload builder & validator
│           │   ├── QrStyleConfig.kt          # Shapes, gradients, swatches, export enums
│           │   ├── QrStyleEditor.kt          # Tabbed Material 3 customization panel
│           │   ├── QrSvgExporter.kt          # Pure layered editable SVG exporter
│           │   └── QrType.kt                 # QR type & ECC definitions
│           ├── scanner/
│           │   ├── BarcodeAnalyzer.kt        # CameraX + ML Kit frame analyzer
│           │   ├── ScanResultSheet.kt        # Result actions & lock-screen prompt
│           │   ├── ScannerScreen.kt          # Camera preview, torch, Photo Picker
│           │   └── ScannerViewModel.kt
│           ├── ui/
│           │   ├── HistoryScreen.kt          # Searchable history with badges & styles
│           │   ├── HomeScreen.kt             # Dashboard, tile pin helper, shortcuts
│           │   ├── MainViewModel.kt
│           │   ├── MiuiPermissionsScreen.kt  # Guided MIUI 14 & lock-screen setup
│           │   ├── SettingsScreen.kt         # Scanner behavior, theme, language
│           │   └── theme/                    # ColorScheme, Typography, Shapes
│           └── util/
│               ├── LocaleHelper.kt
│               ├── MiuiPermissionHelper.kt   # MIUI intents + App Details fallback
│               ├── ScanActionHelper.kt
│               └── ScanFeedback.kt
├── gradle/
│   ├── libs.versions.toml         # Version Catalog
│   └── wrapper/
│       └── gradle-wrapper.properties  # Gradle 9.3.1
└── metadata.json
```

---

## Build Configuration

| Setting | Value |
| --- | --- |
| App Name | `Qr Craft` |
| `applicationId` | `com.bymusta.qrcraft` |
| `namespace` | `com.example` |
| `minSdk` | `24` (Android 7.0) |
| `compileSdk` | `37` |
| `targetSdk` | `37` |
| `versionCode` / `versionName` | `1` / `1.0` |
| Java Compatibility | `VERSION_11` (CI runs JDK 17 Temurin) |

---

## Getting Started & Local Build

### Prerequisites
- **JDK 17** (Eclipse Temurin recommended)
- **Android Studio** with Android SDK installed
- Internet connection only during the initial Gradle dependency sync

### Build Commands

```bash
# Clone the repository
git clone https://github.com/mbdesigny/Qr-Craft.git
cd Qr-Craft

# Build Debug APK
./gradlew assembleDebug

# Build Release APK (requires KEYSTORE_PATH, STORE_PASSWORD, KEY_PASSWORD env vars)
./gradlew assembleRelease

# Run local JVM / Robolectric unit tests
./gradlew :app:testDebugUnitTest
```

Output APKs are placed at:
- Debug: `app/build/outputs/apk/debug/app-debug.apk`
- Release: `app/build/outputs/apk/release/app-release.apk`

---

## GitHub Actions CI/CD

The workflow in `.github/workflows/build-apk.yml` runs on every push/pull request to `main` or `master` (and manually via `workflow_dispatch`):

1. Checks out the repository and verifies `gradle/wrapper/gradle-wrapper.properties` (uses `./gradlew` when present).
2. Sets up **JDK 17 (Temurin)**, **Android SDK** (reusing preinstalled `cmdline-tools`), and **Gradle** with caching enabled.
3. Ensures `debug.keystore` exists.
4. Prepares the release signing keystore:
   - If configured, uses **GitHub Secrets** (`KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`, and optional `KEY_ALIAS` which is automatically aligned to `upload`).
   - If secrets are not set, generates a temporary signing keystore so CI builds still succeed cleanly.
5. Runs `assembleDebug assembleRelease --no-daemon --stacktrace` and captures logs to `build-all.log`.
6. Verifies both APK outputs exist and are non-empty.
7. Uploads artifacts:
   - `Qr-Craft-debug-apk`
   - `Qr-Craft-release-apk`
   - `Qr-Craft-build-logs` (only on failure)

---

## MIUI 14 Setup Guide

On Xiaomi / Redmi / POCO devices running MIUI 14, open **Settings → Lock Screen & MIUI Permissions** inside **Qr Craft** and configure:

1. **Other Permissions**: Enable **Show on Lock screen** and **Display pop-up windows while running in the background**.
2. **Autostart**: Enable so the Quick Settings Tile remains registered across reboots.
3. **Battery Optimization**: Set to **No restrictions** to avoid delayed tile launches.
4. **Pin the Tile**: Swipe down twice on the notification shade → tap **Edit** → drag **QuickScan** into your active Quick Settings tiles.

---

## Recommended Physical Device Checks

Before releasing a new build, verify on a physical device (especially Android 12 / MIUI 14):

1. Pin the **QuickScan** tile, lock the screen, and launch the scanner directly from Quick Settings.
2. Toggle the torch on and immediately exit/lock the screen to confirm the flashlight shuts off cleanly.
3. Scan a URL while locked and verify the app holds the result until the device is unlocked.
4. Generate QR codes with **gradients**, **custom finder colors**, **uploaded SVG/PNG/JPG logos**, and **outer frames**, then test scanning the exported **PNG**, **JPG**, and **SVG** outputs with multiple camera apps.
5. Open an exported **SVG** in Illustrator, Inkscape, or Affinity Designer to confirm separate editable layers (`qr-background`, `qr-frame`, `qr-data-modules`, `qr-finders`, `qr-logo`, `qr-caption`).
6. Switch app language between **English** and **Arabic** to verify RTL alignment and localized labels.
