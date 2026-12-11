package flightapi;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

/**
 * Ausgedachter Flugverkehr zwischen echten Flughäfen, ganz ohne Internet. Für Vorführungen, zum
 * Testen und wenn OpenSky nicht erreichbar ist (Proxy, Tageslimit). Die Flugzeuge bewegen sich:
 * jeder Aufruf von {@link #flugzeuge(Instant)} liefert die Positionen zu diesem Zeitpunkt.
 *
 * <p>Alle Rufzeichen beginnen mit {@code DEMO}-typischen Airline-Codes, die Werte sind aber
 * erfunden. Typ und Route liefern {@link #info(String)} und {@link #route(String)}.
 */
public final class DemoVerkehr {

    /** Flughafen mit Koordinaten (IATA, ICAO, Name, Stadt, Land, Breite, Länge). */
    private static final Object[][] FLUGHAEFEN = {
        {"FRA", "EDDF", "Frankfurt am Main Airport", "Frankfurt", "Germany", 50.0333, 8.5706},
        {"MUC", "EDDM", "Munich Airport", "Munich", "Germany", 48.3538, 11.7861},
        {"BER", "EDDB", "Berlin Brandenburg Airport", "Berlin", "Germany", 52.3667, 13.5033},
        {"HAM", "EDDH", "Hamburg Airport", "Hamburg", "Germany", 53.6304, 9.9882},
        {"DUS", "EDDL", "Düsseldorf Airport", "Düsseldorf", "Germany", 51.2895, 6.7668},
        {"LHR", "EGLL", "London Heathrow Airport", "London", "United Kingdom", 51.4700, -0.4543},
        {"CDG", "LFPG", "Paris Charles de Gaulle Airport", "Paris", "France", 49.0097, 2.5479},
        {"AMS", "EHAM", "Amsterdam Airport Schiphol", "Amsterdam", "Netherlands", 52.3105, 4.7683},
        {"MAD", "LEMD", "Adolfo Suárez Madrid–Barajas Airport", "Madrid", "Spain", 40.4983, -3.5676},
        {"FCO", "LIRF", "Rome Fiumicino Airport", "Rome", "Italy", 41.8003, 12.2389},
        {"IST", "LTFM", "Istanbul Airport", "Istanbul", "Turkey", 41.2753, 28.7519},
        {"ZRH", "LSZH", "Zurich Airport", "Zurich", "Switzerland", 47.4582, 8.5555},
        {"VIE", "LOWW", "Vienna International Airport", "Vienna", "Austria", 48.1103, 16.5697},
        {"CPH", "EKCH", "Copenhagen Airport", "Copenhagen", "Denmark", 55.6180, 12.6508},
        {"OSL", "ENGM", "Oslo Gardermoen Airport", "Oslo", "Norway", 60.1976, 11.1004},
        {"LIS", "LPPT", "Lisbon Airport", "Lisbon", "Portugal", 38.7742, -9.1342},
        {"ATH", "LGAV", "Athens International Airport", "Athens", "Greece", 37.9364, 23.9445},
        {"PMI", "LEPA", "Palma de Mallorca Airport", "Palma", "Spain", 39.5517, 2.7388},
        {"JFK", "KJFK", "John F. Kennedy International Airport", "New York", "United States", 40.6413, -73.7781},
        {"ORD", "KORD", "Chicago O'Hare International Airport", "Chicago", "United States", 41.9742, -87.9073},
        {"LAX", "KLAX", "Los Angeles International Airport", "Los Angeles", "United States", 33.9416, -118.4085},
        {"ATL", "KATL", "Hartsfield–Jackson Atlanta International Airport", "Atlanta", "United States", 33.6407, -84.4277},
        {"SFO", "KSFO", "San Francisco International Airport", "San Francisco", "United States", 37.6213, -122.3790},
        {"YYZ", "CYYZ", "Toronto Pearson International Airport", "Toronto", "Canada", 43.6777, -79.6248},
        {"MEX", "MMMX", "Mexico City International Airport", "Mexico City", "Mexico", 19.4361, -99.0719},
        {"GRU", "SBGR", "São Paulo/Guarulhos International Airport", "São Paulo", "Brazil", -23.4356, -46.4731},
        {"EZE", "SAEZ", "Ministro Pistarini International Airport", "Buenos Aires", "Argentina", -34.8222, -58.5358},
        {"BOG", "SKBO", "El Dorado International Airport", "Bogotá", "Colombia", 4.7016, -74.1469},
        {"DXB", "OMDB", "Dubai International Airport", "Dubai", "United Arab Emirates", 25.2532, 55.3657},
        {"DOH", "OTHH", "Hamad International Airport", "Doha", "Qatar", 25.2731, 51.6081},
        {"JNB", "FAOR", "O. R. Tambo International Airport", "Johannesburg", "South Africa", -26.1367, 28.2411},
        {"CAI", "HECA", "Cairo International Airport", "Cairo", "Egypt", 30.1219, 31.4056},
        {"NBO", "HKJK", "Jomo Kenyatta International Airport", "Nairobi", "Kenya", -1.3192, 36.9278},
        {"DEL", "VIDP", "Indira Gandhi International Airport", "Delhi", "India", 28.5562, 77.1000},
        {"BKK", "VTBS", "Suvarnabhumi Airport", "Bangkok", "Thailand", 13.6900, 100.7501},
        {"SIN", "WSSS", "Singapore Changi Airport", "Singapore", "Singapore", 1.3644, 103.9915},
        {"HKG", "VHHH", "Hong Kong International Airport", "Hong Kong", "Hong Kong", 22.3080, 113.9185},
        {"PEK", "ZBAA", "Beijing Capital International Airport", "Beijing", "China", 40.0799, 116.6031},
        {"PVG", "ZSPD", "Shanghai Pudong International Airport", "Shanghai", "China", 31.1443, 121.8083},
        {"HND", "RJTT", "Tokyo Haneda Airport", "Tokyo", "Japan", 35.5494, 139.7798},
        {"ICN", "RKSI", "Incheon International Airport", "Seoul", "South Korea", 37.4602, 126.4407},
        {"SYD", "YSSY", "Sydney Kingsford Smith Airport", "Sydney", "Australia", -33.9399, 151.1753},
        {"MEL", "YMML", "Melbourne Airport", "Melbourne", "Australia", -37.6690, 144.8410},
        {"AKL", "NZAA", "Auckland Airport", "Auckland", "New Zealand", -37.0082, 174.7850},
    };

    /** Airline-Code, Name, Land, Flugzeugtypen. */
    private static final String[][] AIRLINES = {
        {"DLH", "Lufthansa", "Germany", "A320 214|A321 231|A350 941|B748"},
        {"EWG", "Eurowings", "Germany", "A320 214|A319 132"},
        {"CFG", "Condor", "Germany", "A321 271NX|A330 941"},
        {"BAW", "British Airways", "United Kingdom", "A320 232|B772|B789"},
        {"AFR", "Air France", "France", "A320 214|B77W|A359"},
        {"KLM", "KLM Royal Dutch Airlines", "Netherlands", "B738|B789|E190"},
        {"RYR", "Ryanair", "Ireland", "B738|B38M"},
        {"EZY", "easyJet", "United Kingdom", "A319 111|A320 214|A20N"},
        {"THY", "Turkish Airlines", "Turkey", "A321 231|B77W|A359"},
        {"UAE", "Emirates", "United Arab Emirates", "A388|B77W"},
        {"QTR", "Qatar Airways", "Qatar", "A359|B77W|B789"},
        {"DAL", "Delta Air Lines", "United States", "A321 211|B739|A359"},
        {"UAL", "United Airlines", "United States", "B738|B789|B772"},
        {"AAL", "American Airlines", "United States", "A321 231|B738|B77W"},
        {"SIA", "Singapore Airlines", "Singapore", "A359|A388|B78X"},
        {"CPA", "Cathay Pacific", "Hong Kong", "A359|B77W"},
        {"ANA", "All Nippon Airways", "Japan", "B788|B77W"},
        {"QFA", "Qantas", "Australia", "A332|B789|A388"},
        {"LAN", "LATAM Airlines", "Chile", "A320 214|B789"},
        {"SWR", "Swiss International Air Lines", "Switzerland", "A220 300|A333"},
    };

    private static final Map<String, String> HERSTELLER = Map.of(
            "A", "Airbus", "B", "Boeing", "E", "Embraer");

    private record Flug(String icao24, String rufzeichen, String airline, String land, String typ,
            int start, int ziel, double phase, double dauerStunden, String squawk, int kategorie) {
    }

    private final List<Flug> fluege = new ArrayList<>();
    private final Map<String, Flug> nachRufzeichen = new HashMap<>();
    private final Map<String, Flug> nachIcao = new HashMap<>();

    /** Demo mit etwa {@code anzahl} Flügen (feste Zufallszahlen: jedes Mal derselbe Verkehr). */
    public DemoVerkehr(int anzahl) {
        Random zufall = new Random(42);
        for (int i = 0; i < anzahl; i++) {
            String[] airline = AIRLINES[zufall.nextInt(AIRLINES.length)];
            int start = zufall.nextInt(FLUGHAEFEN.length);
            int ziel;
            do {
                ziel = zufall.nextInt(FLUGHAEFEN.length);
            } while (ziel == start);
            double km = Geo.entfernungKm(breite(start), laenge(start), breite(ziel), laenge(ziel));
            String[] typen = airline[3].split("\\|");
            String typ = typen[zufall.nextInt(typen.length)];
            String rufzeichen = airline[0] + (100 + zufall.nextInt(8900));
            String icao24 = String.format("%06x", 0x300000 + zufall.nextInt(0x4fffff));
            // Squawks sind vier Oktalziffern (0-7); ein Flug hat einen Notfall
            String squawk = i == 7 ? "7700" : String.format("%04o", 512 + zufall.nextInt(3000));
            int kategorie = typ.startsWith("A38") || typ.startsWith("B77") || typ.startsWith("B74") || typ.startsWith("A35")
                    || typ.startsWith("B78") || typ.startsWith("A33") ? 6 : 4;
            Flug flug = new Flug(icao24, rufzeichen, airline[1], airline[2], typ, start, ziel,
                    zufall.nextDouble(), Math.max(0.8, km / 820 + 0.5), squawk, kategorie);
            if (nachRufzeichen.containsKey(rufzeichen) || nachIcao.containsKey(icao24)) {
                continue;
            }
            fluege.add(flug);
            nachRufzeichen.put(rufzeichen, flug);
            nachIcao.put(icao24, flug);
        }
    }

    /** Alle Demo-Flugzeuge zum Zeitpunkt {@code jetzt}. */
    public List<LiveFlugzeug> flugzeuge(Instant jetzt) {
        double stunden = jetzt.toEpochMilli() / 3_600_000.0;
        List<LiveFlugzeug> liste = new ArrayList<>(fluege.size());
        for (Flug f : fluege) {
            // Zyklus: Flug + 1 Stunde Bodenzeit, dann geht es von vorn los
            double zyklus = f.dauerStunden + 1.0;
            double t = ((stunden / zyklus + f.phase) % 1.0) * zyklus;
            boolean amBoden = t > f.dauerStunden;
            double anteil = amBoden ? 1 : t / f.dauerStunden;
            double[] pos = Geo.zwischen(breite(f.start), laenge(f.start), breite(f.ziel), laenge(f.ziel), anteil);
            double[] weiter = Geo.zwischen(breite(f.start), laenge(f.start), breite(f.ziel), laenge(f.ziel),
                    Math.min(1, anteil + 0.001));
            double kurs = anteil >= 1 ? 0 : Geo.kurs(pos[0], pos[1], weiter[0], weiter[1]);
            // Höhe: Steigflug in den ersten 30 Minuten, Sinkflug in den letzten 30, dazwischen Reiseflug
            double reise = 10_000 + (f.icao24.hashCode() & 7) * 300;
            double vonStart = t;
            double bisZiel = f.dauerStunden - t;
            double hoehe = amBoden ? 0 : reise * Math.min(1, Math.min(vonStart, bisZiel) / 0.5);
            double steigrate = amBoden ? 0 : vonStart < 0.5 ? reise / 1800 : bisZiel < 0.5 ? -reise / 1800 : 0;
            double kmh = amBoden ? 0 : 280 + 600 * Math.min(1, hoehe / reise);
            liste.add(new LiveFlugzeug(f.icao24, f.rufzeichen, f.land, pos[0], pos[1], hoehe, hoehe + 120,
                    amBoden, kmh, kurs, steigrate, f.squawk, f.kategorie, jetzt, jetzt, false, 0));
        }
        return liste;
    }

    /** Erfundene Stammdaten zu einem Demo-Flugzeug (ICAO-24-Adresse). */
    public Optional<FlugzeugInfo> info(String icao24) {
        Flug f = nachIcao.get(icao24);
        if (f == null) {
            return Optional.empty();
        }
        String hersteller = HERSTELLER.getOrDefault(f.typ.substring(0, 1), "?");
        String kennzeichen = "D-" + f.icao24.substring(2).toUpperCase();
        return Optional.of(new FlugzeugInfo(f.typ, f.typ.split(" ")[0], hersteller, kennzeichen, f.airline, f.land,
                null, null));
    }

    /** Route eines Demo-Flugs zum Rufzeichen. */
    public Optional<FlugRoute> route(String rufzeichen) {
        Flug f = rufzeichen == null ? null : nachRufzeichen.get(rufzeichen);
        if (f == null) {
            return Optional.empty();
        }
        return Optional.of(new FlugRoute(f.rufzeichen, f.airline, null, flughafen(f.start), flughafen(f.ziel), null));
    }

    /** Anzahl Demo-Flüge. */
    public int anzahl() {
        return fluege.size();
    }

    private static Flughafen flughafen(int i) {
        Object[] a = FLUGHAEFEN[i];
        return new Flughafen((String) a[0], (String) a[1], (String) a[2], (String) a[3], (String) a[4],
                (Double) a[5], (Double) a[6]);
    }

    private static double breite(int i) {
        return (Double) FLUGHAEFEN[i][5];
    }

    private static double laenge(int i) {
        return (Double) FLUGHAEFEN[i][6];
    }

    /** Wie lange ein Demo-Flug dauert (für Tests). */
    Duration dauer(String rufzeichen) {
        return Duration.ofMinutes((long) (nachRufzeichen.get(rufzeichen).dauerStunden * 60));
    }
}
