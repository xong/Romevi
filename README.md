# Romevi

Android-App, mit der kleine Kinder Fotos und Videos auf dem Handy ansehen können, ohne etwas zu löschen, zu ändern oder umzustellen.

## Was die App macht

- **Wischen und tippen:** Vor- und zurückwischen durch Fotos und Videos. Ein Tipp startet oder pausiert ein Video. Zwei Finger vergrößern ein Foto, beim Loslassen springt es zurück. Mehr Bedienelemente gibt es nicht.
- **Nur ausgewählte Alben:** Eltern legen fest, welche Alben zu sehen sind. Neue Alben erscheinen nicht von selbst.
- **Nur lesen:** Die App hat weder Schreibrechte noch Internetzugang. Sie kann fremde Medien technisch nicht löschen, ändern oder verschicken.
- **Kindersperre:** Die App wird über Androids App-Anpinnen gesperrt. Home, App-Wechsel, Zurück und Benachrichtigungsleiste sind blockiert, auf Wunsch auch die Lautstärketasten. Ohne aktive Sperre zeigt die Kinderansicht keine Bilder.
- **Ruhe:** Auf Wunsch schaltet die App für die Dauer der Kinderansicht „Nicht stören“ ein und danach wieder aus. Nur der Wecker kommt durch. Dafür braucht sie einmalig Androids Erlaubnis.
- **Lautstärke-Obergrenze:** Voreingestellt sind 60 %. Danach gilt wieder die vorherige Lautstärke.
- **Zeitlimit:** Nach 10 bis 60 Minuten erscheint ein Schlussbild. Die App bleibt dabei gesperrt.

- **Profile:** Jedes Kind hat eigene Alben und Einstellungen.
- **Einzelne Bilder:** Eltern können Medien ausblenden oder nur Favoriten zeigen. Das gilt für alle Profile.
- **Diashow:** Auf Wunsch blättert die App von selbst weiter.
- **Ersteinrichtung:** Beim ersten Start übt man das Beenden und richtet die Schutzfunktionen ein.
- **Sprachen:** Deutsch und Englisch.
- **Kostenlos:** Alle Funktionen sind frei. Es gibt keine Werbung, keine Käufe und keine Datenerhebung.

## Kinderansicht beenden

1. Zwei Finger in zwei diagonal gegenüberliegende Ecken legen und 2 Sekunden halten, bis das Handy vibriert.
2. Innerhalb von 5 Sekunden zwei Finger in die beiden anderen Ecken legen und 2 Sekunden halten.

## Einmalig einrichten

In den Android-Sicherheitseinstellungen unter „App-Anpinnen“ (Samsung: „Fenster anheften“) die Option **„Vor dem Lösen nach PIN fragen“** einschalten. Grund: Android hat zusätzlich eine eigene Geste zum Lösen (je nach Handy von unten hochwischen und halten oder Zurück und Übersicht gedrückt halten), die eine normale App nicht abschalten kann. Mit dieser Option landet man danach auf dem Sperrbildschirm.

Beim allerersten Start der Kinderansicht zeigt Android zwei eigene Hinweise: die Abfrage zum Anpinnen und eine Erklärung zum Vollbild. Beide bestätigen, bevor das Kind das Handy bekommt. Der Vollbild-Hinweis verdeckt sonst die oberen Ecken.

## Grenzen

- Die Ein-/Aus-Taste kann keine normale App sperren.
- Mit „Nicht stören“ sind Anrufe stumm und werden nicht eingeblendet. Ganz sicher ist nur der Flugmodus.
- Die App läuft ab Android 7. Auf iPhone und iPad gibt es sie nicht; dort bietet Apple den „Geführten Zugriff“, der die Fotos-App ähnlich sperrt.

## Entwicklung

Kotlin, Jetpack Compose, Media3 und Coil. Benötigt JDK 17 oder neuer und das Android-SDK.

```sh
./gradlew assembleRelease            # APK: app/build/outputs/apk/release/
./gradlew testDebugUnitTest          # Test der Ecken-Geste
./gradlew connectedDebugAndroidTest  # Kompletter Ablauf auf Gerät oder Emulator (ab Android 10)
```

Ohne weitere Angaben ist die APK mit dem öffentlichen Schlüssel `app/debug.keystore` signiert. Das reicht zum privaten Installieren.

### Version für Google Play

Google Play verlangt ein App Bundle (AAB), signiert mit dem geheimen Upload-Schlüssel. Ort und Passwort stehen in `~/.gradle/gradle.properties`, nie im Repository:

```properties
romevi.keystore=/pfad/zu/romevi-upload.jks
romevi.password=…
```

```sh
./gradlew bundleRelease              # AAB: app/build/outputs/bundle/release/
```

Vor jedem Hochladen `versionCode` in `app/build.gradle.kts` erhöhen.

Die Datenschutzerklärung steht in [docs/datenschutz.md](docs/datenschutz.md) und [docs/privacy.md](docs/privacy.md). Ändert sich, was die App liest oder speichert, müssen auch diese Texte, `privacy_text` in der App und die Angaben in der Play Console angepasst werden.
