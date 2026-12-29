# Musikplayer für Android

Ein einfacher Player für MP3-, M4A- und FLAC-Dateien ab Android 8.0.

## Bedienung

1. Über **Ordner auswählen** einen lokalen Musikordner freigeben. Die App merkt sich die Freigabe.
2. Einen Titel in der alphabetischen Liste antippen. Die Wiedergabe beginnt dort und läuft bis zum Ende der Liste weiter. Unterordner werden nicht durchsucht.
3. Mit den Symbolen **Vorheriger Titel**, **Wiedergabe/Stopp** und **Nächster Titel** die Wiedergabe steuern. Nach Stopp beginnt der aktuelle Titel beim erneuten Start von vorne. Nach dem Listenende startet **Wiedergabe** wieder beim ersten Titel.

Die Wiedergabe läuft auch im Hintergrund und lässt sich über die Android-Medienbenachrichtigung bedienen. Ab Android 13 kann dafür die Benachrichtigungsberechtigung erteilt werden. Ohne diese Berechtigung ist die Benachrichtigung möglicherweise nicht in der Benachrichtigungsleiste sichtbar.

Die Dateiauswahl verwendet Androids Systemdialog; eine allgemeine Speicherberechtigung ist nicht erforderlich. M4A-Dateien mit ALAC werden mit dem eingebundenen FFmpeg-Softwaredecoder wiedergegeben. Bei anderen Audio-Codecs hängt die Unterstützung vom Gerät ab.

## APK bauen

Der GitHub-Actions-Workflow **Android APK** führt bei Push, Pull Request und manuellem Start die Tests und einen Debug-Build aus. Die APK steht anschließend als Workflow-Artefakt **musicplayer-debug-apk** zur Verfügung.

Für den lokalen Build unter Linux werden JDK 17, Gradle 8.11.1, Git, Make und das Android SDK mit Plattform 35, Build Tools 35.0.0, NDK 26.1.10909125 und CMake 3.22.1 benötigt. Zuerst werden die festgelegten Media3- und FFmpeg-Quellen geladen und der ALAC-Decoder gebaut:

```shell
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/26.1.10909125"
bash scripts/prepare-ffmpeg.sh
gradle trackListTest assembleDebug
```

Die Debug-APK liegt danach unter `app/build/outputs/apk/debug/app-debug.apk`. Sie ist nicht für die Veröffentlichung signiert.
Mit einem angeschlossenen Android-Gerät prüft `gradle :ffmpeg-decoder:connectedDebugAndroidTest`, ob die native Bibliothek geladen wird und ALAC unterstützt.

Der Decoder verwendet [Media3 1.5.1](https://github.com/androidx/media/tree/1.5.1) (Apache-2.0) und [FFmpeg 6.0.1](https://github.com/FFmpeg/FFmpeg/tree/n6.0.1) (LGPL-2.1-or-later). Die Lizenztexte werden in die APK aufgenommen; die vollständigen Quellen und Build-Anweisungen sind über diese Links und `scripts/prepare-ffmpeg.sh` verfügbar.
