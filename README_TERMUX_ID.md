# JarTools Native Java v2.2 — Termux build

## Requirements
- Termux with JDK 17
- Gradle 8.13 (Android Gradle Plugin 8.13.0)
- Android SDK platform 36 and build-tools 36.0.0
- Internet access to Maven Central for Android, yt-dlp and FFmpeg runtime dependencies

## Build (non-root)
Extract the ZIP to `/storage/emulated/0/Download/JarTools`, then copy it into Termux's private home directory before building:

```bash
pkg update -y
pkg install openjdk-17 wget unzip -y
termux-setup-storage
cd $HOME
wget https://services.gradle.org/distributions/gradle-8.13-bin.zip -O gradle-8.13-bin.zip
unzip -oq gradle-8.13-bin.zip
mkdir -p $HOME/JarTools-build
cp -r /storage/emulated/0/Download/JarTools/. $HOME/JarTools-build/
```

Set Android SDK variables after installing/copying SDK:

```bash
export JAVA_HOME=$PREFIX
export ANDROID_HOME=$HOME/android-sdk
export ANDROID_SDK_ROOT=$ANDROID_HOME
export PATH=$PATH:$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin
```

Build and copy APK:

```bash
cd $HOME/JarTools-build
$HOME/gradle-8.13/bin/gradle --no-daemon assembleDebug
mkdir -p /storage/emulated/0/Download/Termux/JarTools-APK
cp app/build/outputs/apk/debug/app-debug.apk /storage/emulated/0/Download/Termux/JarTools-APK/JarTools-v2.2.apk
```

## v2.2 notes
- Compression invokes the bundled FFmpeg executable from the youtubedl-android FFmpeg runtime, not Media3 Transformer.
- FFmpeg runtime is extracted into the app's private no-backup directory on first initialization.
- If the app shows FFmpeg runtime unavailable, inspect the bundled runtime layout/ABI on the device before attempting compression.
- TikTok metadata is obtained through yt-dlp's `getInfo`; MP4 download is copied to Android MediaStore under `Movies/JarTools/TikTok`.
- Android 10+ uses scoped MediaStore insertion. No root access is required.
- This source package has not been built or device-tested in this environment. Verify on the target Android device.
