# AirScanner

JavaFX-Anwendung: 3D-Globus mit Ländern und allen Flugzeugen, die gerade in der Luft sind (live von OpenSky).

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

## Was das Programm kann

Nach dem Klick auf *Start* zeigt AirScanner einen 3D-Globus mit allen Flugzeugen, die gerade in
der Luft sind. Die Daten kommen live vom [OpenSky Network](https://opensky-network.org), Typ und
Route von [adsbdb.com](https://www.adsbdb.com). Das ist dieselbe Quelle wie im FlightAPI-Repo
(`live_flights/flights_now.py`).

| Bereich | Was er macht |
|---|---|
| Globus | 3D-Flugzeuge in Flugrichtung, je höher sie fliegen, desto weiter über der Erde. Zwischen zwei Abfragen fliegen sie mit ihrem Tempo und Kurs flüssig weiter. |
| Suchleiste | Rufzeichen (z. B. `DLH400`), Anfang davon (`DLH`) oder ICAO-24-Adresse. Der Globus dreht sich zum Flugzeug. |
| Gebiet | Welt, Europa, Deutschland, Nordamerika, Südamerika, Afrika, Asien, Ozeanien. Kleinere Gebiete kosten weniger OpenSky-Guthaben. |
| Filter | Rufzeichen, Herkunftsland, Höhe von/bis, Mindesttempo, in der Luft/am Boden/alle, nur Notfälle. Gleiche Möglichkeiten wie die Optionen von `flights_now.py`. |
| Flugliste | Gefilterte Flüge, sortiert nach Höhe, Tempo oder Rufzeichen. Ein Klick fliegt hin. |
| Statistik | Anzahl gesamt/in der Luft/am Boden, höchster und schnellster Flug, Höhenverteilung, häufigste Herkunftsländer. |
| Info-Bereich | Nach Klick auf ein Flugzeug: Airline, Route mit Fortschrittsbalken und geschätzter Ankunft, Foto, Typ, Kennzeichen, Halter, Höhe in m und ft, Tempo in km/h und kn, Kurs, Steigrate, Squawk, Kategorie, Positionsquelle, letzte Meldung. *Folgen* hält das Flugzeug in der Bildmitte. |
| Route und Spur | Für das gewählte Flugzeug: Startflughafen (grün), geflogener Weg (türkis), Rest bis zum Ziel (weiß gestrichelt, Ziel rot), echte Flugspur aus den letzten Abfragen (orange). |
| Notfälle | Flugzeuge mit Squawk 7500, 7600 oder 7700 sind rot. Oben erscheint ein Hinweis, ein Klick darauf fliegt hin. |
| Einstellungen | Ladeintervall, Farbe nach Höhe, Tempo oder Steigrate, Modell-Detailstufe, Flugzeuggröße, Höhenüberzeichnung, Bewegung, Spur, Route, Demo-Verkehr. |
| Demo-Verkehr | Ausgedachter Verkehr zwischen 44 echten Flughäfen, ganz ohne Internet. Zum Vorführen, wenn OpenSky nicht erreichbar ist. |
| Zwischenspeicher | Die letzte OpenSky-Antwort wird in `flugdaten-cache.json` gespeichert und beim nächsten Start sofort gezeigt. |

**Bedienung:**
- Linke Maustaste ziehen dreht den Globus, rechte Maustaste kippt ihn, das Mausrad zoomt.
- Ein Klick wählt ein Flugzeug, Fahren mit der Maus zeigt ein Kurzinfo.
- Tasten: Esc wählt ab, F folgt dem Flugzeug, H blendet die Seitenleiste aus, F5 lädt neu, Strg+F springt in die Suche.

Direkt mit Demo-Verkehr starten (ohne Internet), in PowerShell:

```powershell
$env:AIRSCANNER_DEMO = "1"; mvn javafx:run
```

Oder im Programm unter *Einstellungen → Demo-Verkehr* bzw. mit dem Knopf „Demo-Verkehr zeigen“,
der erscheint, wenn keine Verbindung zu OpenSky klappt. Zurück zu echten Daten: das Häkchen wieder
entfernen (bzw. `$env:AIRSCANNER_DEMO = $null`).

### OpenSky-Konto (mehr Abfragen)

Ohne Konto erlaubt OpenSky **400 Abfrage-Guthaben pro Tag**. Eine weltweite Abfrage kostet 4, das
reicht bei einer Abfrage pro Minute also für gut anderthalb Stunden. Danach meldet das Programm
„Tageslimit erreicht“ und versucht es automatisch wieder, sobald OpenSky es erlaubt. Das restliche
Guthaben steht oben rechts.

Mit einem kostenlosen Konto gibt es **4000 pro Tag**:

1. Auf [opensky-network.org](https://opensky-network.org) registrieren und anmelden.
2. *Account* → *API Client* anlegen und `credentials.json` herunterladen.
3. Die Datei als **`opensky.json`** in den Projektordner legen (neben `pom.xml`).

Beim Start erscheint dann `[OpenSky] Konto aus …\opensky.json`. Die Datei ist persönlich und steht
in `.gitignore`. Alternativ gehen die Umgebungsvariablen `OPENSKY_CLIENT_ID` und `OPENSKY_CLIENT_SECRET`.

## Flugdaten im Code abfragen (Paket `flightapi`)

Das Paket `src/main/java/flightapi` bringt die Funktionen aus
[Lele-kanns/FlightAPI](https://github.com/Lele-kanns/FlightAPI) ins Projekt, ohne Oberfläche. Wie
dort gibt es nur noch die Live-Flüge (OpenSky und adsbdb). Die Google-Flights-Suche (gflights) ist
entfernt.

| Klasse | Wofür |
|---|---|
| `LiveFlugzeuge` | Flugzeuge abfragen (`weltweit()`, `ueberDeutschland()`, `imGebiet(...)`, `imBereich(...)`, `flugzeug(icao24)`), Typ (`flugzeugInfo`) und Route (`route`). Proxy aus `proxy.txt`, Konto aus `opensky.json`. |
| `LiveFlugzeug` | Ein Flugzeug mit allen Feldern, die OpenSky liefert |
| `FlugFilter` | Filtern und Sortieren wie die Optionen von `flights_now.py` |
| `Gebiet` | Vordefinierte Gebiete und was eine Abfrage kostet |
| `FlugzeugInfo`, `FlugRoute`, `Flughafen` | Typ, Kennzeichen, Halter, Foto bzw. Start und Ziel (adsbdb) |
| `Geo` | Entfernung, Kurs und Großkreis zwischen zwei Orten |
| `DemoVerkehr` | Ausgedachter Verkehr ohne Internet |
| `Konsole` | Konsolenprogramm mit denselben Optionen wie `flights_now.py` |

```java
import flightapi.*;

LiveFlugzeuge live = new LiveFlugzeuge();
List<LiveFlugzeug> lufthansaHoch = new FlugFilter()
        .rufzeichen("DLH").minHoehe(10000.0)
        .anwenden(live.ueberDeutschland());
for (LiveFlugzeug f : lufthansaHoch) {
    System.out.println(f.rufzeichen() + " " + f.flughoehe() + " m, Kurs " + f.kursGrad());
}
live.route("DLH400").ifPresent(System.out::println);           // FRA → JFK
live.flugzeugInfo("3c6444").ifPresent(System.out::println);    // Typ, Kennzeichen, Halter
```

Fehler (keine Verbindung, Tageslimit …) kommen als `FlightApiException` mit verständlicher Meldung.

### Konsolenprogramm

Dieselben Optionen wie `python flights_now.py` (`--world`, `--box`, `--limit`, `--watch`,
`--details`, `--enrich`, `--json`, `--callsign`, `--country`, `--min-alt`, `--max-alt`,
`--min-speed`, `--sort`, `--ground`, `--all`), dazu `--demo`:

```
mvn compile exec:java "-Dexec.mainClass=flightapi.Konsole" "-Dexec.args=--callsign DLH --details"
mvn compile exec:java "-Dexec.mainClass=flightapi.Konsole" "-Dexec.args=--world --min-alt 12000 --enrich --limit 5"
```

## Tests

```
mvn test
```

21 Tests prüfen das Lesen der OpenSky-Daten, die Filter, die Geo-Rechnung, den Demo-Verkehr, die
Konsolenoptionen, das Hindrehen des Globus und dass die Flugzeug-Dreiecke nach außen zeigen.
`src/test/java/Bildschirmfoto.java` startet die Oberfläche, klickt sich durch und speichert
Bildschirmfotos nach `target/fotos`.

### Flugzeugmodell

Benutzt wird `src/main/resources/flugzeug.obj`: der Passagierjet „jet airplane“ von
[OpenGameArt](https://opengameart.org/content/jet-airplane) (Lizenz CC0), aus
`passengerjet_gear_up.blend` mit Blender optimiert: Triebwerks-Innenleben entfernt, doppelte Punkte
zusammengeführt, alle Flächen nach außen gedreht und symmetrisch auf **200 Dreiecke** vereinfacht
(Original: 2264). Beim Start steht im Terminal `[Flugzeugmodell] flugzeug.obj geladen: 200 Dreiecke`.

- Ruckelt es bei vielen Flugzeugen: *Einstellungen → Modell* auf „Einfach“ (`flugzeug_einfach.obj`,
  120 Dreiecke) oder „Sehr einfach“ (eingebaut, 26 Dreiecke) stellen, oder oben ein kleineres
  Gebiet wählen. Unten rechts stehen Bilder pro Sekunde und Anzahl Dreiecke.
- Fehlt `flugzeug.obj`, wird das eingebaute, sehr einfache Flugzeug (26 Dreiecke) benutzt.
- Ein anderes Modell: als OBJ unter demselben Namen speichern. Es wird für jedes Flugzeug kopiert,
  oft 10.000-mal, sollte also wenige Dreiecke haben (am besten unter 300). Zeigt es in die falsche
  Richtung oder liegt auf der Seite, `OBJ_VORNE` (wohin die Nase zeigt, z. B. `"+Z"`, `"-Z"`,
  `"+X"`) und `OBJ_OBEN` (meist `"+Y"`) in `FlugzeugEbene.java` anpassen.
- Gelesen werden nur die Form (`v`- und `f`-Zeilen), keine Texturen. Die Farbe kommt von Höhe, Tempo oder Steigrate.
- Ob die Dreiecke eines Modells richtig herum liegen, prüft `FlugzeugEbene` selbst und dreht sie bei
  Bedarf um. Sonst sähe man nur die unbeleuchteten Rückseiten und die Flugzeuge wären schwarz.
  Zusätzlich leuchten die Flugzeuge leicht selbst (`EIGENLEUCHTEN`), damit sie auch auf der
  Schattenseite farbig bleiben.
