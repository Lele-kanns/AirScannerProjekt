import flightapi.DemoVerkehr;
import flightapi.FlightApiException;
import flightapi.FlugRoute;
import flightapi.FlugzeugInfo;
import flightapi.Gebiet;
import flightapi.LiveFlugzeug;
import flightapi.LiveFlugzeuge;
import javafx.application.Platform;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Holt die Flugdaten im Hintergrund: regelmäßig von OpenSky, aus dem Zwischenspeicher oder aus
 * dem Demo-Verkehr. Merkt sich pro Flugzeug die letzten Positionen (Flugspur) und lädt auf Wunsch
 * Typ und Route von adsbdb.com nach.
 *
 * <p>Alle Rückmeldungen an die Oberfläche kommen im JavaFX-Thread an.
 */
public class FlugDaten {

    /** Standard: alle wie viele Sekunden neu geladen wird. */
    public static final int INTERVALL_SEKUNDEN = 60;

    /** So viele Positionen pro Flugzeug werden als Flugspur gemerkt. */
    private static final int SPUR_LAENGE = 60;

    /** Datei, in der die letzte Antwort von OpenSky gespeichert wird (im Projektordner). */
    static final Path CACHE = Path.of("flugdaten-cache.json");

    private static final DateTimeFormatter UHR = DateTimeFormatter.ofPattern("HH:mm:ss");

    /** Woher die angezeigten Daten stammen. */
    public enum Quelle {
        KEINE("noch keine Daten"), OPENSKY("OpenSky live"), CACHE("gespeichert"), DEMO("Demo (ausgedacht)");

        private final String text;

        Quelle(String text) {
            this.text = text;
        }

        @Override
        public String toString() {
            return text;
        }
    }

    /**
     * Stand der Daten.
     *
     * @param flugzeuge   alle Flugzeuge mit Position (in der Luft und am Boden)
     * @param stand       wann die Daten geladen wurden
     * @param quelle      woher sie stammen
     * @param fehler      letzte Fehlermeldung, null wenn alles gut ging
     * @param guthaben    restliches OpenSky-Abfrage-Guthaben laut letzter Antwort, null wenn unbekannt
     * @param mitKonto    true, wenn ein OpenSky-Konto benutzt wird
     * @param naechste    wann das nächste Mal geladen wird (null = nie)
     */
    public record Stand(List<LiveFlugzeug> flugzeuge, Instant stand, Quelle quelle, String fehler, Integer guthaben,
            boolean mitKonto, Instant naechste) {
    }

    /** Zusatzdaten zu einem Flugzeug (beide können fehlen). */
    public record Details(String icao24, Optional<FlugzeugInfo> info, Optional<FlugRoute> route, String fehler) {
    }

    private final LiveFlugzeuge live = new LiveFlugzeuge().mitCache(CACHE);
    private DemoVerkehr demo;
    private final ScheduledExecutorService lader = Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "Flugdaten"));
    private final ExecutorService nachlader = Executors.newFixedThreadPool(2, r -> daemon(r, "adsbdb"));
    private final List<Consumer<Stand>> zuhoerer = new CopyOnWriteArrayList<>();
    private final Map<String, Deque<double[]>> spuren = new HashMap<>();

    private volatile Gebiet gebiet = Gebiet.WELT;
    private volatile int intervall = INTERVALL_SEKUNDEN;
    private volatile boolean demoModus;
    private volatile Stand letzter = new Stand(List.of(), null, Quelle.KEINE, null, null, false, null);
    private ScheduledFuture<?> geplant;

    public FlugDaten() {
        this(Boolean.getBoolean("airscanner.demo") || demoPerUmgebung());
    }

    /** Demo auch per Umgebungsvariable AIRSCANNER_DEMO=1 (bequem in PowerShell). */
    private static boolean demoPerUmgebung() {
        String wert = System.getenv("AIRSCANNER_DEMO");
        return wert != null && (wert.equals("1") || wert.equalsIgnoreCase("true") || wert.equalsIgnoreCase("ja"));
    }

    /** @param demoModus true = gleich mit dem Demo-Verkehr starten, ohne Internet */
    public FlugDaten(boolean demoModus) {
        this.demoModus = demoModus;
    }

    private static Thread daemon(Runnable r, String name) {
        Thread thread = new Thread(r, name);
        thread.setDaemon(true);
        return thread;
    }

    // ---- Steuerung -----------------------------------------------------------------------------

    /** Startet das regelmäßige Laden. Vorher wird, falls vorhanden, der Zwischenspeicher gezeigt. */
    public void starten() {
        lader.execute(this::cacheZeigen);
        planen(0);
    }

    /** Sofort neu laden. */
    public void jetztLaden() {
        planen(0);
    }

    public void beiAenderung(Consumer<Stand> zuhoerer) {
        this.zuhoerer.add(zuhoerer);
    }

    public Stand letzterStand() {
        return letzter;
    }

    public Gebiet getGebiet() {
        return gebiet;
    }

    /** Anderes Gebiet laden (kleinere Gebiete kosten weniger OpenSky-Guthaben). */
    public void setGebiet(Gebiet neu) {
        gebiet = neu;
        planen(0);
    }

    public int getIntervall() {
        return intervall;
    }

    /** Wie oft neu geladen wird, in Sekunden (mindestens 10, OpenSky aktualisiert nicht öfter). */
    public void setIntervall(int sekunden) {
        intervall = Math.max(10, sekunden);
        planen(intervall);
    }

    public boolean isDemoModus() {
        return demoModus;
    }

    public void setDemoModus(boolean an) {
        demoModus = an;
        synchronized (spuren) {
            spuren.clear();
        }
        planen(0);
    }

    public boolean mitKonto() {
        return live.mitKonto();
    }

    /** Die gemerkte Flugspur eines Flugzeugs: Liste von {breite, länge, höhe in m}, älteste zuerst. */
    public List<double[]> spur(String icao24) {
        synchronized (spuren) {
            Deque<double[]> spur = spuren.get(icao24);
            return spur == null ? List.of() : new ArrayList<>(spur);
        }
    }

    /** Lädt Typ, Kennzeichen und Route im Hintergrund; das Ergebnis kommt im JavaFX-Thread an. */
    public void details(LiveFlugzeug flugzeug, Consumer<Details> ergebnis) {
        nachlader.execute(() -> {
            Details d;
            if (demoModus && demo != null) {
                d = new Details(flugzeug.icao24(), demo.info(flugzeug.icao24()), demo.route(flugzeug.rufzeichen()), null);
            } else {
                Optional<FlugzeugInfo> info = Optional.empty();
                Optional<FlugRoute> route = Optional.empty();
                String fehler = null;
                try {
                    info = live.flugzeugInfo(flugzeug);
                    route = live.route(flugzeug);
                } catch (FlightApiException e) {
                    fehler = e.getMessage();
                }
                d = new Details(flugzeug.icao24(), info, route, fehler);
            }
            Details fertig = d;
            Platform.runLater(() -> ergebnis.accept(fertig));
        });
    }

    /** Lädt ein Bild (z. B. Flugzeugfoto) über dieselbe Verbindung wie die Flugdaten (Proxy!). */
    public void bild(String url, Consumer<byte[]> ergebnis) {
        nachlader.execute(() -> {
            try {
                byte[] daten = live.datei(url);
                Platform.runLater(() -> ergebnis.accept(daten));
            } catch (FlightApiException e) {
                System.out.println("[Foto] nicht geladen: " + e.getMessage());
            }
        });
    }

    // ---- Laden ---------------------------------------------------------------------------------

    private synchronized void planen(long verzoegerungSekunden) {
        if (geplant != null) {
            geplant.cancel(false);
        }
        geplant = lader.schedule(this::laden, verzoegerungSekunden, TimeUnit.SECONDS);
    }

    private void laden() {
        long naechsteSekunden = intervall;
        try {
            if (demoModus) {
                if (demo == null) {
                    demo = new DemoVerkehr(6000);
                }
                List<LiveFlugzeug> alle = imGebiet(demo.flugzeuge(Instant.now()));
                melden(new Stand(alle, Instant.now(), Quelle.DEMO, null, null, false,
                        Instant.now().plusSeconds(naechsteSekunden)));
            } else {
                List<LiveFlugzeug> alle = live.imGebiet(gebiet);
                melden(new Stand(alle, Instant.now(), Quelle.OPENSKY, null, live.restGuthaben(), live.mitKonto(),
                        Instant.now().plusSeconds(naechsteSekunden)));
                System.out.println("[Flugdaten " + LocalTime.now().format(UHR) + "] " + alle.size()
                        + " Flugzeuge (" + gebiet + ")"
                        + (live.restGuthaben() != null ? ", OpenSky-Guthaben noch " + live.restGuthaben() : ""));
            }
        } catch (FlightApiException e) {
            if (e.getWiederholenNachSekunden() != null) {
                // Tageslimit: erst wieder fragen, wenn OpenSky es erlaubt
                naechsteSekunden = Math.max(naechsteSekunden, e.getWiederholenNachSekunden());
            }
            System.out.println("[Flugdaten " + LocalTime.now().format(UHR) + "] nicht geladen: " + e.getMessage());
            Stand alt = letzter;
            melden(new Stand(alt.flugzeuge(), alt.stand(), alt.quelle(), e.getMessage(), live.restGuthaben(),
                    live.mitKonto(), Instant.now().plusSeconds(naechsteSekunden)), false);
        } catch (RuntimeException e) {
            // abfangen, sonst würde der Zeitplan stehen bleiben
            System.out.println("[Flugdaten] Fehler: " + e);
            Stand alt = letzter;
            melden(new Stand(alt.flugzeuge(), alt.stand(), alt.quelle(), e.toString(), alt.guthaben(), alt.mitKonto(),
                    Instant.now().plusSeconds(naechsteSekunden)), false);
        }
        planen(naechsteSekunden);
    }

    private List<LiveFlugzeug> imGebiet(List<LiveFlugzeug> alle) {
        Gebiet g = gebiet;
        return g == Gebiet.WELT ? alle
                : alle.stream().filter(f -> g.enthaelt(f.breitengrad(), f.laengengrad())).toList();
    }

    /** Zeigt die zuletzt gespeicherte OpenSky-Antwort, solange noch nichts Neues da ist. */
    private void cacheZeigen() {
        if (demoModus || !Files.isRegularFile(CACHE) || letzter.quelle() != Quelle.KEINE) {
            return;
        }
        try {
            Instant stand = LiveFlugzeuge.stand(CACHE);
            if (Duration.between(stand, Instant.now()).toDays() >= 7) {
                return;
            }
            List<LiveFlugzeug> alle = imGebiet(LiveFlugzeuge.ausDatei(CACHE));
            System.out.println("[Flugdaten] zeige gespeicherten Stand von "
                    + LocalTime.ofInstant(stand, ZoneId.systemDefault()).format(UHR) + " (" + alle.size() + " Flugzeuge)");
            melden(new Stand(alle, stand, Quelle.CACHE, null, null, live.mitKonto(), null));
        } catch (IOException | RuntimeException e) {
            System.out.println("[Flugdaten] Zwischenspeicher nicht lesbar: " + e.getMessage());
        }
    }

    private void melden(Stand neu) {
        melden(neu, true);
    }

    private void melden(Stand neu, boolean neueDaten) {
        if (neueDaten) {
            spurenMerken(neu.flugzeuge());
        }
        letzter = neu;
        Platform.runLater(() -> zuhoerer.forEach(z -> z.accept(neu)));
    }

    private void spurenMerken(List<LiveFlugzeug> flugzeuge) {
        synchronized (spuren) {
            Set<String> gesehen = new HashSet<>();
            for (LiveFlugzeug f : flugzeuge) {
                if (f.aufBoden()) {
                    continue;
                }
                gesehen.add(f.icao24());
                Deque<double[]> spur = spuren.computeIfAbsent(f.icao24(), k -> new ArrayDeque<>());
                double[] letzte = spur.peekLast();
                if (letzte == null || letzte[0] != f.breitengrad() || letzte[1] != f.laengengrad()) {
                    spur.addLast(new double[] {f.breitengrad(), f.laengengrad(), f.flughoehe()});
                    if (spur.size() > SPUR_LAENGE) {
                        spur.removeFirst();
                    }
                }
            }
            spuren.keySet().retainAll(gesehen);
        }
    }
}
