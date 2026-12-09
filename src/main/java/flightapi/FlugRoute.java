package flightapi;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Planmäßige Route zu einem Rufzeichen, von adsbdb.com.
 *
 * <p>Hinweis: Die Route gehört zum Rufzeichen, nicht zum einzelnen Flug. Sie stimmt meistens,
 * aber nicht immer (z. B. bei Sonderflügen).
 *
 * @param rufzeichen  z. B. {@code DLH400}
 * @param airline     Name der Airline (kann null sein)
 * @param airlineIata IATA-Code der Airline (kann null sein)
 * @param start       Startflughafen (kann null sein)
 * @param ziel        Zielflughafen (kann null sein)
 * @param roh         das vollständige JSON
 */
public record FlugRoute(
        String rufzeichen,
        String airline,
        String airlineIata,
        Flughafen start,
        Flughafen ziel,
        JsonNode roh) {

    static FlugRoute aus(JsonNode n) {
        JsonNode airline = n.get("airline");
        return new FlugRoute(
                Json.text(n, "callsign"),
                Json.text(airline, "name"),
                Json.text(airline, "iata"),
                Flughafen.ausAdsbdb(n.get("origin")),
                Flughafen.ausAdsbdb(n.get("destination")),
                n);
    }

    @Override
    public String toString() {
        return rufzeichen + " (" + airline + "): "
                + (start != null ? start.iata() + " " + start.stadt() : "?") + " → "
                + (ziel != null ? ziel.iata() + " " + ziel.stadt() : "?");
    }
}
