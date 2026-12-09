package flightapi;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Stammdaten eines Flugzeugs von adsbdb.com.
 *
 * @param typ           Typ, z. B. {@code A320 214}
 * @param icaoTyp       ICAO-Typcode, z. B. {@code A320}
 * @param hersteller    z. B. {@code Airbus}
 * @param kennzeichen   Luftfahrzeugkennzeichen, z. B. {@code D-AIPE}
 * @param besitzer      eingetragener Halter, z. B. {@code Lufthansa}
 * @param land          Land des Halters
 * @param fotoUrl       Link zu einem Foto (kann null sein)
 * @param roh           das vollständige JSON
 */
public record FlugzeugInfo(
        String typ,
        String icaoTyp,
        String hersteller,
        String kennzeichen,
        String besitzer,
        String land,
        String fotoUrl,
        JsonNode roh) {

    static FlugzeugInfo aus(JsonNode n) {
        return new FlugzeugInfo(
                Json.text(n, "type"),
                Json.text(n, "icao_type"),
                Json.text(n, "manufacturer"),
                Json.text(n, "registration"),
                Json.text(n, "registered_owner"),
                Json.text(n, "registered_owner_country_name"),
                Json.text(n, "url_photo"),
                n);
    }

    @Override
    public String toString() {
        return hersteller + " " + typ + ", " + kennzeichen + " (" + besitzer + ", " + land + ")";
    }
}
