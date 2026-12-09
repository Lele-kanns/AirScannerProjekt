package flightapi;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Ein Flughafen.
 *
 * @param iata      IATA-Code, z. B. {@code FRA}
 * @param icao      ICAO-Code, z. B. {@code EDDF} (kann null sein)
 * @param name      Name des Flughafens
 * @param stadt     Stadt (kann null sein)
 * @param land      Land als ISO-Code ({@code DE}) oder Name, je nach Quelle (kann null sein)
 * @param zeitzone  IANA-Zeitzone, z. B. {@code Europe/Berlin} (kann null sein)
 * @param breitengrad  Breitengrad in Grad (kann null sein)
 * @param laengengrad  Längengrad in Grad (kann null sein)
 */
public record Flughafen(
        String iata,
        String icao,
        String name,
        String stadt,
        String land,
        String zeitzone,
        Double breitengrad,
        Double laengengrad) {

    /** Aus einem Flughafen-Objekt des gflights-Servers. */
    static Flughafen ausGflights(JsonNode n) {
        return new Flughafen(
                Json.text(n, "iata"),
                Json.text(n, "icao"),
                Json.text(n, "name"),
                Json.text(n, "city"),
                Json.text(n, "country"),
                Json.text(n, "tz"),
                Json.zahl(n, "lat"),
                Json.zahl(n, "lon"));
    }

    /** Aus einem Flughafen-Objekt von adsbdb.com (Start/Ziel einer Route). */
    static Flughafen ausAdsbdb(JsonNode n) {
        if (Json.fehlt(n)) {
            return null;
        }
        return new Flughafen(
                Json.text(n, "iata_code"),
                Json.text(n, "icao_code"),
                Json.text(n, "name"),
                Json.text(n, "municipality"),
                Json.text(n, "country_iso_name"),
                null,
                Json.zahl(n, "latitude"),
                Json.zahl(n, "longitude"));
    }

    @Override
    public String toString() {
        return iata + " – " + name + (stadt != null ? " (" + stadt + ")" : "");
    }
}
