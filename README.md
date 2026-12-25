# Copyright-Free Studio HD — updated Android starter

## Included in this source
- Professional dark navy / blue Compose UI
- Video URL field (opens URL in browser; does not download it)
- Local video picker and preview
- Export settings UI: 720p, 1080p, 2K, 4K, Original
- Frame-rate choices: 30, 60, 90, **120 FPS**, Original
- Quality choices: Standard, High, Maximum
- MP4 format selection
- GitHub Actions workflow to build a debug APK without requiring a checked-in Gradle Wrapper

## Build using GitHub from your phone
1. Download and extract this ZIP.
2. Create a GitHub repository and upload all extracted files, including the hidden `.github` folder.
3. Open the repository's **Actions** tab.
4. Choose **Build Android APK** and tap **Run workflow** (or push a commit to `main`).
5. Wait for the workflow to finish successfully.
6. Open the completed run, download `Copyright-Free-Studio-debug-apk`, extract it, and install the APK on your Android phone.

## Important implementation status
The export screen currently stores and displays the selected output settings, but **actual video transcoding/export is not yet implemented**. Video trimming, splitting, cropping, audio replacement, bitrate control, and writing a new MP4 file still require a media-processing engine and additional code. The 90/120 FPS options are selectable settings only at this stage; the phone and source video must support the requested output for real export.

Only process videos you created, licensed, or have permission to use. This app does not remove copyright, watermarks, or DRM. A lower-resolution source cannot gain genuine 4K detail just by selecting 4K.
