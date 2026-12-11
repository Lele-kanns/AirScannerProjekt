package flightapi;

import java.util.List;

/**
 * Beispiele für das Paket {@code flightapi}, nur Konsole, keine Oberfläche.
 *
 * <p>Starten: in IntelliJ Rechtsklick auf diese Datei → Run 'Beispiel.main()', oder
 * <pre>
 *   mvn compile exec:java "-Dexec.mainClass=flightapi.Beispiel"
 * </pre>
 *
 * Die Daten kommen von den offenen Schnittstellen OpenSky (Positionen) und adsbdb (Typ, Route).
 */
public class Beispiel {

    public static void main(String[] args) {
        liveFlugzeuge();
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
}
