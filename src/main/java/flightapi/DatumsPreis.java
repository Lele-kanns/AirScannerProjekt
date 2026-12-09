package flightapi;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;

/**
 * Günstigster Preis für ein Reisedatum (Ergebnis der Datumssuche).
 *
 * @param hinflug   Datum des Hinflugs
 * @param rueckflug Datum des Rückflugs (null bei einfacher Strecke)
 * @param status    {@code priced} (Preis gefunden), {@code no_flights}, {@code failed},
 *                  {@code skipped_past}, {@code skipped_breaker} oder {@code skipped_deadline}
 * @param preis     günstigster Preis, null ohne Preis
 * @param waehrung  Währung des Preises (kann null sein)
 * @param umstiege  Umstiege der günstigsten Verbindung (kann null sein)
 * @param dauerMinuten Dauer der günstigsten Verbindung (kann null sein)
 */
public record DatumsPreis(
        LocalDate hinflug,
        LocalDate rueckflug,
        String status,
        Double preis,
        String waehrung,
        Integer umstiege,
        Integer dauerMinuten) {

    static DatumsPreis aus(JsonNode n) {
        if (Json.fehlt(n)) {
            return null;
        }
        JsonNode preisNode = n.get("min_price");
        Double preis = Json.fehlt(preisNode) ? null : Json.zahl(preisNode, "amount");
        return new DatumsPreis(
                Json.datum(n, "departure_date"),
                Json.datum(n, "return_date"),
                Json.text(n, "status"),
                preis,
                Json.fehlt(preisNode) ? null : Json.text(preisNode, "currency"),
                Json.ganzzahl(n, "cheapest_stops"),
                Json.ganzzahl(n, "cheapest_duration_minutes"));
    }

    @Override
    public String toString() {
        String datum = hinflug + (rueckflug != null ? " – " + rueckflug : "");
        return datum + ": " + (preis != null ? String.format("%.0f %s", preis, waehrung) : status);
    }
}
