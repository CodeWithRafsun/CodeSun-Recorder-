# CodeSun Screen Studio

> **Excellence in Every Line** — A completely offline, ad-free, native Android screen recording, live annotation, screenshot, and video editing studio built with Kotlin and Jetpack Compose.

## Core Principles

- **100% Offline**: No `INTERNET` permission declared in `AndroidManifest.xml`.
- **Zero Tracking / Zero Ads / Zero Accounts**: No analytics, Firebase, remote APIs, or cloud processing.
- **Hardware-Aware**: Dynamically inspects `MediaCodecList` for supported H.264/HEVC encoders, resolutions, FPS, and audio sample rates.
- **Local-First Storage**: Uses Android `MediaStore`, Storage Access Framework (`DocumentFile`), Room, and DataStore Preferences.

## Architecture

```text
app/src/main/java/com/example/
├── CodeSunApp.kt                     # Manual DI container (StudioRepository)
├── MainActivity.kt                   # Adaptive NavigationBar/Rail shell & launchers
├── ui/theme/                         # CodeSun Dark/Light/System palette, Space Grotesk / Inter / JetBrains Mono
├── core/
│   ├── common/                       # Formatters, filename templates, reusable design system components
│   ├── permissions/                  # Runtime & special overlay permission helpers
│   ├── media/                        # HardwareEncoderDetector, VideoThumbnailLoader, MediaExportEngine
│   └── storage/                      # Room DB (recordings, screenshots, editor projects), DataStore, StorageManager
└── feature/
    ├── home/                         # Hero quick capture, stats, quick settings, storage meter, recents
    ├── recorder/                     # MediaProjection foreground service, MediaCodec+AudioPlaybackCapture engine, RecordScreen
    ├── audio/                        # Live AudioRecord RMS mic level monitor
    ├── overlay/                      # Draggable WindowManager FloatingControlService toolbar
    ├── annotation/                   # Transparent AnnotationOverlayService + full in-app Live Annotation Studio
    ├── gallery/                      # Videos & Screenshots library, search, sort, filters, multi-select, preview
    ├── editor/                       # Filmstrip timeline, trim/split, rotate, speed, mute, audio extract, ColorMatrix, MP4 export
    └── settings/                     # Appearance, accents, density, floating toolbar, SAF folders, privacy, licenses
```

## Build Instructions

### Debug APK (Local)
```bash
./gradlew assembleDebug
```
Output: `app/build/outputs/apk/debug/app-debug.apk`

### Signed Release APK (Local or CI)
Set environment variables (never commit signing credentials):
```bash
export KEYSTORE_PATH=/path/to/my-upload-key.jks
export STORE_PASSWORD=your_store_password
export KEY_PASSWORD=your_key_password
./gradlew assembleRelease
```

### GitHub Releases Automation
Push a tag matching `v*` (e.g. `git tag v1.0.0 && git push origin v1.0.0`) or manually run the **Android Release Build** workflow in GitHub Actions. Configure repository secrets:
- `KEYSTORE_BASE64`
- `STORE_PASSWORD`
- `KEY_PASSWORD`

## Android Platform Notes & Honest Limitations
- **Internal Audio (`AudioPlaybackCapture`)** requires **Android 10 (API 29+)** and respects OS app-level capture restrictions (DRM/protected playback cannot be captured).
- **Floating Toolbar & Live Annotation Overlay** require granting *"Display over other apps"*.
- **Video Editor Export** uses native lossless `MediaExtractor` + `MediaMuxer` for fast offline trim, mute, rotation hint, audio extraction (`.m4a`), and speed retiming. Color adjustments (brightness/contrast/saturation), caption text, and watermarks support live frame preview and high-res still frame snapshot export.
