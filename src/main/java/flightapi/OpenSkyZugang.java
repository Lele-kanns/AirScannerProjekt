package flightapi;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Optionales OpenSky-Konto. Ohne Konto gibt es 400 Abfrage-Guthaben pro Tag (eine weltweite
 * Abfrage kostet 4), mit kostenlosem Konto 4000.
 *
 * <p>Einrichten: auf opensky-network.org anmelden → Account → „API Client“ anlegen → die Datei
 * {@code credentials.json} herunterladen und als {@code opensky.json} in den Projektordner legen.
 * Alternativ die Umgebungsvariablen {@code OPENSKY_CLIENT_ID} und {@code OPENSKY_CLIENT_SECRET}.
 * Die Datei ist persönlich und steht in {@code .gitignore}.
 *
 * <p>OpenSky benutzt OAuth2 („client credentials“): mit ID und Secret holt sich das Programm ein
 * Token, das 30 Minuten gilt, und schickt es bei jeder Abfrage mit.
 */
final class OpenSkyZugang {

    static final String TOKEN_URL =
            "https://auth.opensky-network.org/auth/realms/opensky-network/protocol/openid-connect/token";

    private final String clientId;
    private final String clientSecret;
    private String token;
    private Instant gueltigBis = Instant.EPOCH;

    private OpenSkyZugang(String clientId, String clientSecret) {
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    /** Liest die Zugangsdaten aus {@code opensky.json} oder den Umgebungsvariablen; leer ohne Konto. */
    static Optional<OpenSkyZugang> laden() {
        Path datei = Path.of("opensky.json");
        if (Files.isRegularFile(datei)) {
            try {
                JsonNode json = Json.parse(Files.readString(datei, StandardCharsets.UTF_8));
                String id = erstes(json, "clientId", "client_id");
                String secret = erstes(json, "clientSecret", "client_secret");
                if (id != null && secret != null) {
                    System.out.println("[OpenSky] Konto aus " + datei.toAbsolutePath() + " (" + id + ")");
                    return Optional.of(new OpenSkyZugang(id, secret));
                }
                System.out.println("[OpenSky] " + datei.toAbsolutePath() + " enthält kein clientId/clientSecret");
            } catch (IOException | FlightApiException e) {
                System.out.println("[OpenSky] " + datei.toAbsolutePath() + " nicht lesbar: " + e.getMessage());
            }
        }
        String id = System.getenv("OPENSKY_CLIENT_ID");
        String secret = System.getenv("OPENSKY_CLIENT_SECRET");
        if (id != null && !id.isBlank() && secret != null && !secret.isBlank()) {
            System.out.println("[OpenSky] Konto aus Umgebungsvariablen (" + id.strip() + ")");
            return Optional.of(new OpenSkyZugang(id.strip(), secret.strip()));
        }
        return Optional.empty();
    }

    private static String erstes(JsonNode json, String... felder) {
        for (String feld : felder) {
            String wert = Json.text(json, feld);
            if (wert != null && !wert.isBlank()) {
                return wert.strip();
            }
        }
        return null;
    }

    String clientId() {
        return clientId;
    }

    /** Gültiges Token; holt bei Bedarf ein neues. */
    synchronized String token(HttpClient http) {
        if (token != null && Instant.now().isBefore(gueltigBis)) {
            return token;
        }
        String formular = "grant_type=client_credentials"
                + "&client_id=" + URLEncoder.encode(clientId, StandardCharsets.UTF_8)
                + "&client_secret=" + URLEncoder.encode(clientSecret, StandardCharsets.UTF_8);
        HttpRequest anfrage = HttpRequest.newBuilder(URI.create(TOKEN_URL))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(formular))
                .build();
        HttpResponse<String> antwort;
        try {
            antwort = http.send(anfrage, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new FlightApiException("OpenSky-Anmeldung: keine Verbindung (" + e.getMessage() + ")", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new FlightApiException("Abgebrochen", e);
        }
        if (antwort.statusCode() != 200) {
            throw new FlightApiException("OpenSky-Anmeldung fehlgeschlagen (HTTP " + antwort.statusCode()
                    + "), clientId/clientSecret in opensky.json prüfen", antwort.statusCode(), "unauthorized", false);
        }
        JsonNode json = Json.parse(antwort.body());
        token = Json.text(json, "access_token");
        Double sekunden = Json.zahl(json, "expires_in");
        // eine Minute Puffer, damit das Token nicht mitten in einer Abfrage abläuft
        gueltigBis = Instant.now().plusSeconds((long) (sekunden == null ? 1800 : sekunden) - 60);
        if (token == null) {
            throw new FlightApiException("OpenSky-Anmeldung: Antwort ohne Token");
        }
        return token;
    }

    /** Token verwerfen, z. B. nach HTTP 401. */
    synchronized void vergessen() {
        token = null;
    }
}
