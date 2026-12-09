package flightapi;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Zugriff auf den gflights-Server (Google-Flights-Suche) aus dem Repository
 * <a href="https://github.com/Lele-kanns/FlightAPI">Lele-kanns/FlightAPI</a>, ganz ohne Oberfläche.
 *
 * <p>Voraussetzung: Der Server läuft, z. B. im FlightAPI-Ordner mit {@code uv run gflights serve}
 * (Standardadresse {@code http://localhost:8000}).
 *
 * <pre>
 * FlightApi api = new FlightApi();
 * SuchErgebnis ergebnis = api.suche("FRA", "JFK", LocalDate.of(2027, 3, 10));
 * for (Verbindung v : ergebnis.verbindungen()) {
 *     System.out.println(v);
 * }
 * </pre>
 *
 * Jede Flugsuche ruft eine Seite bei Google ab, also nicht im Sekundentakt suchen.
 * Flughafen- und Airline-Suche fragen Google nie, die gehen beliebig oft.
 * Fehler kommen als {@link FlightApiException}.
 */
public class FlightApi {

    /** Standardadresse des gflights-Servers. */
    public static final String STANDARD_URL = "http://localhost:8000";

    private final String basisUrl;
    private final String apiSchluessel;
    private final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    /** Server unter {@code http://localhost:8000}, ohne API-Schlüssel. */
    public FlightApi() {
        this(STANDARD_URL, null);
    }

    /** Server unter einer anderen Adresse, ohne API-Schlüssel. */
    public FlightApi(String basisUrl) {
        this(basisUrl, null);
    }

    /**
     * @param basisUrl      Adresse des Servers, z. B. {@code http://localhost:8000}
     * @param apiSchluessel Schlüssel, falls der Server mit {@code GF_API_KEYS} läuft; sonst null
     */
    public FlightApi(String basisUrl, String apiSchluessel) {
        this.basisUrl = basisUrl.endsWith("/") ? basisUrl.substring(0, basisUrl.length() - 1) : basisUrl;
        this.apiSchluessel = apiSchluessel == null || apiSchluessel.isBlank() ? null : apiSchluessel.trim();
    }

    // ---- Server ---------------------------------------------------------------------------

    /** true, wenn der Server erreichbar ist und antwortet. Wirft nie eine Exception. */
    public boolean serverLaeuft() {
        try {
            return "ok".equals(Json.text(get("/health"), "status"));
        } catch (FlightApiException e) {
            return false;
        }
    }

    // ---- Flugsuche ------------------------------------------------------------------------

    /** Einfache Suche: Flüge von {@code von} nach {@code nach} an einem Tag, mit Standardfiltern. */
    public SuchErgebnis suche(String von, String nach, LocalDate datum) {
        return suche(new Suchanfrage(von, nach, datum));
    }

    /**
     * Suche mit allen Filtern aus {@link Suchanfrage}. Ist ein Rückflugdatum gesetzt, kommen die
     * Hinflüge; die Rückflüge zu einem davon liefert {@link #rueckfluege(Suchanfrage, Verbindung)}.
     */
    public SuchErgebnis suche(Suchanfrage anfrage) {
        return SuchErgebnis.aus(post("/v1/flights/search", anfrage.alsSucheJson()));
    }

    /**
     * Rückflüge zu einem gewählten Hinflug (zweiter Schritt einer Rundreise).
     *
     * @param anfrage  dieselbe Anfrage wie bei der Hinflug-Suche (mit Rückflugdatum)
     * @param hinflug  eine Verbindung aus dem Ergebnis von {@link #suche(Suchanfrage)}
     */
    public SuchErgebnis rueckfluege(Suchanfrage anfrage, Verbindung hinflug) {
        if (hinflug.selectionToken() == null) {
            throw new IllegalArgumentException(
                    "Diese Verbindung hat kein selection_token: Sie stammt nicht aus einer Rundreise-Suche");
        }
        return SuchErgebnis.aus(post("/v1/flights/returns", anfrage.alsRueckflugJson(hinflug.selectionToken())));
    }

    /**
     * Günstigste Tage für eine einfache Strecke zwischen zwei Daten (eine Google-Seite pro Tag,
     * höchstens 31 Tage).
     *
     * @param anfrage Strecke und Filter; Hin-/Rückflugdatum, Sortierung und Limit werden hier ignoriert
     */
    public DatumsErgebnis guenstigsteTage(Suchanfrage anfrage, LocalDate ab, LocalDate bis) {
        return guenstigsteTage(anfrage, ab, bis, null);
    }

    /**
     * Günstigste Tage, optional für eine Rundreise mit fester Dauer und nur an bestimmten Wochentagen.
     *
     * @param reisedauerTage Tage zwischen Hin- und Rückflug, null für einfache Strecke
     * @param wochentage     nur diese Abflugtage, z. B. {@code DayOfWeek.FRIDAY}; leer = alle
     */
    public DatumsErgebnis guenstigsteTage(
            Suchanfrage anfrage, LocalDate ab, LocalDate bis, Integer reisedauerTage, DayOfWeek... wochentage) {
        return DatumsErgebnis.aus(
                post("/v1/flights/dates", anfrage.alsDatumsJson(ab, bis, reisedauerTage, wochentage)));
    }

    // ---- Flughäfen und Airlines (ohne Google) ------------------------------------------

    /** Flughäfen nach Code, Stadt oder Name suchen, z. B. {@code "frankfurt"} oder {@code "München"}. */
    public List<Flughafen> flughaefenSuchen(String text) {
        return flughaefenSuchen(text, 10);
    }

    public List<Flughafen> flughaefenSuchen(String text, int hoechstens) {
        List<Flughafen> liste = new ArrayList<>();
        get("/v1/airports?q=" + enc(text) + "&limit=" + hoechstens)
                .forEach(n -> liste.add(Flughafen.ausGflights(n)));
        return liste;
    }

    /**
     * Flughafen zu einem Code (IATA wie {@code FRA}, ICAO wie {@code EDDF}).
     * Bei einem Stadtcode wie {@code NYC} der erste Flughafen; alle liefert {@link #flughaefenZuCode}.
     * Unbekannter Code: {@link FlightApiException} mit Status 404.
     */
    public Flughafen flughafen(String code) {
        return flughaefenZuCode(code).get(0);
    }

    /** Alle Flughäfen zu einem Code: einer bei einem Flughafen, mehrere bei einem Stadtcode wie {@code NYC}. */
    public List<Flughafen> flughaefenZuCode(String code) {
        List<Flughafen> liste = new ArrayList<>();
        get("/v1/airports/" + enc(code)).path("airports").forEach(n -> liste.add(Flughafen.ausGflights(n)));
        return liste;
    }

    /** Airlines nach Code oder Name suchen, z. B. {@code "luft"} oder {@code "LH"}. */
    public List<Airline> airlinesSuchen(String text) {
        List<Airline> liste = new ArrayList<>();
        get("/v1/airlines?q=" + enc(text) + "&limit=20")
                .forEach(n -> liste.add(new Airline(Json.text(n, "code"), Json.text(n, "name"))));
        return liste;
    }

    // ---- Direkter Zugriff -----------------------------------------------------------------

    /**
     * Beliebiger GET-Aufruf, Antwort als JSON, z. B. {@code get("/v1/meta")}.
     * Alle Pfade stehen unter {@code http://localhost:8000/docs}.
     */
    public JsonNode get(String pfad) {
        return senden(anfrage(pfad).GET().build());
    }

    /** Beliebiger POST-Aufruf mit JSON-Inhalt, Antwort als JSON. */
    public JsonNode post(String pfad, JsonNode inhalt) {
        HttpRequest request = anfrage(pfad)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(inhalt.toString(), StandardCharsets.UTF_8))
                .build();
        return senden(request);
    }

    private HttpRequest.Builder anfrage(String pfad) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(basisUrl + pfad))
                .timeout(Duration.ofSeconds(180)) // die Datumssuche darf bis zu 150 s dauern
                .header("Accept", "application/json");
        if (apiSchluessel != null) {
            builder.header("X-API-Key", apiSchluessel);
        }
        return builder;
    }

    private JsonNode senden(HttpRequest request) {
        HttpResponse<String> antwort;
        try {
            antwort = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (ConnectException e) {
            throw new FlightApiException("gflights-Server unter " + basisUrl + " nicht erreichbar. "
                    + "Läuft er? (im FlightAPI-Ordner: uv run gflights serve)", e);
        } catch (HttpTimeoutException e) {
            throw new FlightApiException("Zeitüberschreitung bei " + request.uri(), 0, "timeout", true);
        } catch (IOException e) {
            throw new FlightApiException("Verbindungsfehler bei " + request.uri() + ": " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new FlightApiException("Abgebrochen", e);
        }
        if (antwort.statusCode() >= 400) {
            throw fehlerAus(antwort);
        }
        return Json.parse(antwort.body());
    }

    /** Fehlerantwort des Servers: {"detail": ..., "error_type": ..., "retryable": ...}. */
    private static FlightApiException fehlerAus(HttpResponse<String> antwort) {
        int status = antwort.statusCode();
        try {
            JsonNode fehler = Json.parse(antwort.body());
            String detail = Json.text(fehler, "detail");
            return new FlightApiException(
                    "HTTP " + status + ": " + (detail != null ? detail : antwort.body()),
                    status,
                    Json.text(fehler, "error_type"),
                    Json.wahr(fehler, "retryable"));
        } catch (FlightApiException keinJson) {
            return new FlightApiException("HTTP " + status + ": " + antwort.body(), status, null, status >= 500);
        }
    }

    private static String enc(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
