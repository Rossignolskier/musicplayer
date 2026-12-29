# Musikplayer für Android

Ein einfacher Player für MP3-, M4A- und FLAC-Dateien ab Android 8.0.

## Bedienung

1. Über **Ordner auswählen** einen lokalen Musikordner freigeben. Die App merkt sich die Freigabe.
2. Einen Titel in der alphabetischen Liste antippen. Die Wiedergabe beginnt dort und läuft bis zum Ende der Liste weiter. Unterordner werden nicht durchsucht.
3. Mit **Pause** und **Stopp** die Wiedergabe anhalten. Nach Stopp beginnt der aktuelle Titel beim erneuten Start von vorne. Nach dem Listenende startet **Wiedergabe** wieder beim ersten Titel.

Die Wiedergabe läuft auch im Hintergrund und lässt sich über die Android-Medienbenachrichtigung bedienen. Ab Android 13 kann dafür die Benachrichtigungsberechtigung erteilt werden. Ohne diese Berechtigung ist die Benachrichtigung möglicherweise nicht in der Benachrichtigungsleiste sichtbar.

Die Dateiauswahl verwendet Androids Systemdialog; eine allgemeine Speicherberechtigung ist nicht erforderlich. Ob eine bestimmte Datei abgespielt werden kann, hängt auch von ihrem Audioformat und dem Gerät ab.

## APK bauen

Der GitHub-Actions-Workflow **Android APK** führt bei Push, Pull Request und manuellem Start die Tests und einen Debug-Build aus. Die APK steht anschließend als Workflow-Artefakt **musicplayer-debug-apk** zur Verfügung.

Lokal werden JDK 17, Gradle 8.11.1 und das Android SDK mit Plattform 35 und Build Tools 35.0.0 benötigt:

```shell
gradle trackListTest assembleDebug
```

Die Debug-APK liegt danach unter `app/build/outputs/apk/debug/app-debug.apk`. Sie ist nicht für die Veröffentlichung signiert.
