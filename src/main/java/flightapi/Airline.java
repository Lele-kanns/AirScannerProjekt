package flightapi;

/**
 * Eine Fluggesellschaft.
 *
 * @param code IATA-Code, z. B. {@code LH}
 * @param name Name, z. B. {@code Lufthansa}
 */
public record Airline(String code, String name) {

    @Override
    public String toString() {
        return code + " – " + name;
    }
}
