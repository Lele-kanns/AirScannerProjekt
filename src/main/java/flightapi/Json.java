package flightapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Kleine Helfer, um Werte aus JSON zu lesen. Fehlende Werte und {@code null} werden zu Java-{@code null}. */
final class Json {

    static final ObjectMapper MAPPER = new ObjectMapper();

    private Json() {
    }

    static JsonNode parse(String text) {
        try {
            return MAPPER.readTree(text);
        } catch (Exception e) {
            throw new FlightApiException("Antwort ist kein gültiges JSON: " + e.getMessage(), e);
        }
    }

    static boolean fehlt(JsonNode node) {
        return node == null || node.isNull() || node.isMissingNode();
    }

    static String text(JsonNode node, String feld) {
        JsonNode wert = node == null ? null : node.get(feld);
        return fehlt(wert) ? null : wert.asText();
    }

    static Double zahl(JsonNode node, String feld) {
        JsonNode wert = node == null ? null : node.get(feld);
        return fehlt(wert) || !wert.isNumber() ? null : wert.doubleValue();
    }

    /** Element {@code index} eines JSON-Arrays, null wenn es fehlt. */
    static JsonNode element(JsonNode array, int index) {
        JsonNode wert = array.get(index);
        return fehlt(wert) ? null : wert;
    }
}
