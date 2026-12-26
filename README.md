# CFS Studio, updated (not yet compiled or device-tested)

## Architecture
MainActivity (import) -> Editor (preview, controls) -> Export (Media3 Transformer, MediaStore).

## Build and install
- Android Studio: open this folder, sync, Run. Android 10 or newer.
- GitHub: upload the folder contents (including .github) to a repository, open Actions,
  download `cfs-debug-apk`, unzip and install the APK.

## Test
Import a video; trim; change speed and rotation; export; play the file from Movies/CFS Studio.
Also try Cancel, a portrait video, and H.265. Keep the app open while exporting.

## Not included yet
Dashboard, split, subtitles, transitions, audio quality, background export, default quality preset names.

## Signed release
1. Create a keystore once and keep it safe and private:
   `keytool -genkeypair -v -keystore release.jks -alias cfs -keyalg RSA -keysize 2048 -validity 10000`
2. In GitHub repository Settings > Secrets > Actions add KEYSTORE_BASE64 (base64 of release.jks),
   KEYSTORE_PASSWORD, KEY_ALIAS (cfs) and KEY_PASSWORD.
3. Run the "Signed release" workflow.
