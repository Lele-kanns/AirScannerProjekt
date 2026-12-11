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
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.ConcurrentHashMap;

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
 * OpenSky erlaubt ohne Konto 400 Abfrage-Guthaben pro Tag (siehe {@link Gebiet#kosten()}), mit
 * Konto 4000 (siehe {@link OpenSkyZugang}). Neue Daten gibt es etwa alle 10 Sekunden; also nicht
 * öfter abfragen. Fehler kommen als {@link FlightApiException}.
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

    private final Optional<OpenSkyZugang> zugang = OpenSkyZugang.laden();
    private final Map<String, Optional<FlugzeugInfo>> infoCache = new ConcurrentHashMap<>();
    private final Map<String, Optional<FlugRoute>> routenCache = new ConcurrentHashMap<>();
    private volatile Integer restGuthaben;
    private volatile Path cacheDatei;

    // ---- OpenSky: Positionen ---------------------------------------------------------------

    /** Alle Flugzeuge mit Position über Deutschland (in der Luft und am Boden), höchste zuerst. */
    public List<LiveFlugzeug> ueberDeutschland() {
        return imGebiet(Gebiet.DEUTSCHLAND);
    }

    /** Alle Flugzeuge weltweit (viele Tausend; kostet bei OpenSky 4 Abfrage-Guthaben). */
    public List<LiveFlugzeug> weltweit() {
        return imGebiet(Gebiet.WELT);
    }

    /** Alle Flugzeuge in einem vordefinierten Gebiet, höchste zuerst. */
    public List<LiveFlugzeug> imGebiet(Gebiet gebiet) {
        if (gebiet == Gebiet.WELT) {
            return abfragen(OPENSKY_URL + "?extended=1", true);
        }
        return imBereich(gebiet.breiteMin, gebiet.laengeMin, gebiet.breiteMax, gebiet.laengeMax);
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
                + "&lamax=" + breiteMax + "&lomax=" + laengeMax, true);
    }

    /** Ein bestimmtes Flugzeug über seine ICAO-24-Adresse, leer wenn OpenSky es gerade nicht sieht. */
    public Optional<LiveFlugzeug> flugzeug(String icao24) {
        List<LiveFlugzeug> treffer =
                abfragen(OPENSKY_URL + "?extended=1&icao24=" + enc(icao24.toLowerCase()), false);
        return treffer.stream().findFirst();
    }

    /** Nur die Flugzeuge in der Luft aus einer Liste. */
    public static List<LiveFlugzeug> inDerLuft(List<LiveFlugzeug> flugzeuge) {
        return flugzeuge.stream().filter(f -> !f.aufBoden()).toList();
    }

    /** Nur Flugzeuge, deren Rufzeichen so beginnt, z. B. {@code "DLH"} für Lufthansa. */
    public static List<LiveFlugzeug> mitRufzeichen(List<LiveFlugzeug> flugzeuge, String anfang) {
        return new FlugFilter().wo(FlugFilter.Wo.ALLE).rufzeichen(anfang).anwenden(flugzeuge);
    }

    /** Abfrage-Guthaben, das OpenSky laut letzter Antwort heute noch übrig hat; null wenn unbekannt. */
    public Integer restGuthaben() {
        return restGuthaben;
    }

    /** true, wenn mit OpenSky-Konto abgefragt wird (mehr Guthaben). */
    public boolean mitKonto() {
        return zugang.isPresent();
    }

    /**
     * Speichert jede erfolgreiche Antwort in dieser Datei, damit sie beim nächsten Start ohne
     * Verbindung oder bei aufgebrauchtem Guthaben mit {@link #ausDatei(Path)} gelesen werden kann.
     */
    public LiveFlugzeuge mitCache(Path datei) {
        this.cacheDatei = datei;
        return this;
    }

    /** Liest eine gespeicherte OpenSky-Antwort (siehe {@link #mitCache(Path)}). */
    public static List<LiveFlugzeug> ausDatei(Path datei) throws IOException {
        return auswerten(Files.readString(datei, StandardCharsets.UTF_8));
    }

    private List<LiveFlugzeug> abfragen(String url, boolean speichern) {
        HttpResponse<String> antwort = opensky(url);
        antwort.headers().firstValue("X-Rate-Limit-Remaining").ifPresent(wert -> {
            try {
                restGuthaben = Integer.parseInt(wert.strip());
            } catch (NumberFormatException e) {
                // ignorieren
            }
        });
        if (antwort.statusCode() == 429) {
            restGuthaben = 0;
            OptionalLong warten = antwort.headers().firstValueAsLong("X-Rate-Limit-Retry-After-Seconds");
            throw new FlightApiException(
                    "OpenSky: zu viele Abfragen (Tageslimit erreicht"
                            + (warten.isPresent() ? ", wieder möglich in " + dauer(warten.getAsLong()) : "")
                            + ")",
                    429, "rate_limited", true, warten.isPresent() ? warten.getAsLong() : null, null);
        }
        if (antwort.statusCode() == 401) {
            throw new FlightApiException("OpenSky: Anmeldung abgelehnt (HTTP 401), opensky.json prüfen",
                    401, "unauthorized", false);
        }
        if (antwort.statusCode() >= 400) {
            throw new FlightApiException("OpenSky: HTTP " + antwort.statusCode(),
                    antwort.statusCode(), null, antwort.statusCode() >= 500);
        }
        List<LiveFlugzeug> liste = auswerten(antwort.body());
        Path datei = cacheDatei;
        if (speichern && datei != null) {
            try {
                Path temp = datei.resolveSibling(datei.getFileName() + ".tmp");
                Files.writeString(temp, antwort.body(), StandardCharsets.UTF_8);
                Files.move(temp, datei, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                System.out.println("[Flugdaten] Cache nicht gespeichert: " + e.getMessage());
            }
        }
        return liste;
    }

    private static List<LiveFlugzeug> auswerten(String json) {
        List<LiveFlugzeug> liste = new ArrayList<>();
        Json.parse(json).path("states").forEach(s -> {
            LiveFlugzeug f = LiveFlugzeug.aus(s);
            if (f.hatPosition()) {
                liste.add(f);
            }
        });
        liste.sort(Comparator.comparingDouble(LiveFlugzeug::flughoehe).reversed());
        return liste;
    }

    private HttpResponse<String> opensky(String url) {
        if (zugang.isEmpty()) {
            return senden(url, null);
        }
        HttpResponse<String> antwort = senden(url, zugang.get().token(http));
        if (antwort.statusCode() == 401) { // Token abgelaufen: einmal neu anmelden
            zugang.get().vergessen();
            antwort = senden(url, zugang.get().token(http));
        }
        return antwort;
    }

    private static String dauer(long sekunden) {
        return sekunden >= 3600 ? (sekunden / 3600) + " h " + (sekunden % 3600 / 60) + " min"
                : sekunden >= 60 ? (sekunden / 60) + " min" : sekunden + " s";
    }

    // ---- adsbdb: Flugzeugtyp und Route -----------------------------------------------------

    /**
     * Typ, Kennzeichen und Halter zu einer ICAO-24-Adresse; leer, wenn adsbdb das Flugzeug nicht
     * kennt. Ergebnisse werden gemerkt, eine zweite Frage kostet keine Abfrage.
     */
    public Optional<FlugzeugInfo> flugzeugInfo(String icao24) {
        String schluessel = icao24.toLowerCase();
        Optional<FlugzeugInfo> gemerkt = infoCache.get(schluessel);
        if (gemerkt != null) {
            return gemerkt;
        }
        Optional<FlugzeugInfo> info = adsbdb("aircraft/" + enc(schluessel), "aircraft").map(FlugzeugInfo::aus);
        infoCache.put(schluessel, info);
        return info;
    }

    /** Typ, Kennzeichen und Halter eines Live-Flugzeugs. */
    public Optional<FlugzeugInfo> flugzeugInfo(LiveFlugzeug flugzeug) {
        return flugzeugInfo(flugzeug.icao24());
    }

    /** Start- und Zielflughafen zu einem Rufzeichen wie {@code DLH400}; leer, wenn unbekannt. Wird gemerkt. */
    public Optional<FlugRoute> route(String rufzeichen) {
        if (rufzeichen == null || rufzeichen.isBlank()) {
            return Optional.empty();
        }
        String schluessel = rufzeichen.strip().toUpperCase();
        Optional<FlugRoute> gemerkt = routenCache.get(schluessel);
        if (gemerkt != null) {
            return gemerkt;
        }
        Optional<FlugRoute> route = adsbdb("callsign/" + enc(schluessel), "flightroute").map(FlugRoute::aus);
        routenCache.put(schluessel, route);
        return route;
    }

    /** Start- und Zielflughafen eines Live-Flugzeugs; leer ohne Rufzeichen oder wenn unbekannt. */
    public Optional<FlugRoute> route(LiveFlugzeug flugzeug) {
        return route(flugzeug.rufzeichen());
    }

    private Optional<JsonNode> adsbdb(String pfad, String feld) {
        HttpResponse<String> antwort = senden(ADSBDB_URL + "/" + pfad, null);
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

    /**
     * Lädt eine beliebige Datei (z. B. das Flugzeugfoto aus {@link FlugzeugInfo#fotoUrl()}) über
     * dieselbe Verbindung, also auch über den Proxy aus {@code proxy.txt}.
     */
    public byte[] datei(String url) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30)).GET().build();
        try {
            HttpResponse<byte[]> antwort = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (antwort.statusCode() >= 400) {
                throw new FlightApiException(request.uri().getHost() + ": HTTP " + antwort.statusCode(),
                        antwort.statusCode(), null, antwort.statusCode() >= 500);
            }
            return antwort.body();
        } catch (IOException e) {
            throw new FlightApiException("Keine Verbindung zu " + request.uri().getHost() + ": " + e, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new FlightApiException("Abgebrochen", e);
        }
    }

    // ---- HTTP ------------------------------------------------------------------------------

    private HttpResponse<String> senden(String url, String token) {
        HttpRequest.Builder anfrage = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(90)) // weltweit sind es mehrere MB
                .header("Accept", "application/json")
                .GET();
        if (token != null) {
            anfrage.header("Authorization", "Bearer " + token);
        }
        HttpRequest request = anfrage.build();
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

    /** Zeitpunkt der Datei (für Anzeige „Stand von …“ beim Cache). */
    public static Instant stand(Path datei) throws IOException {
        return Files.getLastModifiedTime(datei).toInstant();
    }
}
