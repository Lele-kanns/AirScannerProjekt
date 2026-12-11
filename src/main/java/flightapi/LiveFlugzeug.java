package flightapi;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.Map;

/**
 * Ein Flugzeug, wie es OpenSky gerade sieht (ein „State Vector“). Enthält jedes Feld, das auch
 * {@code live_flights/flights_now.py} im FlightAPI-Repository anzeigt.
 *
 * @param icao24             ICAO-24-Bit-Adresse (Transponder-Kennung), z. B. {@code 3c6444}
 * @param rufzeichen         Rufzeichen, z. B. {@code DLH400} (kann null sein)
 * @param herkunftsland      Land der Registrierung
 * @param breitengrad        Breitengrad in Grad (kann null sein)
 * @param laengengrad        Längengrad in Grad (kann null sein)
 * @param hoeheMeter         barometrische Höhe in Metern (kann null sein)
 * @param geoHoeheMeter      geometrische (GPS-)Höhe in Metern (kann null sein)
 * @param aufBoden           true, wenn das Flugzeug am Boden ist
 * @param geschwindigkeitKmh Geschwindigkeit über Grund in km/h (kann null sein)
 * @param kursGrad           Kurs in Grad, 0 = Norden, 90 = Osten (kann null sein)
 * @param steigrateMs        Steig- (+) oder Sinkrate (−) in m/s (kann null sein)
 * @param squawk             Transpondercode (kann null sein)
 * @param kategorie          Flugzeugkategorie als Zahl, siehe {@link #kategorieText()} (kann null sein)
 * @param letzterKontakt     Zeitpunkt der letzten Meldung (kann null sein)
 * @param letztePosition     Zeitpunkt der letzten Positionsmeldung (kann null sein)
 * @param spi                true, wenn der Pilot „Ident“ gedrückt hat (Special Purpose Indicator)
 * @param positionsquelle    0 ADS-B, 1 ASTERIX, 2 MLAT, 3 FLARM (kann null sein)
 */
public record LiveFlugzeug(
        String icao24,
        String rufzeichen,
        String herkunftsland,
        Double breitengrad,
        Double laengengrad,
        Double hoeheMeter,
        Double geoHoeheMeter,
        boolean aufBoden,
        Double geschwindigkeitKmh,
        Double kursGrad,
        Double steigrateMs,
        String squawk,
        Integer kategorie,
        Instant letzterKontakt,
        Instant letztePosition,
        boolean spi,
        Integer positionsquelle) {

    private static final String[] KATEGORIEN = {
        "keine Angabe", "keine ADS-B-Kategorie", "leicht (< 7 t)", "klein (7-34 t)", "groß (34-136 t)",
        "groß mit starker Wirbelschleppe (z. B. B757)", "schwer (> 136 t)", "Hochleistung (> 5 g, > 740 km/h)",
        "Hubschrauber", "Segelflugzeug", "leichter als Luft", "Fallschirmspringer", "Ultraleicht",
        "reserviert", "Drohne", "Raumfahrzeug", "Rettungsfahrzeug (Boden)", "Servicefahrzeug (Boden)",
        "Hindernis (Punkt)", "Hindernis (Gruppe)", "Hindernis (Linie)",
    };

    private static final String[] POSITIONSQUELLEN = {"ADS-B", "ASTERIX", "MLAT", "FLARM"};

    /** Notfall-Transpondercodes und ihre Bedeutung. */
    public static final Map<String, String> NOTFALL_CODES =
            Map.of("7500", "Entführung", "7600", "Funkausfall", "7700", "Notfall");

    /** Aus einem State Vector von OpenSky (JSON-Array, Reihenfolge laut OpenSky-Doku). */
    static LiveFlugzeug aus(JsonNode s) {
        Double geschwindigkeit = zahl(s, 9);
        String rufzeichen = text(s, 1);
        return new LiveFlugzeug(
                text(s, 0),
                rufzeichen == null || rufzeichen.isBlank() ? null : rufzeichen.trim(),
                text(s, 2),
                zahl(s, 6),
                zahl(s, 5),
                zahl(s, 7),
                zahl(s, 13),
                s.has(8) && s.get(8).asBoolean(),
                geschwindigkeit == null ? null : geschwindigkeit * 3.6,
                zahl(s, 10),
                zahl(s, 11),
                text(s, 14),
                ganzzahl(s, 17),
                zeit(s, 4),
                zeit(s, 3),
                s.has(15) && s.get(15).asBoolean(),
                ganzzahl(s, 16));
    }

    private static Double zahl(JsonNode s, int index) {
        JsonNode wert = Json.element(s, index);
        return wert != null && wert.isNumber() ? wert.doubleValue() : null;
    }

    private static Integer ganzzahl(JsonNode s, int index) {
        JsonNode wert = Json.element(s, index);
        return wert != null && wert.isNumber() ? wert.intValue() : null;
    }

    private static Instant zeit(JsonNode s, int index) {
        JsonNode wert = Json.element(s, index);
        return wert != null && wert.isNumber() ? Instant.ofEpochSecond(wert.longValue()) : null;
    }

    private static String text(JsonNode s, int index) {
        JsonNode wert = Json.element(s, index);
        return wert == null ? null : wert.asText();
    }

    /** true, wenn eine Position bekannt ist. */
    public boolean hatPosition() {
        return breitengrad != null && laengengrad != null;
    }

    /** Flughöhe in Metern: barometrisch, sonst GPS, sonst 0; nie negativ. */
    public double flughoehe() {
        Double h = hoeheMeter != null ? hoeheMeter : geoHoeheMeter;
        return h == null ? 0 : Math.max(0, h);
    }

    /** Höhe in Fuß (wie im Cockpit), null wenn unbekannt. */
    public Double hoeheFuss() {
        return hoeheMeter == null ? null : hoeheMeter / 0.3048;
    }

    /** Geschwindigkeit in Knoten, null wenn unbekannt. */
    public Double geschwindigkeitKnoten() {
        return geschwindigkeitKmh == null ? null : geschwindigkeitKmh / 1.852;
    }

    /** true bei Squawk 7500 (Entführung), 7600 (Funkausfall) oder 7700 (Notfall). */
    public boolean notfall() {
        return squawk != null && NOTFALL_CODES.containsKey(squawk);
    }

    /** Bedeutung des Notfall-Squawks, z. B. {@code Notfall}; null, wenn kein Notfall. */
    public String notfallText() {
        return squawk == null ? null : NOTFALL_CODES.get(squawk);
    }

    /** Kategorie als Text, z. B. {@code schwer (> 136 t)}. */
    public String kategorieText() {
        return kategorie == null || kategorie < 0 || kategorie >= KATEGORIEN.length
                ? "unbekannt" : KATEGORIEN[kategorie];
    }

    /** Positionsquelle als Text, z. B. {@code ADS-B}. */
    public String positionsquelleText() {
        return positionsquelle == null || positionsquelle < 0 || positionsquelle >= POSITIONSQUELLEN.length
                ? "unbekannt" : POSITIONSQUELLEN[positionsquelle];
    }

    /** Anzeigename: Rufzeichen, sonst ICAO-24-Adresse. */
    public String name() {
        return rufzeichen != null ? rufzeichen : icao24;
    }

    /** Kopie an einer anderen Position (für die Bewegung zwischen zwei Abfragen). */
    public LiveFlugzeug mitPosition(double breite, double laenge) {
        return new LiveFlugzeug(icao24, rufzeichen, herkunftsland, breite, laenge, hoeheMeter, geoHoeheMeter,
                aufBoden, geschwindigkeitKmh, kursGrad, steigrateMs, squawk, kategorie, letzterKontakt,
                letztePosition, spi, positionsquelle);
    }

    @Override
    public String toString() {
        return String.format("%-8s %-20s %s  %s m  %s km/h  %s°",
                rufzeichen != null ? rufzeichen : "?",
                herkunftsland,
                hatPosition() ? String.format("%.3f, %.3f", breitengrad, laengengrad) : "keine Position",
                hoeheMeter == null ? "-" : String.format("%.0f", hoeheMeter),
                geschwindigkeitKmh == null ? "-" : String.format("%.0f", geschwindigkeitKmh),
                kursGrad == null ? "-" : String.format("%.0f", kursGrad));
    }
}
