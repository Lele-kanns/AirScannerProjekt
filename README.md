# AirScanner

JavaFX-Anwendung (3D-Globus mit Ländern und Flugzeugen).

## Voraussetzungen

- JDK 21 oder neuer (das Projekt nutzt JavaFX 21)
- Maven muss **nicht** installiert sein: Der Maven Wrapper (`mvnw` / `mvnw.cmd`) lädt
  beim ersten Aufruf automatisch Maven 3.10.2 herunter.

## Starten

Windows:

```
mvnw.cmd javafx:run
```

macOS / Linux:

```
./mvnw javafx:run
```

Nur kompilieren: `mvnw.cmd compile` bzw. `./mvnw compile`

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
.\mvnw.cmd compile exec:java "-Dexec.mainClass=flightapi.Beispiel"
```

## Live-Flugzeuge auf dem Globus

`FlugzeugPunkte` zeigt alle Flugzeuge, die gerade in der Luft sind, als rote Punkte auf dem Globus.
Die Daten kommen von OpenSky und werden alle 60 Sekunden im Hintergrund neu geladen. Im Terminal
erscheint dann z. B. `[Flugdaten 12:00:00] 9876 Flugzeuge auf dem Globus`.
Intervall, Bereich (Welt oder Deutschland), Farbe und Punktgröße stehen als Konstanten oben in
`FlugzeugPunkte.java`. In `MyApplication.java` ist dafür nur eine Zeile dazugekommen
(`root.getChildren().add(new FlugzeugPunkte(earthRadius));`).
