package flightapi;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDateTime;

/**
 * Ein einzelner Flug innerhalb einer Verbindung (bei Direktflügen gibt es genau einen).
 *
 * @param airline       IATA-Code der Airline, z. B. {@code LH}
 * @param airlineName   Name der Airline (kann null sein)
 * @param flugnummer    Flugnummer ohne Airline-Code, z. B. {@code 400}
 * @param von           IATA-Code des Abflughafens
 * @param abflug        Abflug in Ortszeit des Abflughafens
 * @param nach          IATA-Code des Zielflughafens
 * @param ankunft       Ankunft in Ortszeit des Zielflughafens
 * @param dauerMinuten  Flugdauer in Minuten (kann null sein)
 * @param flugzeug      Flugzeugtyp, z. B. {@code Airbus A350} (kann null sein)
 * @param klasse        Kabine, z. B. {@code economy} (kann null sein)
 */
public record Teilstrecke(
        String airline,
        String airlineName,
        String flugnummer,
        String von,
        LocalDateTime abflug,
        String nach,
        LocalDateTime ankunft,
        Integer dauerMinuten,
        String flugzeug,
        String klasse) {

    static Teilstrecke aus(JsonNode n) {
        JsonNode ab = n.path("departure");
        JsonNode an = n.path("arrival");
        return new Teilstrecke(
                Json.text(n, "carrier"),
                Json.text(n, "carrier_name"),
                Json.text(n, "flight_number"),
                Json.text(ab, "airport"),
                Json.zeit(ab, "local_datetime"),
                Json.text(an, "airport"),
                Json.zeit(an, "local_datetime"),
                Json.ganzzahl(n, "duration_minutes"),
                Json.text(n, "aircraft"),
                Json.text(n, "cabin"));
    }

    /** Flugnummer mit Airline-Code, z. B. {@code LH400}. */
    public String flug() {
        return airline + flugnummer;
    }

    @Override
    public String toString() {
        return flug() + " " + von + " " + abflug + " → " + nach + " " + ankunft
                + (flugzeug != null ? " (" + flugzeug + ")" : "");
    }
}
