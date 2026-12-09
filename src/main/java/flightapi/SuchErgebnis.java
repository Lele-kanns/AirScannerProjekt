package flightapi;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;

/**
 * Ergebnis einer Flugsuche.
 *
 * @param verbindungen     die gefundenen Verbindungen (in der gewünschten Sortierung)
 * @param gesamt           Anzahl aller passenden Verbindungen (vor limit/offset)
 * @param googleFlightsUrl diese Suche als Link zu Google Flights (kann null sein)
 * @param warnungen        Hinweise des Servers, z. B. ignorierte Filter (leer, wenn alles passt)
 * @param roh              die vollständige JSON-Antwort
 */
public record SuchErgebnis(
        List<Verbindung> verbindungen,
        int gesamt,
        String googleFlightsUrl,
        List<String> warnungen,
        JsonNode roh) {

    static SuchErgebnis aus(JsonNode n) {
        List<Verbindung> liste = new ArrayList<>();
        n.path("itineraries").forEach(it -> liste.add(Verbindung.aus(it)));
        List<String> warnungen = new ArrayList<>();
        n.path("warnings").forEach(w -> warnungen.add(Json.text(w, "code") + ": " + Json.text(w, "message")));
        Integer gesamt = Json.ganzzahl(n, "total");
        return new SuchErgebnis(
                List.copyOf(liste),
                gesamt != null ? gesamt : liste.size(),
                Json.text(n, "google_flights_url"),
                List.copyOf(warnungen),
                n);
    }

    /** Die günstigste Verbindung mit Preis, null wenn keine einen Preis hat. */
    public Verbindung guenstigste() {
        Verbindung beste = null;
        for (Verbindung v : verbindungen) {
            if (v.preis() != null && (beste == null || v.preis() < beste.preis())) {
                beste = v;
            }
        }
        return beste;
    }
}
