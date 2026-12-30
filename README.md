# Music Player for Android

A simple player for MP3, M4A, and FLAC files on Android 8.0 and later.

The interface automatically uses the device language: German, English, French, or Russian. English is used for other languages. On Android 13 and later, the language can also be selected in the Android app settings.

## Usage

1. Use **Choose folder** to grant access to a local music folder. The app remembers this permission.
2. Tap a track in the alphabetical list. Playback starts there and continues to the end of the list. Subfolders are not searched.
3. Use the **Previous track**, **Play/Stop**, and **Next track** icons to control playback. After stopping, the current track starts from the beginning when played again. After the list ends, **Play** starts again from the first track.

With **Random playback** switched on, tracks play in random order without end: once the end of the random order is reached, the tracks are shuffled again.

Playback continues in the background and can be controlled through the Android media notification. On Android 13 and later, you can grant notification permission for this. Without it, the notification may not be visible in the notification drawer.

Folder selection uses Android's system picker; general storage permission is not required. M4A files containing ALAC are played using the bundled FFmpeg software decoder. Support for other audio codecs depends on the device.

## Android Auto

First, choose a music folder on your phone. You can then select a track under **Music Player → Tracks** in Android Auto. Playback continues from that track to the end of the list; the standard vehicle controls manage playback and track selection. Folders can only be selected on the phone.

For a directly installed debug APK, allow unknown sources in the Android Auto developer settings. You can test using a vehicle or the [Android Auto Desktop Head Unit](https://developer.android.com/training/cars/testing/dhu); only test the controls while stationary. The GitHub workflow builds the app but does not run an Android Auto device test.

## Building the APK

The **Android APK** GitHub Actions workflow runs tests and a debug build on pushes, pull requests, and manual runs. The APK is then available as the **musicplayer-debug-apk** workflow artifact.

For a local build on Linux, you need JDK 17, Gradle 8.11.1, Git, Make, and the Android SDK with platform 35, Build Tools 35.0.0, NDK 26.1.10909125, and CMake 3.22.1. First, download the specified Media3 and FFmpeg sources and build the ALAC decoder:

```shell
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/26.1.10909125"
bash scripts/prepare-ffmpeg.sh
gradle trackListTest assembleDebug
```

The debug APK is available at `app/build/outputs/apk/debug/app-debug.apk`. It is not signed for release.
With an Android device connected, `gradle :ffmpeg-decoder:connectedDebugAndroidTest` checks that the native library loads and supports ALAC.
`gradle :app:connectedDebugAndroidTest` checks the media library connection without first opening the app.

The decoder uses [Media3 1.5.1](https://github.com/androidx/media/tree/1.5.1) (Apache-2.0) and [FFmpeg 6.0.1](https://github.com/FFmpeg/FFmpeg/tree/n6.0.1) (LGPL-2.1-or-later). License texts are included in the APK; the full sources and build instructions are available through these links and `scripts/prepare-ffmpeg.sh`.
