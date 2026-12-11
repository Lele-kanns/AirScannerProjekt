package flightapi;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Ein Flughafen, wie ihn adsbdb.com zu einer Route liefert.
 *
 * @param iata        IATA-Code, z. B. {@code FRA}
 * @param icao        ICAO-Code, z. B. {@code EDDF} (kann null sein)
 * @param name        Name des Flughafens
 * @param stadt       Stadt (kann null sein)
 * @param land        Land, z. B. {@code Germany} (kann null sein)
 * @param breitengrad Breitengrad in Grad (kann null sein)
 * @param laengengrad Längengrad in Grad (kann null sein)
 */
public record Flughafen(
        String iata,
        String icao,
        String name,
        String stadt,
        String land,
        Double breitengrad,
        Double laengengrad) {

    /** Aus einem Flughafen-Objekt von adsbdb.com (Start/Ziel einer Route); null, wenn es fehlt. */
    static Flughafen ausAdsbdb(JsonNode n) {
        if (Json.fehlt(n)) {
            return null;
        }
        return new Flughafen(
                Json.text(n, "iata_code"),
                Json.text(n, "icao_code"),
                Json.text(n, "name"),
                Json.text(n, "municipality"),
                Json.text(n, "country_name"),
                Json.zahl(n, "latitude"),
                Json.zahl(n, "longitude"));
    }

    /** true, wenn die Koordinaten bekannt sind. */
    public boolean hatPosition() {
        return breitengrad != null && laengengrad != null;
    }

    /** Kurz, z. B. {@code FRA Frankfurt am Main}. */
    public String kurz() {
        String code = iata != null ? iata : icao != null ? icao : "?";
        return stadt != null ? code + " " + stadt : code;
    }

    @Override
    public String toString() {
        return (iata != null ? iata : icao) + " – " + name + (stadt != null ? " (" + stadt + ")" : "");
    }
}
