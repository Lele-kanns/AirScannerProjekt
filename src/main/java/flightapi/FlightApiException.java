package flightapi;

/**
 * Fehler beim Abfragen einer Flug-Datenquelle (OpenSky oder adsbdb).
 *
 * <p>Ungeprüfte Exception: Du musst sie nicht abfangen, kannst es aber, z. B. um bei
 * {@link #istWiederholbar()} später noch einmal zu fragen.
 */
public class FlightApiException extends RuntimeException {

    private final int httpStatus;
    private final String fehlerTyp;
    private final boolean wiederholbar;
    private final Long wiederholenNachSekunden;

    public FlightApiException(String nachricht) {
        this(nachricht, 0, null, false, null, null);
    }

    public FlightApiException(String nachricht, Throwable ursache) {
        this(nachricht, 0, null, false, null, ursache);
    }

    public FlightApiException(String nachricht, int httpStatus, String fehlerTyp, boolean wiederholbar) {
        this(nachricht, httpStatus, fehlerTyp, wiederholbar, null, null);
    }

    FlightApiException(String nachricht, int httpStatus, String fehlerTyp, boolean wiederholbar,
            Long wiederholenNachSekunden, Throwable ursache) {
        super(nachricht, ursache);
        this.httpStatus = httpStatus;
        this.fehlerTyp = fehlerTyp;
        this.wiederholbar = wiederholbar;
        this.wiederholenNachSekunden = wiederholenNachSekunden;
    }

    /** HTTP-Status der Antwort, 0 wenn gar keine Antwort kam (z. B. keine Verbindung). */
    public int getHttpStatus() {
        return httpStatus;
    }

    /** Kurzer Fehlertyp, z. B. {@code rate_limited} oder {@code unauthorized}; sonst null. */
    public String getFehlerTyp() {
        return fehlerTyp;
    }

    /** true, wenn ein späterer neuer Versuch klappen kann (z. B. Zeitüberschreitung, Tageslimit). */
    public boolean istWiederholbar() {
        return wiederholbar;
    }

    /** Bei Tageslimit: nach wie vielen Sekunden OpenSky wieder antwortet; sonst null. */
    public Long getWiederholenNachSekunden() {
        return wiederholenNachSekunden;
    }
}
