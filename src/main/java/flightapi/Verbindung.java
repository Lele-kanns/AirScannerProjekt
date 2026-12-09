package flightapi;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Eine gefundene Flugverbindung (eine Zeile der Google-Flights-Ergebnisliste).
 *
 * @param id             stabile Kennung der Verbindung
 * @param preis          Gesamtpreis für alle Reisenden, null wenn Google keinen Preis zeigt
 * @param waehrung       Währung des Preises, z. B. {@code EUR} (kann null sein)
 * @param preisArt       {@code one_way}, {@code round_trip_from} (Hinflug-Liste einer Rundreise)
 *                       oder {@code round_trip_total} (Rückflug-Liste)
 * @param dauerMinuten   Gesamtdauer in Minuten (kann null sein)
 * @param umstiege       Anzahl der Umstiege, 0 = Direktflug
 * @param airlines       Airline-Codes aller Teilstrecken
 * @param teilstrecken   die einzelnen Flüge
 * @param buchungsUrl    Link zur Buchungsseite bei Google Flights (kann null sein)
 * @param selectionToken bei Rundreisen: Kennung dieses Hinflugs für
 *                       {@link FlightApi#rueckfluege(Suchanfrage, Verbindung)} (sonst null)
 * @param roh            das vollständige JSON dieser Verbindung, falls du weitere Felder brauchst
 */
public record Verbindung(
        String id,
        Double preis,
        String waehrung,
        String preisArt,
        Integer dauerMinuten,
        int umstiege,
        List<String> airlines,
        List<Teilstrecke> teilstrecken,
        String buchungsUrl,
        String selectionToken,
        JsonNode roh) {

    static Verbindung aus(JsonNode n) {
        JsonNode preisNode = n.get("price");
        Double preis = null;
        String waehrung = null;
        if (!Json.fehlt(preisNode)) {
            preis = Json.zahl(preisNode, "exact");
            if (preis == null) {
                preis = Json.zahl(preisNode, "amount");
            }
            waehrung = Json.text(preisNode, "currency");
        }
        List<Teilstrecke> strecken = new ArrayList<>();
        n.path("legs").forEach(leg -> strecken.add(Teilstrecke.aus(leg)));
        Integer umstiege = Json.ganzzahl(n, "stops");
        return new Verbindung(
                Json.text(n, "id"),
                preis,
                waehrung,
                Json.text(n, "price_basis"),
                Json.ganzzahl(n, "duration_minutes"),
                umstiege != null ? umstiege : Math.max(0, strecken.size() - 1),
                Json.texte(n, "carriers"),
                List.copyOf(strecken),
                Json.text(n, "booking_url"),
                Json.text(n, "selection_token"),
                n);
    }

    /** Abflug des ersten Flugs (Ortszeit), null ohne Teilstrecken. */
    public LocalDateTime abflug() {
        return teilstrecken.isEmpty() ? null : teilstrecken.get(0).abflug();
    }

    /** Ankunft des letzten Flugs (Ortszeit), null ohne Teilstrecken. */
    public LocalDateTime ankunft() {
        return teilstrecken.isEmpty() ? null : teilstrecken.get(teilstrecken.size() - 1).ankunft();
    }

    /** true bei einem Direktflug. */
    public boolean direkt() {
        return umstiege == 0;
    }

    /** Dauer als Text, z. B. {@code 8 h 35 min}. */
    public String dauerText() {
        return dauerMinuten == null ? "?" : dauerMinuten / 60 + " h " + dauerMinuten % 60 + " min";
    }

    @Override
    public String toString() {
        String preisText = preis == null ? "kein Preis" : String.format("%.2f %s", preis, waehrung);
        String route = teilstrecken.isEmpty() ? "?"
                : teilstrecken.get(0).von() + " → " + teilstrecken.get(teilstrecken.size() - 1).nach();
        return String.format("%s  %s  %s–%s  %s  %s  %s",
                preisText, route, abflug(), ankunft(), dauerText(),
                umstiege == 0 ? "direkt" : umstiege + " Umstieg(e)", String.join(",", airlines));
    }
}
