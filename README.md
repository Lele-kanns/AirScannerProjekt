# AirScanner

JavaFX-Anwendung (3D-Globus mit Ländern und Flugzeugen).

## Voraussetzungen

- JDK 25 oder neuer (das Projekt nutzt JavaFX 27, in IntelliJ ist `openjdk-27` eingestellt)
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
