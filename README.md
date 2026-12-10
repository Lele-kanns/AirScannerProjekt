# AirScanner

JavaFX-Anwendung (3D-Globus mit Ländern und Flugzeugen).

## Voraussetzungen

- **JDK 21 oder neuer** (das Projekt nutzt JavaFX 21), z. B. Temurin von https://adoptium.net
- **Maven** (getestet mit 3.10.2), selbst installiert, siehe unten. Das Repo enthält keinen Maven
  Wrapper, Maven wird also nicht automatisch heruntergeladen.

### Maven unter Windows installieren

1. `apache-maven-3.10.2-bin.zip` von https://maven.apache.org/download.cgi herunterladen und
   entpacken, z. B. nach `C:\Program Files\Maven\apache-maven-3.10.2`.
2. Windows-Suche → „Umgebungsvariablen bearbeiten“ → bei *Path* den Ordner
   `C:\Program Files\Maven\apache-maven-3.10.2\bin` hinzufügen.
3. `JAVA_HOME` muss auf das JDK zeigen (der Java-Ordner ohne `\bin`).
4. Neues PowerShell-Fenster öffnen und prüfen: `mvn -v`

In IntelliJ geht es auch ohne eigene Installation: IntelliJ bringt Maven mit (Maven-Tab rechts).

## Starten

Im Projektordner:

```
mvn javafx:run
```

Nur kompilieren: `mvn compile`

### Netz mit Proxy (Schule, Firma)

Kommen keine Flugzeuge und im Terminal steht `connect timed out`, braucht das Netz meist einen
Proxy. Dann im Projektordner eine Datei **`proxy.txt`** anlegen, mit Adresse und Port des Proxys
in einer Zeile, z. B.:

```
proxy.schule.de:8080
```

Adresse und Port stehen unter *Windows-Einstellungen → Netzwerk und Internet → Proxy*, sonst
bei der IT erfragen. Beim Start erscheint dann `[Proxy] benutze proxy.schule.de:8080`.
Die Datei ist persönlich und wird nicht ins Repo hochgeladen (steht in `.gitignore`).

## Flugdaten im Code abfragen (Paket `flightapi`)

Das Paket `src/main/java/flightapi` bringt die Funktionen aus
[Lele-kanns/FlightAPI](https://github.com/Lele-kanns/FlightAPI) ins Projekt, ohne Oberfläche.
Du rufst sie einfach aus deinem eigenen Code auf. Am bestehenden Code ist nichts geändert.

| Klasse | Wofür | Braucht |
|---|---|---|
| `LiveFlugzeuge` | Flugzeuge, die gerade fliegen (Position, Höhe, Tempo, Kurs), dazu Flugzeugtyp und Route | Internet (OpenSky, adsbdb) |
| `FlightApi` | Flugsuche bei Google Flights (Preise, Zeiten, Umstiege), günstigste Tage, Flughäfen, Airlines | laufenden gflights-Server |
| `Suchanfrage` | Filter für die Flugsuche | – |
| `Beispiel` | Beispielprogramm für die Konsole | – |

### Live-Flugzeuge (ohne Server)

```java
import flightapi.*;

LiveFlugzeuge live = new LiveFlugzeuge();
List<LiveFlugzeug> flugzeuge = live.ueberDeutschland();       // oder imBereich(...), weltweit()
for (LiveFlugzeug f : LiveFlugzeuge.inDerLuft(flugzeuge)) {
    System.out.println(f.rufzeichen() + " " + f.breitengrad() + ", " + f.laengengrad()
            + " " + f.hoeheMeter() + " m, Kurs " + f.kursGrad());
}
live.route("DLH400").ifPresent(System.out::println);           // FRA → JFK
live.flugzeugInfo("3c6444").ifPresent(System.out::println);    // Typ, Kennzeichen, Halter
```

OpenSky erlaubt ohne Konto nur eine begrenzte Zahl Abfragen pro Tag. Neue Daten gibt es etwa alle 10 Sekunden.

### Flugsuche (mit gflights-Server)

Zuerst den Server starten, im Ordner des FlightAPI-Repos: `uv run gflights serve`.

```java
FlightApi api = new FlightApi();                               // http://localhost:8000

SuchErgebnis ergebnis = api.suche("FRA", "JFK", LocalDate.of(2027, 3, 10));
for (Verbindung v : ergebnis.verbindungen()) {
    System.out.println(v.preis() + " " + v.waehrung() + ", " + v.dauerText() + ", " + v.umstiege() + " Umstiege");
}

Suchanfrage anfrage = new Suchanfrage("MUC", "LIS", LocalDate.of(2027, 3, 10))
        .rueckflug(LocalDate.of(2027, 3, 17))
        .nurDirektfluege()
        .sortierung(Suchanfrage.Sortierung.GUENSTIGSTE)
        .waehrung("EUR");
SuchErgebnis hinfluege = api.suche(anfrage);
SuchErgebnis rueckfluege = api.rueckfluege(anfrage, hinfluege.verbindungen().get(0));

api.guenstigsteTage(anfrage, LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 31));
api.flughaefenSuchen("München");                               // fragt Google nicht
api.airlinesSuchen("luft");
```

Fehler (Server läuft nicht, Datum in der Vergangenheit, Google blockt …) kommen als
`FlightApiException` mit verständlicher Meldung. Jedes Ergebnis hat zusätzlich ein Feld `roh`
mit dem vollständigen JSON, falls du weitere Werte brauchst.

### Beispiel starten

In IntelliJ: Rechtsklick auf `flightapi/Beispiel.java` → *Run*. Oder in PowerShell:

```
mvn compile exec:java "-Dexec.mainClass=flightapi.Beispiel"
```

## Live-Flugzeuge auf dem Globus

`FlugzeugEbene` zeigt alle Flugzeuge, die gerade in der Luft sind, als kleine 3D-Flugzeuge auf dem
Globus: an ihrer Position, in Flugrichtung gedreht und umso höher über der Erde, je höher sie
fliegen. Die Farbe zeigt die Höhe ebenfalls: grün tief, gelb mittel, rot auf Reiseflughöhe.
Die Daten kommen von OpenSky und werden alle 60 Sekunden im Hintergrund neu geladen. Im Terminal
erscheint dann z. B. `[Flugdaten 12:00:00] 9876 Flugzeuge auf dem Globus`.

Alle Einstellungen (Intervall, Welt oder Deutschland, Modellgröße, Höhe pro Kilometer, Farben)
stehen als Konstanten oben in `FlugzeugEbene.java`. In `MyApplication.java` ist dafür nur eine
Zeile dazugekommen (`root.getChildren().add(new FlugzeugEbene(earthRadius));`).

### Flugzeugmodell

Benutzt wird `src/main/resources/flugzeug.obj`: der Passagierjet „jet airplane“ von
[OpenGameArt](https://opengameart.org/content/jet-airplane) (Lizenz CC0), aus
`passengerjet_gear_up.blend` mit Blender optimiert: Triebwerks-Innenleben entfernt, doppelte Punkte
zusammengeführt, alle Flächen nach außen gedreht und symmetrisch auf **200 Dreiecke** vereinfacht
(Original: 2264). Beim Start steht im Terminal `[Flugzeugmodell] flugzeug.obj geladen: 200 Dreiecke`.

- Ruckelt es bei vielen Flugzeugen, `flugzeug_einfach.obj` (120 Dreiecke) in `flugzeug.obj`
  umbenennen. Oder in `FlugzeugEbene.java` `WELTWEIT = false` setzen (nur Deutschland).
- Fehlt `flugzeug.obj`, wird ein eingebautes, sehr einfaches Flugzeug (26 Dreiecke) benutzt.
- Ein anderes Modell: als OBJ unter demselben Namen speichern. Es wird für jedes Flugzeug kopiert,
  oft 10.000-mal, sollte also wenige Dreiecke haben (am besten unter 300). Zeigt es in die falsche
  Richtung oder liegt auf der Seite, `OBJ_VORNE` (wohin die Nase zeigt, z. B. `"+Z"`, `"-Z"`,
  `"+X"`) und `OBJ_OBEN` (meist `"+Y"`) in `FlugzeugEbene.java` anpassen.
- Gelesen werden nur die Form (`v`- und `f`-Zeilen), keine Texturen. Die Farbe kommt von der Höhe.
- Ob die Dreiecke eines Modells richtig herum liegen, prüft `FlugzeugEbene` selbst und dreht sie bei
  Bedarf um. Sonst sähe man nur die unbeleuchteten Rückseiten und die Flugzeuge wären schwarz.
  Zusätzlich leuchten die Flugzeuge leicht selbst (`EIGENLEUCHTEN`), damit sie auch auf der
  Schattenseite farbig bleiben.
