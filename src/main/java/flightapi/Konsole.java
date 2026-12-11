package flightapi;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Konsolenprogramm wie {@code live_flights/flights_now.py} aus dem FlightAPI-Repository, mit
 * denselben Optionen. Starten:
 *
 * <pre>
 *   mvn compile exec:java "-Dexec.mainClass=flightapi.Konsole" "-Dexec.args=--callsign DLH --details"
 * </pre>
 *
 * In IntelliJ: Rechtsklick auf diese Datei → Run, Optionen unter „Program arguments“.
 */
public final class Konsole {

    private static final DateTimeFormatter UHR = DateTimeFormatter.ofPattern("HH:mm:ss");

    private Konsole() {
    }

    public static void main(String[] args) throws InterruptedException {
        Optionen o;
        try {
            o = Optionen.lesen(args);
        } catch (IllegalArgumentException e) {
            System.out.println("Fehler: " + e.getMessage() + "\n");
            System.out.println(Optionen.HILFE);
            return;
        }
        if (o.hilfe) {
            System.out.println(Optionen.HILFE);
            return;
        }
        LiveFlugzeuge live = new LiveFlugzeuge();
        DemoVerkehr demo = o.demo ? new DemoVerkehr(4000) : null;
        boolean ausfuehrlich = o.details || o.anreichern || o.json;
        int limit = o.limit != null ? o.limit : ausfuehrlich ? Integer.MAX_VALUE : 30;

        while (true) {
            try {
                List<LiveFlugzeug> alle = demo != null ? demo.flugzeuge(Instant.now()) : abfragen(live, o);
                if (demo != null && o.box != null) {
                    alle = alle.stream().filter(f -> f.breitengrad() >= o.box[0] && f.laengengrad() >= o.box[1]
                            && f.breitengrad() <= o.box[2] && f.laengengrad() <= o.box[3]).toList();
                } else if (demo != null && !o.welt) {
                    alle = alle.stream().filter(f -> Gebiet.DEUTSCHLAND.enthaelt(f.breitengrad(), f.laengengrad())).toList();
                }
                List<LiveFlugzeug> treffer = o.filter.anwenden(alle);
                if (!ausfuehrlich) {
                    tabelle(treffer, limit, o.filter.wo());
                } else {
                    List<LiveFlugzeug> auswahl = treffer.stream().limit(limit).toList();
                    List<Optional<FlugzeugInfo>> infos = new ArrayList<>();
                    List<Optional<FlugRoute>> routen = new ArrayList<>();
                    if (o.anreichern) {
                        System.err.println("Lade Zusatzdaten für " + auswahl.size() + " Flüge ...");
                        for (LiveFlugzeug f : auswahl) {
                            infos.add(demo != null ? demo.info(f.icao24()) : sicher(() -> live.flugzeugInfo(f)));
                            routen.add(demo != null ? demo.route(f.rufzeichen()) : sicher(() -> live.route(f)));
                            if (demo == null) {
                                Thread.sleep(200); // adsbdb ist ein freier Dienst: nicht drängeln
                            }
                        }
                    }
                    if (o.json) {
                        System.out.println(json(auswahl, infos, routen));
                    } else {
                        details(auswahl, infos, routen, treffer.size(), o.filter.wo());
                    }
                }
            } catch (FlightApiException e) {
                if (e.getHttpStatus() == 429) {
                    System.out.println("Tageslimit von OpenSky erreicht. Später erneut versuchen.");
                    return;
                }
                System.out.println(e.getMessage());
            }
            if (o.watch == null) {
                return;
            }
            Thread.sleep(Math.max(o.watch, 10) * 1000L); // OpenSky aktualisiert sowieso höchstens alle 10 s
        }
    }

    private static List<LiveFlugzeug> abfragen(LiveFlugzeuge live, Optionen o) {
        if (o.box != null) {
            return live.imBereich(o.box[0], o.box[1], o.box[2], o.box[3]);
        }
        return o.welt ? live.weltweit() : live.ueberDeutschland();
    }

    private interface Abfrage<T> {
        Optional<T> holen();
    }

    private static <T> Optional<T> sicher(Abfrage<T> abfrage) {
        try {
            return abfrage.holen();
        } catch (FlightApiException e) {
            return Optional.empty();
        }
    }

    private static void tabelle(List<LiveFlugzeug> fluege, int limit, FlugFilter.Wo wo) {
        System.out.printf("%n%d Flugzeuge %s (%s)%n%n", fluege.size(), wo, LocalTime.now().format(UHR));
        System.out.printf("%-10s %-20s %7s %6s %5s  Position%n", "Rufzeichen", "Land", "Höhe m", "km/h", "Kurs");
        for (LiveFlugzeug f : fluege.stream().limit(limit).toList()) {
            String land = f.herkunftsland() == null ? "" : f.herkunftsland();
            System.out.printf(Locale.ROOT, "%-10s %-20s %7s %6s %5s  %.3f, %.3f%n",
                    f.rufzeichen() == null ? "?" : f.rufzeichen(),
                    land.length() > 20 ? land.substring(0, 20) : land,
                    f.hoeheMeter() == null ? "-" : String.format("%.0f", f.hoeheMeter()),
                    f.geschwindigkeitKmh() == null ? "-" : String.format("%.0f", f.geschwindigkeitKmh()),
                    f.kursGrad() == null ? "-" : String.format("%.0f°", f.kursGrad()),
                    f.breitengrad(), f.laengengrad());
        }
        if (fluege.size() > limit) {
            System.out.println("... und " + (fluege.size() - limit) + " weitere (mit --limit mehr anzeigen)");
        }
    }

    /** Alle Werte eines Flugs als (Beschriftung, Wert), wie {@code detail_lines} in flights_now.py. */
    static List<String[]> zeilen(LiveFlugzeug f, Optional<FlugzeugInfo> info, Optional<FlugRoute> route,
            boolean angereichert) {
        List<String[]> z = new ArrayList<>();
        String squawk = f.squawk() == null ? "-" : f.squawk();
        if (f.notfall()) {
            squawk += "  !! " + f.notfallText() + " !!";
        }
        z.add(new String[] {"ICAO-24-Adresse", f.icao24()});
        z.add(new String[] {"Rufzeichen", f.rufzeichen() == null ? "-" : f.rufzeichen()});
        z.add(new String[] {"Registrierungsland", String.valueOf(f.herkunftsland())});
        z.add(new String[] {"Breite, Länge", String.format(Locale.ROOT, "%.4f, %.4f", f.breitengrad(), f.laengengrad())});
        z.add(new String[] {"Höhe barometrisch", zahl(f.hoeheMeter(), 1, " m")});
        z.add(new String[] {"Höhe GPS", zahl(f.geoHoeheMeter(), 1, " m")});
        z.add(new String[] {"Geschwindigkeit", zahl(f.geschwindigkeitKmh(), 1, " km/h") + " / "
                + zahl(f.geschwindigkeitKmh(), 1 / 1.852, " kn")});
        z.add(new String[] {"Kurs", zahl(f.kursGrad(), 1, "°")});
        z.add(new String[] {"Steig-/Sinkrate", f.steigrateMs() == null ? "-"
                : String.format(Locale.ROOT, "%+.1f m/s", f.steigrateMs())});
        z.add(new String[] {"Am Boden", f.aufBoden() ? "ja" : "nein"});
        z.add(new String[] {"Transponder (Squawk)", squawk});
        z.add(new String[] {"SPI-Signal", f.spi() ? "ja" : "nein"});
        z.add(new String[] {"Positionsquelle", f.positionsquelleText()});
        z.add(new String[] {"Kategorie", f.kategorieText()});
        z.add(new String[] {"Letzte Position", uhrzeit(f.letztePosition())});
        z.add(new String[] {"Letzter Kontakt", uhrzeit(f.letzterKontakt())});
        if (angereichert) {
            FlugzeugInfo i = info.orElse(null);
            FlugRoute r = route.orElse(null);
            String modell = i == null ? "-" : String.join(" ",
                    i.hersteller() == null ? "" : i.hersteller(), i.typ() == null ? "" : i.typ()).strip();
            z.add(new String[] {"Flugzeugtyp", i == null ? "-" : modell + " (" + i.icaoTyp() + ")"});
            z.add(new String[] {"Kennzeichen", i == null || i.kennzeichen() == null ? "-" : i.kennzeichen()});
            z.add(new String[] {"Halter", i == null || i.besitzer() == null ? "-" : i.besitzer()});
            z.add(new String[] {"Start", r == null || r.start() == null ? "-" : r.start().toString()});
            z.add(new String[] {"Ziel", r == null || r.ziel() == null ? "-" : r.ziel().toString()});
            z.add(new String[] {"Foto", i == null || i.fotoUrl() == null ? "-" : i.fotoUrl()});
        }
        return z;
    }

    private static void details(List<LiveFlugzeug> auswahl, List<Optional<FlugzeugInfo>> infos,
            List<Optional<FlugRoute>> routen, int gesamt, FlugFilter.Wo wo) {
        System.out.printf("%n%d Flugzeuge %s (%s)%n", gesamt, wo, LocalTime.now().format(UHR));
        for (int i = 0; i < auswahl.size(); i++) {
            System.out.println("\n" + "=".repeat(60));
            boolean angereichert = !infos.isEmpty();
            for (String[] z : zeilen(auswahl.get(i), angereichert ? infos.get(i) : Optional.empty(),
                    angereichert ? routen.get(i) : Optional.empty(), angereichert)) {
                System.out.printf("%-22s %s%n", z[0], z[1]);
            }
        }
        if (gesamt > auswahl.size()) {
            System.out.println("\n... und " + (gesamt - auswahl.size()) + " weitere (mit --limit mehr anzeigen)");
        }
    }

    private static String json(List<LiveFlugzeug> auswahl, List<Optional<FlugzeugInfo>> infos,
            List<Optional<FlugRoute>> routen) {
        ArrayNode liste = Json.MAPPER.createArrayNode();
        for (int i = 0; i < auswahl.size(); i++) {
            LiveFlugzeug f = auswahl.get(i);
            ObjectNode n = liste.addObject();
            n.put("icao24", f.icao24());
            n.put("callsign", f.rufzeichen());
            n.put("origin_country", f.herkunftsland());
            n.put("time_position", f.letztePosition() == null ? null : f.letztePosition().getEpochSecond());
            n.put("last_contact", f.letzterKontakt() == null ? null : f.letzterKontakt().getEpochSecond());
            n.put("longitude", f.laengengrad());
            n.put("latitude", f.breitengrad());
            n.put("baro_altitude", f.hoeheMeter());
            n.put("on_ground", f.aufBoden());
            n.put("velocity", f.geschwindigkeitKmh() == null ? null : f.geschwindigkeitKmh() / 3.6);
            n.put("true_track", f.kursGrad());
            n.put("vertical_rate", f.steigrateMs());
            n.put("geo_altitude", f.geoHoeheMeter());
            n.put("squawk", f.squawk());
            n.put("spi", f.spi());
            n.put("position_source", f.positionsquelle());
            n.put("category", f.kategorie());
            if (!infos.isEmpty()) {
                infos.get(i).ifPresentOrElse(info -> n.set("aircraft", info.roh() != null ? info.roh()
                        : Json.MAPPER.valueToTree(info)), () -> n.putNull("aircraft"));
                routen.get(i).ifPresentOrElse(r -> n.set("route", r.roh() != null ? r.roh()
                        : Json.MAPPER.valueToTree(r)), () -> n.putNull("route"));
            }
        }
        try {
            return Json.MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(liste);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String zahl(Double wert, double faktor, String einheit) {
        return wert == null ? "-" : String.format(Locale.ROOT, "%.0f%s", wert * faktor, einheit);
    }

    private static String uhrzeit(Instant zeit) {
        return zeit == null ? "-" : LocalTime.ofInstant(zeit, ZoneId.systemDefault()).format(UHR);
    }

    /** Kommandozeilen-Optionen, dieselben wie bei flights_now.py. */
    static final class Optionen {

        static final String HILFE = """
                Zeigt Flugzeuge, die gerade in der Luft sind (OpenSky Network).

                  --world                     ganze Welt statt Deutschland
                  --box LAT_MIN LON_MIN LAT_MAX LON_MAX   eigenes Gebiet, z. B. --box 50 8 51 9
                  --limit N                   höchstens N Flüge anzeigen (Tabelle: 30)
                  --watch SEK                 alle SEK Sekunden neu laden (mindestens 10)
                  --details                   alle Werte pro Flug
                  --enrich                    zusätzlich Typ, Kennzeichen und Route (adsbdb.com, langsamer)
                  --json                      alles als JSON ausgeben
                  --callsign TEXT             Rufzeichen beginnt mit, z. B. DLH
                  --country TEXT              Herkunftsland enthält, z. B. Germany
                  --min-alt M, --max-alt M    Höhe in Metern
                  --min-speed KMH             Geschwindigkeit in km/h
                  --sort hoehe|speed|rufzeichen
                  --ground / --all            nur am Boden / in der Luft und am Boden
                  --demo                      ausgedachter Verkehr, ohne Internet
                """;

        boolean welt;
        double[] box;
        Integer limit;
        Integer watch;
        boolean details;
        boolean anreichern;
        boolean json;
        boolean demo;
        boolean hilfe;
        FlugFilter filter = new FlugFilter();

        static Optionen lesen(String[] args) {
            Optionen o = new Optionen();
            for (int i = 0; i < args.length; i++) {
                String a = args[i];
                switch (a) {
                    case "--world" -> o.welt = true;
                    case "--box" -> {
                        o.box = new double[4];
                        for (int k = 0; k < 4; k++) {
                            o.box[k] = Double.parseDouble(wert(args, ++i, a));
                        }
                    }
                    case "--limit" -> o.limit = Integer.parseInt(wert(args, ++i, a));
                    case "--watch" -> o.watch = Integer.parseInt(wert(args, ++i, a));
                    case "--details" -> o.details = true;
                    case "--enrich" -> o.anreichern = true;
                    case "--json" -> o.json = true;
                    case "--demo" -> o.demo = true;
                    case "--callsign" -> o.filter = o.filter.rufzeichen(wert(args, ++i, a));
                    case "--country" -> o.filter = o.filter.land(wert(args, ++i, a));
                    case "--min-alt" -> o.filter = o.filter.minHoehe(Double.parseDouble(wert(args, ++i, a)));
                    case "--max-alt" -> o.filter = o.filter.maxHoehe(Double.parseDouble(wert(args, ++i, a)));
                    case "--min-speed" -> o.filter = o.filter.minGeschwindigkeit(Double.parseDouble(wert(args, ++i, a)));
                    case "--sort" -> o.filter = o.filter.sortierung(switch (wert(args, ++i, a)) {
                        case "hoehe" -> FlugFilter.Sortierung.HOEHE;
                        case "speed" -> FlugFilter.Sortierung.GESCHWINDIGKEIT;
                        case "rufzeichen" -> FlugFilter.Sortierung.RUFZEICHEN;
                        default -> throw new IllegalArgumentException("--sort: hoehe, speed oder rufzeichen");
                    });
                    case "--ground" -> o.filter = o.filter.wo(FlugFilter.Wo.AM_BODEN);
                    case "--all" -> o.filter = o.filter.wo(FlugFilter.Wo.ALLE);
                    case "-h", "--help", "--hilfe" -> o.hilfe = true;
                    default -> throw new IllegalArgumentException("unbekannte Option " + a);
                }
            }
            return o;
        }

        private static String wert(String[] args, int i, String option) {
            if (i >= args.length) {
                throw new IllegalArgumentException(option + " braucht einen Wert");
            }
            return args[i];
        }
    }
}
