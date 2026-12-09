package flightapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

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

    static Integer ganzzahl(JsonNode node, String feld) {
        JsonNode wert = node == null ? null : node.get(feld);
        return fehlt(wert) || !wert.isNumber() ? null : wert.intValue();
    }

    static Double zahl(JsonNode node, String feld) {
        JsonNode wert = node == null ? null : node.get(feld);
        return fehlt(wert) || !wert.isNumber() ? null : wert.doubleValue();
    }

    static boolean wahr(JsonNode node, String feld) {
        JsonNode wert = node == null ? null : node.get(feld);
        return !fehlt(wert) && wert.asBoolean();
    }

    static LocalDate datum(JsonNode node, String feld) {
        String wert = text(node, feld);
        return wert == null ? null : LocalDate.parse(wert);
    }

    /** Ortszeit wie {@code 2026-10-25T09:45:00}. */
    static LocalDateTime zeit(JsonNode node, String feld) {
        String wert = text(node, feld);
        return wert == null ? null : LocalDateTime.parse(wert);
    }

    static List<String> texte(JsonNode node, String feld) {
        List<String> liste = new ArrayList<>();
        JsonNode array = node == null ? null : node.get(feld);
        if (array != null && array.isArray()) {
            array.forEach(eintrag -> liste.add(eintrag.asText()));
        }
        return List.copyOf(liste);
    }

    /** Element {@code index} eines JSON-Arrays, null wenn es fehlt. */
    static JsonNode element(JsonNode array, int index) {
        JsonNode wert = array.get(index);
        return fehlt(wert) ? null : wert;
    }
}
