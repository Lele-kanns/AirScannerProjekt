package flightapi;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;

/**
 * Ergebnis der Datumssuche (günstigste Tage).
 *
 * @param preise      ein Eintrag pro geprüftem Datum, nach Datum sortiert
 * @param guenstigster das günstigste Datum, null wenn keins einen Preis hat
 * @param unvollstaendig true, wenn einige Daten nicht abgefragt werden konnten
 * @param roh         die vollständige JSON-Antwort
 */
public record DatumsErgebnis(
        List<DatumsPreis> preise,
        DatumsPreis guenstigster,
        boolean unvollstaendig,
        JsonNode roh) {

    static DatumsErgebnis aus(JsonNode n) {
        List<DatumsPreis> liste = new ArrayList<>();
        n.path("prices").forEach(p -> liste.add(DatumsPreis.aus(p)));
        return new DatumsErgebnis(
                List.copyOf(liste), DatumsPreis.aus(n.get("cheapest")), Json.wahr(n, "partial"), n);
    }
}
