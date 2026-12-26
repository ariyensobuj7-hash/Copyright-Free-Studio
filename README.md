# CFS Studio (Copyright Free Studio)

A simple, on-device Android video editor built with Kotlin and Jetpack Compose.
Black & blue premium dark theme (light theme available in Settings).

Package: `com.cfsstudio.videoeditor` · minSdk 29 · target/compile SDK 34

## Features

- **Dashboard** – Create New Project, Import Video (gallery/files picker),
  Recent Projects, Templates, Export History, Settings, Help
- **Editor**
  - ExoPlayer preview with play/pause, seek bar, ±10s skip
  - Trim start/end with sliders or "set at current position"
  - Speed 0.5x / 0.75x / 1x / 1.25x / 1.5x / 2x (audio stays in sync on export)
  - Rotate 0/90/180/270°, aspect ratios Original, 16:9, 9:16, 1:1, 4:3, 3:4, 21:9
  - Filters: Vivid, Grayscale, Sepia, Warm, Cool, Invert
  - Brightness / contrast / saturation sliders
  - Title text overlay + subtitle line, previewed and burned into the export
  - Volume slider and mute
- **Export** – real rendering with Media3 Transformer, progress bar, cancel,
  Original / 720p / 1080p, saved to `Movies/CFSStudio` via MediaStore
- **Templates** – presets that apply aspect ratio, filter, text and resolution
- **Persistence** – projects and export history are saved on the phone and
  restored on restart; reopen or delete from the lists
- **Settings** – dark/light theme, default export resolution, About,
  Privacy Policy and Terms screens

See `BUILD_REPORT.md` for what is implemented vs. known limitations.

## Build with GitHub Actions (recommended)

1. Create a GitHub repository and push this project to it
   (the `.github/workflows/build-apk.yml` file must be included).
2. GitHub will run the **Build APK** workflow automatically on push to
   `main`/`master`, or start it manually from the **Actions** tab
   ("Build APK" → "Run workflow").
3. When it finishes, open the workflow run and download the
   **CFS-Studio-debug-apk** artifact – inside is `app-debug.apk`.
4. Copy the APK to your phone and install it (allow "install unknown apps"
   for your file manager if Android asks).

The workflow sets up JDK 17 and the Android SDK, installs platform 34 +
build-tools 34.0.0, and runs `assembleDebug` with Gradle 8.7.

## Build locally

Requirements: JDK 17 and the Android SDK (platform 34, build-tools 34.0.0).

```bash
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Or open the project in Android Studio and press Run.

## Tech stack

- Kotlin 2.0.20, Jetpack Compose (BOM 2024.09.00), Material 3
- Android Gradle Plugin 8.5.2, Gradle 8.7
- Media3 1.4.1 (ExoPlayer, UI, Transformer, Effect)
- No ads, no analytics, no network use – editing and exporting are fully
  on-device. Only edit videos you own or have permission to use.
