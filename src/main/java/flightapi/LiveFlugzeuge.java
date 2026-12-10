package flightapi;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Flugzeuge, die gerade in der Luft sind, wie {@code live_flights/flights_now.py} aus dem
 * FlightAPI-Repository, nur in Java. Daten von der kostenlosen
 * <a href="https://opensky-network.org">OpenSky-Network</a>-API; Flugzeugtyp und Route von
 * <a href="https://www.adsbdb.com">adsbdb.com</a>. Kein Server nötig.
 *
 * <pre>
 * LiveFlugzeuge live = new LiveFlugzeuge();
 * for (LiveFlugzeug f : live.ueberDeutschland()) {
 *     System.out.println(f);
 * }
 * </pre>
 *
 * OpenSky erlaubt ohne Konto nur eine begrenzte Zahl Abfragen pro Tag und neue Daten etwa alle
 * 10 Sekunden; also nicht öfter abfragen. Fehler kommen als {@link FlightApiException}.
 */
public class LiveFlugzeuge {

    static {
        // Proxy-Einstellungen von Windows/macOS benutzen (wie der Browser). Ohne das geht Java
        // immer direkt ins Internet, und in Netzen mit Proxy (Schule, Firma) kommt keine
        // Verbindung zustande ("connect timed out"). Muss gesetzt sein, bevor Java zum ersten
        // Mal einen Proxy auswählt; wer es selbst per -Djava.net.useSystemProxies=... setzt, gewinnt.
        if (System.getProperty("java.net.useSystemProxies") == null) {
            System.setProperty("java.net.useSystemProxies", "true");
        }
    }

    /**
     * Proxy für alle Abfragen. Reihenfolge:
     * <ol>
     *   <li>Datei {@code proxy.txt} im Projektordner mit einer Zeile wie {@code proxy.schule.de:8080}</li>
     *   <li>Umgebungsvariable {@code AIRSCANNER_PROXY} im selben Format</li>
     *   <li>sonst die Proxy-Einstellungen des Systems (bzw. direkt, wenn keine gesetzt sind)</li>
     * </ol>
     */
    private static final ProxySelector PROXY = proxyAuswaehlen();

    private static final String OPENSKY_URL = "https://opensky-network.org/api/states/all";
    private static final String ADSBDB_URL = "https://api.adsbdb.com/v0";

    private final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(20))
            .proxy(PROXY)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    // ---- OpenSky: Positionen ---------------------------------------------------------------

    /** Alle Flugzeuge mit Position über Deutschland (in der Luft und am Boden), höchste zuerst. */
    public List<LiveFlugzeug> ueberDeutschland() {
        return imBereich(47.2, 5.8, 55.1, 15.1);
    }

    /** Alle Flugzeuge weltweit (viele Tausend; zählt bei OpenSky mehr als eine Abfrage). */
    public List<LiveFlugzeug> weltweit() {
        return abfragen(OPENSKY_URL + "?extended=1");
    }

    /**
     * Alle Flugzeuge in einem Rechteck aus Breiten- und Längengraden, höchste zuerst.
     *
     * @param breiteMin südliche Grenze, z. B. 47.2
     * @param laengeMin westliche Grenze, z. B. 5.8
     * @param breiteMax nördliche Grenze, z. B. 55.1
     * @param laengeMax östliche Grenze, z. B. 15.1
     */
    public List<LiveFlugzeug> imBereich(double breiteMin, double laengeMin, double breiteMax, double laengeMax) {
        return abfragen(OPENSKY_URL + "?extended=1&lamin=" + breiteMin + "&lomin=" + laengeMin
                + "&lamax=" + breiteMax + "&lomax=" + laengeMax);
    }

    /** Ein bestimmtes Flugzeug über seine ICAO-24-Adresse, leer wenn OpenSky es gerade nicht sieht. */
    public Optional<LiveFlugzeug> flugzeug(String icao24) {
        List<LiveFlugzeug> treffer = abfragen(OPENSKY_URL + "?extended=1&icao24=" + enc(icao24.toLowerCase()));
        return treffer.stream().findFirst();
    }

    /** Nur die Flugzeuge in der Luft aus einer Liste. */
    public static List<LiveFlugzeug> inDerLuft(List<LiveFlugzeug> flugzeuge) {
        return flugzeuge.stream().filter(f -> !f.aufBoden()).toList();
    }

    /** Nur Flugzeuge, deren Rufzeichen so beginnt, z. B. {@code "DLH"} für Lufthansa. */
    public static List<LiveFlugzeug> mitRufzeichen(List<LiveFlugzeug> flugzeuge, String anfang) {
        String gesucht = anfang.trim().toUpperCase();
        return flugzeuge.stream()
                .filter(f -> f.rufzeichen() != null && f.rufzeichen().toUpperCase().startsWith(gesucht))
                .toList();
    }

    private List<LiveFlugzeug> abfragen(String url) {
        HttpResponse<String> antwort = senden(url);
        if (antwort.statusCode() == 429) {
            throw new FlightApiException(
                    "OpenSky: zu viele Abfragen (Tageslimit erreicht oder zu schnell hintereinander)",
                    429, "rate_limited", true);
        }
        if (antwort.statusCode() >= 400) {
            throw new FlightApiException("OpenSky: HTTP " + antwort.statusCode(),
                    antwort.statusCode(), null, antwort.statusCode() >= 500);
        }
        List<LiveFlugzeug> liste = new ArrayList<>();
        Json.parse(antwort.body()).path("states").forEach(s -> {
            LiveFlugzeug f = LiveFlugzeug.aus(s);
            if (f.hatPosition()) {
                liste.add(f);
            }
        });
        liste.sort(Comparator.comparing((LiveFlugzeug f) -> f.hoeheMeter() == null ? 0 : f.hoeheMeter()).reversed());
        return liste;
    }

    // ---- adsbdb: Flugzeugtyp und Route -----------------------------------------------------

    /** Typ, Kennzeichen und Halter zu einer ICAO-24-Adresse; leer, wenn adsbdb das Flugzeug nicht kennt. */
    public Optional<FlugzeugInfo> flugzeugInfo(String icao24) {
        return adsbdb("aircraft/" + enc(icao24), "aircraft").map(FlugzeugInfo::aus);
    }

    /** Typ, Kennzeichen und Halter eines Live-Flugzeugs. */
    public Optional<FlugzeugInfo> flugzeugInfo(LiveFlugzeug flugzeug) {
        return flugzeugInfo(flugzeug.icao24());
    }

    /** Start- und Zielflughafen zu einem Rufzeichen wie {@code DLH400}; leer, wenn unbekannt. */
    public Optional<FlugRoute> route(String rufzeichen) {
        if (rufzeichen == null || rufzeichen.isBlank()) {
            return Optional.empty();
        }
        return adsbdb("callsign/" + enc(rufzeichen.trim()), "flightroute").map(FlugRoute::aus);
    }

    /** Start- und Zielflughafen eines Live-Flugzeugs; leer ohne Rufzeichen oder wenn unbekannt. */
    public Optional<FlugRoute> route(LiveFlugzeug flugzeug) {
        return route(flugzeug.rufzeichen());
    }

    private Optional<JsonNode> adsbdb(String pfad, String feld) {
        HttpResponse<String> antwort = senden(ADSBDB_URL + "/" + pfad);
        if (antwort.statusCode() == 404) {
            return Optional.empty();
        }
        if (antwort.statusCode() >= 400) {
            throw new FlightApiException("adsbdb: HTTP " + antwort.statusCode(),
                    antwort.statusCode(), null, antwort.statusCode() == 429 || antwort.statusCode() >= 500);
        }
        JsonNode inhalt = Json.parse(antwort.body()).path("response").path(feld);
        return inhalt.isObject() ? Optional.of(inhalt) : Optional.empty();
    }

    // ---- HTTP ------------------------------------------------------------------------------

    private HttpResponse<String> senden(String url) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(90)) // weltweit sind es mehrere MB
                .header("Accept", "application/json")
                .GET()
                .build();
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new FlightApiException("Keine Verbindung zu " + request.uri().getHost() + ": " + e
                    + " (Proxy: " + proxyFuer(request.uri()) + ")", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new FlightApiException("Abgebrochen", e);
        }
    }

    /** Welchen Proxy Java für diese Adresse nimmt, für Fehlermeldungen ("DIRECT" = keiner). */
    private static String proxyFuer(URI uri) {
        try {
            return PROXY == null ? "DIRECT" : PROXY.select(uri).toString();
        } catch (RuntimeException e) {
            return "unbekannt";
        }
    }

    private static ProxySelector proxyAuswaehlen() {
        String quelle = null;
        String eintrag = null;
        Path datei = Path.of("proxy.txt");
        if (Files.isRegularFile(datei)) {
            try {
                for (String zeile : Files.readAllLines(datei, StandardCharsets.UTF_8)) {
                    zeile = zeile.strip();
                    if (!zeile.isEmpty() && !zeile.startsWith("#")) {
                        eintrag = zeile;
                        quelle = datei.toAbsolutePath().toString();
                        break;
                    }
                }
            } catch (IOException e) {
                System.out.println("[Proxy] " + datei.toAbsolutePath() + " nicht lesbar: " + e.getMessage());
            }
        }
        if (eintrag == null && System.getenv("AIRSCANNER_PROXY") != null && !System.getenv("AIRSCANNER_PROXY").isBlank()) {
            eintrag = System.getenv("AIRSCANNER_PROXY").strip();
            quelle = "Umgebungsvariable AIRSCANNER_PROXY";
        }
        if (eintrag != null) {
            // erlaubt auch "http://proxy.schule.de:8080/"
            String ohne = eintrag.replaceFirst("^[a-zA-Z]+://", "").replaceFirst("/.*$", "");
            int doppelpunkt = ohne.lastIndexOf(':');
            try {
                String host = ohne.substring(0, doppelpunkt);
                int port = Integer.parseInt(ohne.substring(doppelpunkt + 1));
                System.out.println("[Proxy] benutze " + host + ":" + port + " (aus " + quelle + ")");
                return ProxySelector.of(InetSocketAddress.createUnresolved(host, port));
            } catch (RuntimeException e) {
                System.out.println("[Proxy] Eintrag \"" + eintrag + "\" aus " + quelle
                        + " ist ungültig, erwartet z. B. proxy.schule.de:8080. Benutze Systemeinstellungen.");
            }
        }
        return ProxySelector.getDefault();
    }

    private static String enc(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }
}
