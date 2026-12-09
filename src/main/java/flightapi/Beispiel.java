package flightapi;

import java.time.LocalDate;
import java.util.List;

/**
 * Beispiele für das Paket {@code flightapi}, nur Konsole, keine Oberfläche.
 *
 * <p>Starten: in IntelliJ Rechtsklick auf diese Datei → Run 'Beispiel.main()', oder
 * <pre>
 *   .\mvnw.cmd compile exec:java "-Dexec.mainClass=flightapi.Beispiel"
 * </pre>
 *
 * Für die Flugsuche muss der gflights-Server laufen (im FlightAPI-Ordner: {@code uv run gflights serve}).
 * Die Live-Flugzeuge brauchen keinen Server.
 */
public class Beispiel {

    public static void main(String[] args) {
        liveFlugzeuge();
        flugsuche();
    }

    /** Flugzeuge, die gerade über Deutschland fliegen (OpenSky, kein Server nötig). */
    static void liveFlugzeuge() {
        System.out.println("=== Live-Flugzeuge über Deutschland ===");
        LiveFlugzeuge live = new LiveFlugzeuge();
        try {
            List<LiveFlugzeug> flugzeuge = LiveFlugzeuge.inDerLuft(live.ueberDeutschland());
            System.out.println(flugzeuge.size() + " Flugzeuge in der Luft");
            flugzeuge.stream().limit(10).forEach(System.out::println);

            // Lufthansa-Flüge herausfiltern und zum ersten Typ und Route nachschlagen
            List<LiveFlugzeug> lufthansa = LiveFlugzeuge.mitRufzeichen(flugzeuge, "DLH");
            System.out.println(lufthansa.size() + " davon Lufthansa");
            if (!lufthansa.isEmpty()) {
                LiveFlugzeug f = lufthansa.get(0);
                System.out.println(f.rufzeichen() + ": " + live.flugzeugInfo(f).map(Object::toString).orElse("Typ unbekannt"));
                System.out.println(f.rufzeichen() + ": " + live.route(f).map(Object::toString).orElse("Route unbekannt"));
            }
        } catch (FlightApiException e) {
            System.out.println("Fehler: " + e.getMessage());
        }
    }

    /** Flugsuche über den gflights-Server (Google Flights). */
    static void flugsuche() {
        System.out.println();
        System.out.println("=== Flugsuche (gflights-Server) ===");
        FlightApi api = new FlightApi(); // http://localhost:8000
        if (!api.serverLaeuft()) {
            System.out.println("gflights-Server läuft nicht. Im FlightAPI-Ordner starten: uv run gflights serve");
            return;
        }
        try {
            // Flughäfen und Airlines (fragt Google nicht)
            System.out.println("Suche 'München': " + api.flughaefenSuchen("München", 3));
            System.out.println("Code FRA: " + api.flughafen("FRA"));
            System.out.println("Airlines 'luft': " + api.airlinesSuchen("luft"));

            // einfache Suche
            LocalDate datum = LocalDate.now().plusDays(30);
            SuchErgebnis ergebnis = api.suche("FRA", "JFK", datum);
            System.out.println(ergebnis.gesamt() + " Verbindungen FRA → JFK am " + datum);
            ergebnis.verbindungen().stream().limit(5).forEach(System.out::println);
            System.out.println("Günstigste: " + ergebnis.guenstigste());

            // Suche mit Filtern
            Suchanfrage anfrage = new Suchanfrage("MUC", "LIS", datum)
                    .nurDirektfluege()
                    .abflugZwischen(6, 14)
                    .sortierung(Suchanfrage.Sortierung.GUENSTIGSTE)
                    .waehrung("EUR")
                    .limit(5);
            for (Verbindung v : api.suche(anfrage).verbindungen()) {
                System.out.println(v);
                for (Teilstrecke t : v.teilstrecken()) {
                    System.out.println("    " + t);
                }
            }
        } catch (FlightApiException e) {
            System.out.println("Fehler: " + e.getMessage());
        }
    }
}
