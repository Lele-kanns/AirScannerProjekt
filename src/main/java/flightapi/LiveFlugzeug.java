package flightapi;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;

/**
 * Ein Flugzeug, wie es OpenSky gerade sieht (ein „State Vector“).
 *
 * @param icao24            ICAO-24-Bit-Adresse (Transponder-Kennung), z. B. {@code 3c6444}
 * @param rufzeichen        Rufzeichen, z. B. {@code DLH400} (kann null sein)
 * @param herkunftsland     Land der Registrierung
 * @param breitengrad       Breitengrad in Grad (kann null sein)
 * @param laengengrad       Längengrad in Grad (kann null sein)
 * @param hoeheMeter        barometrische Höhe in Metern (kann null sein)
 * @param geoHoeheMeter     geometrische (GPS-)Höhe in Metern (kann null sein)
 * @param aufBoden          true, wenn das Flugzeug am Boden ist
 * @param geschwindigkeitKmh Geschwindigkeit über Grund in km/h (kann null sein)
 * @param kursGrad          Kurs in Grad, 0 = Norden, 90 = Osten (kann null sein)
 * @param steigrateMs       Steig- (+) oder Sinkrate (−) in m/s (kann null sein)
 * @param squawk            Transpondercode (kann null sein)
 * @param kategorie         Flugzeugkategorie als Zahl, siehe {@link #kategorieText()} (kann null sein)
 * @param letzterKontakt    Zeitpunkt der letzten Meldung (kann null sein)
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
        Instant letzterKontakt) {

    private static final String[] KATEGORIEN = {
        "keine Angabe", "keine ADS-B-Kategorie", "leicht (< 7 t)", "klein (7-34 t)", "groß (34-136 t)",
        "groß mit starker Wirbelschleppe (z. B. B757)", "schwer (> 136 t)", "Hochleistung (> 5 g, > 740 km/h)",
        "Hubschrauber", "Segelflugzeug", "leichter als Luft", "Fallschirmspringer", "Ultraleicht",
        "reserviert", "Drohne", "Raumfahrzeug", "Rettungsfahrzeug (Boden)", "Servicefahrzeug (Boden)",
        "Hindernis (Punkt)", "Hindernis (Gruppe)", "Hindernis (Linie)",
    };

    /** Aus einem State Vector von OpenSky (JSON-Array, Reihenfolge laut OpenSky-Doku). */
    static LiveFlugzeug aus(JsonNode s) {
        Double geschwindigkeit = zahl(s, 9);
        Long kontakt = s.has(4) && s.get(4).isNumber() ? s.get(4).longValue() : null;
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
                s.has(17) && s.get(17).isNumber() ? s.get(17).intValue() : null,
                kontakt == null ? null : Instant.ofEpochSecond(kontakt));
    }

    private static Double zahl(JsonNode s, int index) {
        JsonNode wert = Json.element(s, index);
        return wert != null && wert.isNumber() ? wert.doubleValue() : null;
    }

    private static String text(JsonNode s, int index) {
        JsonNode wert = Json.element(s, index);
        return wert == null ? null : wert.asText();
    }

    /** true, wenn eine Position bekannt ist. */
    public boolean hatPosition() {
        return breitengrad != null && laengengrad != null;
    }

    /** Höhe in Fuß (wie im Cockpit), null wenn unbekannt. */
    public Double hoeheFuss() {
        return hoeheMeter == null ? null : hoeheMeter / 0.3048;
    }

    /** true bei Squawk 7500 (Entführung), 7600 (Funkausfall) oder 7700 (Notfall). */
    public boolean notfall() {
        return "7500".equals(squawk) || "7600".equals(squawk) || "7700".equals(squawk);
    }

    /** Kategorie als Text, z. B. {@code schwer (> 136 t)}. */
    public String kategorieText() {
        return kategorie == null || kategorie < 0 || kategorie >= KATEGORIEN.length
                ? "unbekannt" : KATEGORIEN[kategorie];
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
