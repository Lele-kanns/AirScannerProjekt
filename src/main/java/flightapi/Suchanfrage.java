package flightapi;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Filter für eine Flugsuche. Alle Methoden geben die Anfrage selbst zurück, du kannst sie also
 * aneinanderhängen:
 *
 * <pre>
 * Suchanfrage anfrage = new Suchanfrage("FRA", "JFK", LocalDate.of(2027, 3, 10))
 *         .rueckflug(LocalDate.of(2027, 3, 17))
 *         .nurDirektfluege()
 *         .sortierung(Suchanfrage.Sortierung.GUENSTIGSTE)
 *         .waehrung("EUR");
 * </pre>
 *
 * Nicht gesetzte Filter schickt die Klasse nicht mit; dann gelten die Standardwerte des Servers.
 */
public class Suchanfrage {

    /** Reiseklasse. */
    public enum Klasse {
        ECONOMY("economy"), PREMIUM_ECONOMY("premium_economy"), BUSINESS("business"), FIRST("first");

        final String wert;

        Klasse(String wert) {
            this.wert = wert;
        }
    }

    /** Reihenfolge der Ergebnisse. */
    public enum Sortierung {
        /** Googles eigene Reihenfolge („Beste Flüge“). */
        BESTE("best"),
        GUENSTIGSTE("cheapest"),
        KUERZESTE("duration"),
        ABFLUGZEIT("departure_time"),
        ANKUNFTSZEIT("arrival_time"),
        WENIGSTE_EMISSIONEN("emissions");

        final String wert;

        Sortierung(String wert) {
            this.wert = wert;
        }
    }

    /** Flugallianz. */
    public enum Allianz { ONEWORLD, SKYTEAM, STAR_ALLIANCE }

    private final List<String> von = new ArrayList<>();
    private final List<String> nach = new ArrayList<>();
    private LocalDate hinflug;
    private LocalDate rueckflug;
    private int erwachsene = 1;
    private int kinder;
    private int babysMitSitz;
    private int babysAufSchoss;
    private Klasse klasse;
    private Integer maxUmstiege;
    private final List<String> airlines = new ArrayList<>();
    private final List<String> ohneAirlines = new ArrayList<>();
    private final List<Allianz> allianzen = new ArrayList<>();
    private int[] abflugStunden;
    private int[] ankunftStunden;
    private int[] rueckAbflugStunden;
    private int[] rueckAnkunftStunden;
    private final List<String> umstiegsFlughaefen = new ArrayList<>();
    private Integer minUmstiegMinuten;
    private Integer maxUmstiegMinuten;
    private Integer maxDauerMinuten;
    private Integer maxPreis;
    private boolean wenigerEmissionen;
    private Sortierung sortierung;
    private String waehrung;
    private String land;
    private String sprache;
    private Integer limit;
    private Integer offset;

    /** Leere Anfrage; setze mindestens {@link #von}, {@link #nach} und {@link #hinflug}. */
    public Suchanfrage() {
    }

    /**
     * @param von     Abflughafen oder Stadtcode, z. B. {@code FRA} oder {@code NYC}
     * @param nach    Zielflughafen oder Stadtcode
     * @param hinflug Datum des Hinflugs
     */
    public Suchanfrage(String von, String nach, LocalDate hinflug) {
        von(von);
        nach(nach);
        hinflug(hinflug);
    }

    /** Abflughäfen (IATA, Stadtcode wie {@code NYC} oder ICAO); mehrere sind erlaubt (höchstens 7). */
    public Suchanfrage von(String... codes) {
        von.addAll(Arrays.asList(codes));
        return this;
    }

    /** Zielflughäfen (IATA, Stadtcode wie {@code NYC} oder ICAO); mehrere sind erlaubt (höchstens 7). */
    public Suchanfrage nach(String... codes) {
        nach.addAll(Arrays.asList(codes));
        return this;
    }

    public Suchanfrage hinflug(LocalDate datum) {
        this.hinflug = datum;
        return this;
    }

    /** Mit Rückflugdatum wird es eine Rundreise; die Suche liefert dann die Hinflüge. */
    public Suchanfrage rueckflug(LocalDate datum) {
        this.rueckflug = datum;
        return this;
    }

    /** Anzahl Erwachsene (Standard 1); höchstens 9 Personen insgesamt. */
    public Suchanfrage erwachsene(int anzahl) {
        this.erwachsene = anzahl;
        return this;
    }

    public Suchanfrage kinder(int anzahl) {
        this.kinder = anzahl;
        return this;
    }

    public Suchanfrage babysMitSitz(int anzahl) {
        this.babysMitSitz = anzahl;
        return this;
    }

    public Suchanfrage babysAufSchoss(int anzahl) {
        this.babysAufSchoss = anzahl;
        return this;
    }

    public Suchanfrage klasse(Klasse klasse) {
        this.klasse = klasse;
        return this;
    }

    /** Höchstens so viele Umstiege (0, 1 oder 2). */
    public Suchanfrage maxUmstiege(int anzahl) {
        this.maxUmstiege = anzahl;
        return this;
    }

    public Suchanfrage nurDirektfluege() {
        return maxUmstiege(0);
    }

    /** Nur Verbindungen, bei denen mindestens ein Flug von einer dieser Airlines ist, z. B. {@code "LH", "LX"}. */
    public Suchanfrage airlines(String... codes) {
        airlines.addAll(Arrays.asList(codes));
        return this;
    }

    /** Verbindungen mit einer dieser Airlines ausschließen. */
    public Suchanfrage ohneAirlines(String... codes) {
        ohneAirlines.addAll(Arrays.asList(codes));
        return this;
    }

    public Suchanfrage allianzen(Allianz... welche) {
        allianzen.addAll(Arrays.asList(welche));
        return this;
    }

    /** Abflug (Ortszeit) zwischen diesen vollen Stunden, inklusive: {@code 6, 20} behält 20:59. */
    public Suchanfrage abflugZwischen(int vonStunde, int bisStunde) {
        this.abflugStunden = new int[] {vonStunde, bisStunde};
        return this;
    }

    /** Ankunft (Ortszeit) zwischen diesen vollen Stunden, inklusive. */
    public Suchanfrage ankunftZwischen(int vonStunde, int bisStunde) {
        this.ankunftStunden = new int[] {vonStunde, bisStunde};
        return this;
    }

    /** Abflugzeit des Rückflugs; wirkt nur bei {@link FlightApi#rueckfluege}. */
    public Suchanfrage rueckflugAbflugZwischen(int vonStunde, int bisStunde) {
        this.rueckAbflugStunden = new int[] {vonStunde, bisStunde};
        return this;
    }

    /** Ankunftszeit des Rückflugs; wirkt nur bei {@link FlightApi#rueckfluege}. */
    public Suchanfrage rueckflugAnkunftZwischen(int vonStunde, int bisStunde) {
        this.rueckAnkunftStunden = new int[] {vonStunde, bisStunde};
        return this;
    }

    /** Nur Umstiege an diesen Flughäfen. */
    public Suchanfrage umstiegIn(String... codes) {
        umstiegsFlughaefen.addAll(Arrays.asList(codes));
        return this;
    }

    public Suchanfrage umstiegsdauer(Integer minMinuten, Integer maxMinuten) {
        this.minUmstiegMinuten = minMinuten;
        this.maxUmstiegMinuten = maxMinuten;
        return this;
    }

    public Suchanfrage maxDauerMinuten(int minuten) {
        this.maxDauerMinuten = minuten;
        return this;
    }

    /** Höchstpreis für alle Reisenden zusammen, in ganzen Einheiten der Währung. */
    public Suchanfrage maxPreis(int preis) {
        this.maxPreis = preis;
        return this;
    }

    /** Nur Flüge mit unterdurchschnittlichem CO₂-Ausstoß. */
    public Suchanfrage wenigerEmissionen() {
        this.wenigerEmissionen = true;
        return this;
    }

    public Suchanfrage sortierung(Sortierung sortierung) {
        this.sortierung = sortierung;
        return this;
    }

    /** Währung, z. B. {@code EUR}. */
    public Suchanfrage waehrung(String code) {
        this.waehrung = code;
        return this;
    }

    /** Land für Google, z. B. {@code DE}. */
    public Suchanfrage land(String code) {
        this.land = code;
        return this;
    }

    /** Sprache für Google, z. B. {@code de}. */
    public Suchanfrage sprache(String code) {
        this.sprache = code;
        return this;
    }

    /** Höchstens so viele Verbindungen zurückgeben (1–250, Standard 50). */
    public Suchanfrage limit(int anzahl) {
        this.limit = anzahl;
        return this;
    }

    /** So viele Verbindungen überspringen (zum Blättern). */
    public Suchanfrage offset(int anzahl) {
        this.offset = anzahl;
        return this;
    }

    // ---- JSON für den Server ------------------------------------------------------------

    /** Anfrage für {@code /v1/flights/search}. */
    ObjectNode alsSucheJson() {
        if (hinflug == null) {
            throw new IllegalStateException("Hinflugdatum fehlt: hinflug(...) setzen");
        }
        ObjectNode json = gemeinsameFilter();
        json.put("departure_date", hinflug.toString());
        if (rueckflug != null) {
            json.put("return_date", rueckflug.toString());
        }
        if (rueckAbflugStunden != null || rueckAnkunftStunden != null) {
            json.set("return_times", zeitfilter(rueckAbflugStunden, rueckAnkunftStunden));
        }
        if (sortierung != null) {
            json.put("sort_by", sortierung.wert);
        }
        if (limit != null) {
            json.put("limit", limit);
        }
        if (offset != null) {
            json.put("offset", offset);
        }
        return json;
    }

    /** Anfrage für {@code /v1/flights/returns}. */
    ObjectNode alsRueckflugJson(String selectionToken) {
        if (rueckflug == null) {
            throw new IllegalStateException("Rückflugdatum fehlt: rueckflug(...) setzen");
        }
        ObjectNode json = alsSucheJson();
        json.put("outbound", selectionToken);
        return json;
    }

    /** Anfrage für {@code /v1/flights/dates}. */
    ObjectNode alsDatumsJson(LocalDate ab, LocalDate bis, Integer reisedauerTage, DayOfWeek... wochentage) {
        ObjectNode json = gemeinsameFilter();
        json.put("start_date", ab.toString());
        json.put("end_date", bis.toString());
        if (reisedauerTage != null) {
            json.put("trip_duration_days", reisedauerTage);
        }
        if (wochentage != null && wochentage.length > 0) {
            ArrayNode tage = json.putArray("weekdays");
            for (DayOfWeek tag : wochentage) {
                tage.add(tag.getValue() - 1); // 0 = Montag ... 6 = Sonntag
            }
        }
        return json;
    }

    private ObjectNode gemeinsameFilter() {
        if (von.isEmpty() || nach.isEmpty()) {
            throw new IllegalStateException("Abflug- und Zielflughafen fehlen: von(...) und nach(...) setzen");
        }
        ObjectNode json = Json.MAPPER.createObjectNode();
        liste(json, "origin", von);
        liste(json, "destination", nach);

        ObjectNode personen = json.putObject("passengers");
        personen.put("adults", erwachsene);
        personen.put("children", kinder);
        personen.put("infants_in_seat", babysMitSitz);
        personen.put("infants_on_lap", babysAufSchoss);

        if (klasse != null) {
            json.put("cabin", klasse.wert);
        }
        if (maxUmstiege != null) {
            json.put("max_stops", maxUmstiege);
        }
        if (!airlines.isEmpty() || !ohneAirlines.isEmpty()) {
            ObjectNode filter = json.putObject("airlines");
            liste(filter, "include", airlines);
            liste(filter, "exclude", ohneAirlines);
        }
        if (!allianzen.isEmpty()) {
            ArrayNode include = json.putObject("alliances").putArray("include");
            allianzen.forEach(a -> include.add(a.name()));
        }
        if (abflugStunden != null || ankunftStunden != null) {
            json.set("outbound_times", zeitfilter(abflugStunden, ankunftStunden));
        }
        if (!umstiegsFlughaefen.isEmpty() || minUmstiegMinuten != null || maxUmstiegMinuten != null) {
            ObjectNode umstieg = json.putObject("layover");
            liste(umstieg, "airports", umstiegsFlughaefen);
            if (minUmstiegMinuten != null) {
                umstieg.put("min_minutes", minUmstiegMinuten);
            }
            if (maxUmstiegMinuten != null) {
                umstieg.put("max_minutes", maxUmstiegMinuten);
            }
        }
        if (maxDauerMinuten != null) {
            json.put("max_duration_minutes", maxDauerMinuten);
        }
        if (maxPreis != null) {
            json.put("max_price", maxPreis);
        }
        if (wenigerEmissionen) {
            json.put("less_emissions", true);
        }
        if (waehrung != null || land != null || sprache != null) {
            ObjectNode locale = json.putObject("locale");
            if (waehrung != null) {
                locale.put("currency", waehrung);
            }
            if (land != null) {
                locale.put("country", land);
            }
            if (sprache != null) {
                locale.put("language", sprache);
            }
        }
        return json;
    }

    private static ObjectNode zeitfilter(int[] abflug, int[] ankunft) {
        ObjectNode filter = Json.MAPPER.createObjectNode();
        if (abflug != null) {
            filter.putObject("departure").put("earliest", abflug[0]).put("latest", abflug[1]);
        }
        if (ankunft != null) {
            filter.putObject("arrival").put("earliest", ankunft[0]).put("latest", ankunft[1]);
        }
        return filter;
    }

    private static void liste(ObjectNode json, String feld, List<String> werte) {
        if (!werte.isEmpty()) {
            ArrayNode array = json.putArray(feld);
            werte.forEach(w -> array.add(w.trim().toUpperCase()));
        }
    }
}
