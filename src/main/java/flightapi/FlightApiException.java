package flightapi;

/**
 * Fehler beim Abfragen einer Flug-Datenquelle (gflights-Server, OpenSky oder adsbdb).
 *
 * <p>Ungeprüfte Exception: Du musst sie nicht abfangen, kannst es aber, z. B. um bei
 * {@link #istWiederholbar()} später noch einmal zu fragen.
 */
public class FlightApiException extends RuntimeException {

    private final int httpStatus;
    private final String fehlerTyp;
    private final boolean wiederholbar;

    public FlightApiException(String nachricht) {
        this(nachricht, 0, null, false, null);
    }

    public FlightApiException(String nachricht, Throwable ursache) {
        this(nachricht, 0, null, false, ursache);
    }

    public FlightApiException(String nachricht, int httpStatus, String fehlerTyp, boolean wiederholbar) {
        this(nachricht, httpStatus, fehlerTyp, wiederholbar, null);
    }

    private FlightApiException(
            String nachricht, int httpStatus, String fehlerTyp, boolean wiederholbar, Throwable ursache) {
        super(nachricht, ursache);
        this.httpStatus = httpStatus;
        this.fehlerTyp = fehlerTyp;
        this.wiederholbar = wiederholbar;
    }

    /** HTTP-Status der Antwort, 0 wenn gar keine Antwort kam (z. B. Server nicht erreichbar). */
    public int getHttpStatus() {
        return httpStatus;
    }

    /** Fehlertyp des gflights-Servers, z. B. {@code validation_error} oder {@code upstream_blocked}; sonst null. */
    public String getFehlerTyp() {
        return fehlerTyp;
    }

    /** true, wenn ein späterer neuer Versuch klappen kann (z. B. Zeitüberschreitung, Google blockt kurz). */
    public boolean istWiederholbar() {
        return wiederholbar;
    }
}
