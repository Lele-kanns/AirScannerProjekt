import flightapi.Geo;
import flightapi.LiveFlugzeug;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Point2D;
import javafx.geometry.Point3D;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.image.Image;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.paint.PhongMaterial;
import javafx.scene.shape.CullFace;
import javafx.scene.shape.MeshView;
import javafx.scene.shape.TriangleMesh;
import javafx.util.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Zeigt Flugzeuge als 3D-Modelle auf dem Globus: an ihrer Position, in Flugrichtung gedreht und
 * umso höher über der Erde, je höher sie wirklich fliegen.
 *
 * <p>Alle Flugzeuge bilden zusammen ein einziges 3D-Objekt, damit auch zehntausend flüssig
 * laufen. Zwischen zwei Abfragen fliegen die Flugzeuge mit ihrer gemeldeten Geschwindigkeit und
 * ihrem Kurs weiter („Koppelnavigation“), so bewegen sie sich flüssig statt einmal pro Minute zu
 * springen. Die Daten liefert {@link FlugDaten} über {@link #zeigen(List)}.
 *
 * <p>Benutzung: zur Gruppe hinzufügen, die sich mit der Erde dreht:
 * <pre>
 *   FlugzeugEbene ebene = new FlugzeugEbene(earthRadius);
 *   root.getChildren().add(ebene);
 * </pre>
 */
public class FlugzeugEbene extends Group {

    // ---- Einstellungen (Standardwerte; zur Laufzeit im Bereich „Einstellungen“ änderbar) ------

    /** Länge eines Flugzeugs von Nase bis Heck (Erdradius = 6371). */
    public static final double MODELL_LAENGE = 60;

    /** Abstand zur Erdoberfläche bei Flughöhe 0 (über den Küstenlinien-Punkten bei +25). */
    private static final double MINDEST_HOEHE = 40;

    /** Zusätzlicher Abstand pro Kilometer Flughöhe; 15 heißt: 12 km Flughöhe = 180 höher. */
    public static final double HOEHE_PRO_KM = 15;

    /**
     * Wie stark die Flugzeuge selbst leuchten (0 = gar nicht, 1 = voll). Sorgt dafür, dass sie auch
     * auf der vom Licht abgewandten Seite nicht schwarz werden.
     */
    private static final double EIGENLEUCHTEN = 0.35;

    /** Wie oft die Flugzeuge zwischen zwei Abfragen weiterbewegt werden. */
    private static final double BEWEGUNG_SEKUNDEN = 2;

    /** Länger als so viele Sekunden wird nicht vorausgerechnet (Flugzeug hat sich nicht mehr gemeldet). */
    private static final double MAX_VORAUS_SEKUNDEN = 180;

    /** Bei einer eigenen flugzeug.obj: in welche Achse der Datei die Nase zeigt und welche oben ist. */
    private static final String OBJ_VORNE = "+Z";
    private static final String OBJ_OBEN = "+Y";

    // ----------------------------------------------------------------------------------------

    /** Wonach die Flugzeuge eingefärbt werden. */
    public enum Farbmodus {
        HOEHE("Flughöhe", "0 m", "6.000 m", "12.500 m"),
        GESCHWINDIGKEIT("Geschwindigkeit", "0 km/h", "500 km/h", "1.000 km/h"),
        STEIGRATE("Steigen / Sinken", "sinkt", "hält Höhe", "steigt"),
        EINFARBIG("Einfarbig", "", "", "");

        private final String text;
        final String[] legende;

        Farbmodus(String text, String... legende) {
            this.text = text;
            this.legende = legende;
        }

        @Override
        public String toString() {
            return text;
        }
    }

    /** Wie genau die Flugzeuge gezeichnet werden; weniger Dreiecke = flüssiger bei vielen Flugzeugen. */
    public enum Detail {
        HOCH("Detailliert", "/flugzeug.obj"),
        MITTEL("Einfach", "/flugzeug_einfach.obj"),
        NIEDRIG("Sehr einfach", null);

        private final String text;
        private final String ressource;

        Detail(String text, String ressource) {
            this.text = text;
            this.ressource = ressource;
        }

        @Override
        public String toString() {
            return text;
        }
    }

    private static final int FARBSTUFEN = 256;
    /** Zusätzliche Texel hinter dem Farbverlauf: Notfall, am Boden und ausgewählt. */
    private static final int TEXEL_NOTFALL = FARBSTUFEN;
    private static final int TEXEL_BODEN = FARBSTUFEN + 1;
    private static final int TEXEL_AUSWAHL = FARBSTUFEN + 2;
    private static final int TEXTURBREITE = FARBSTUFEN + 3;
    /** Ab dieser Vergrößerung wird das ausgewählte Flugzeug zusätzlich groß gezeichnet (von weit weg). */
    private static final double GROSS_AB = 2.0;
    static final Color FARBE_NOTFALL = Color.web("#ff2d55");
    static final Color FARBE_AUSWAHL = Color.web("#33e1ff");
    private static final Color FARBE_EINFARBIG = Color.GOLD;

    private final double erdradius;
    private final MeshView flugzeuge = new MeshView();
    private final MeshView auswahlView = new MeshView();
    private final ExecutorService rechner = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "Flugzeug-Mesh");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean rechnetGerade = new AtomicBoolean();
    private final AtomicBoolean nochmal = new AtomicBoolean();
    private final AtomicBoolean strukturNoetig = new AtomicBoolean(true);

    // Einstellungen, von jedem Thread lesbar
    private volatile FlugzeugModell modell;
    private volatile Detail detail = Detail.HOCH;
    private volatile double modellLaenge = MODELL_LAENGE;
    private volatile double hoeheProKm = HOEHE_PRO_KM;
    private volatile Farbmodus farbmodus = Farbmodus.HOEHE;
    private volatile boolean bewegung = true;
    private volatile List<LiveFlugzeug> daten = List.of();
    private volatile String auswahlIcao;
    private volatile double auswahlGroesse = 1.7;

    // Zustand nach dem letzten Zeichnen, nur im JavaFX-Thread
    private List<LiveFlugzeug> gezeichnet = List.of();
    private float[] mitten = new float[0];
    private Runnable nachZeichnen = () -> { };
    private Node kamera;

    public FlugzeugEbene(double erdradius) {
        this.erdradius = erdradius;
        this.modell = FlugzeugModell.laden(detail.ressource, OBJ_VORNE, OBJ_OBEN);

        flugzeuge.setCullFace(CullFace.NONE);
        // Angeklickt wird über die Bildschirmposition (siehe naechstesFlugzeug); so muss JavaFX
        // nicht bei jeder Mausbewegung Millionen Dreiecke prüfen.
        flugzeuge.setMouseTransparent(true);
        farbenSetzen();

        PhongMaterial auswahlMaterial = new PhongMaterial(FARBE_AUSWAHL);
        auswahlMaterial.setSelfIlluminationMap(einfarbig(FARBE_AUSWAHL.deriveColor(0, 1, 0.8, 1)));
        auswahlView.setMaterial(auswahlMaterial);
        auswahlView.setCullFace(CullFace.NONE);
        auswahlView.setMouseTransparent(true);

        getChildren().addAll(flugzeuge, auswahlView);

        Timeline takt = new Timeline(new KeyFrame(Duration.seconds(BEWEGUNG_SEKUNDEN), e -> {
            if (bewegung) {
                neuZeichnen(false);
            }
        }));
        takt.setCycleCount(Timeline.INDEFINITE);
        takt.play();
    }

    // ---- Öffentliche Steuerung ---------------------------------------------------------------

    /** Neue Flugzeugliste anzeigen (darf aus jedem Thread aufgerufen werden). */
    public void zeigen(List<LiveFlugzeug> flugzeuge) {
        daten = List.copyOf(flugzeuge);
        neuZeichnen(true);
    }

    /** Welches Flugzeug hervorgehoben wird (ICAO-24-Adresse), null = keins. */
    public void setAuswahl(String icao24) {
        auswahlIcao = icao24;
        neuZeichnen(true); // Farbe des gewählten Flugzeugs ändert sich
    }

    /** Wie viel größer das ausgewählte Flugzeug gezeichnet wird. */
    public void setAuswahlGroesse(double faktor) {
        auswahlGroesse = faktor;
        if (auswahlIcao != null) {
            neuZeichnen(false);
        }
    }

    /** ICAO-24-Adresse des ausgewählten Flugzeugs, null wenn keins. */
    public String getAuswahl() {
        return auswahlIcao;
    }

    /** Alle Flugzeuge, wie sie zuletzt gezeichnet wurden (JavaFX-Thread). */
    public List<LiveFlugzeug> gezeichnet() {
        return gezeichnet;
    }

    public void setFarbmodus(Farbmodus modus) {
        farbmodus = modus;
        farbenSetzen();
        neuZeichnen(true);
    }

    public Farbmodus getFarbmodus() {
        return farbmodus;
    }

    public void setDetail(Detail neu) {
        if (neu == detail) {
            return;
        }
        detail = neu;
        rechner.execute(() -> {
            modell = FlugzeugModell.laden(neu.ressource, OBJ_VORNE, OBJ_OBEN);
            neuZeichnen(true);
        });
    }

    public Detail getDetail() {
        return detail;
    }

    public void setModellLaenge(double laenge) {
        modellLaenge = laenge;
        neuZeichnen(false);
    }

    public void setHoeheProKm(double wert) {
        hoeheProKm = wert;
        neuZeichnen(false);
    }

    /** Flugzeuge zwischen zwei Abfragen weiterfliegen lassen. */
    public void setBewegung(boolean an) {
        bewegung = an;
        neuZeichnen(false);
    }

    /** Wird nach jedem Neuzeichnen im JavaFX-Thread aufgerufen (z. B. um die Route nachzuführen). */
    public void setNachZeichnen(Runnable aktion) {
        nachZeichnen = aktion == null ? () -> { } : aktion;
    }

    /** Kamera der 3D-Szene; nötig, um Flugzeuge auf der Rückseite des Globus beim Anklicken auszuschließen. */
    public void setKamera(Node kamera) {
        this.kamera = kamera;
    }

    /** Bild des aktuellen Farbverlaufs für die Legende. */
    public Image legendenBild() {
        WritableImage bild = new WritableImage(FARBSTUFEN, 1);
        for (int x = 0; x < FARBSTUFEN; x++) {
            bild.getPixelWriter().setColor(x, 0, farbe(farbmodus, x / (double) (FARBSTUFEN - 1)));
        }
        return bild;
    }

    /** Anzahl Dreiecke, die gerade gezeichnet werden. */
    public long dreiecke() {
        return (long) gezeichnet.size() * modell.anzahlDreiecke();
    }

    /** Das Flugzeug mit dieser Adresse an seiner zuletzt gezeichneten (vorausgerechneten) Position. */
    public Optional<LiveFlugzeug> aktuell(String icao24) {
        if (icao24 == null) {
            return Optional.empty();
        }
        for (LiveFlugzeug f : gezeichnet) {
            if (icao24.equals(f.icao24())) {
                return Optional.of(f);
            }
        }
        return daten.stream().filter(f -> icao24.equals(f.icao24())).findFirst();
    }

    /**
     * Das Flugzeug, das auf dem Bildschirm am nächsten an diesem Punkt liegt (höchstens
     * {@code maxPixel} entfernt und nicht hinter dem Globus); leer, wenn keins.
     */
    public Optional<LiveFlugzeug> naechstesFlugzeug(double bildschirmX, double bildschirmY, double maxPixel) {
        Point3D kameraPos = kamera == null ? null : kamera.localToScene(Point3D.ZERO);
        double besterAbstand = maxPixel * maxPixel;
        LiveFlugzeug bestes = null;
        for (int i = 0; i < gezeichnet.size(); i++) {
            double x = mitten[i * 3];
            double y = mitten[i * 3 + 1];
            double z = mitten[i * 3 + 2];
            if (kameraPos != null) {
                // sichtbar, wenn die Kamera auf der Seite des Flugzeugs liegt (Erdmitte = Ursprung)
                Point3D p = localToScene(x, y, z);
                if (p.dotProduct(kameraPos.subtract(p)) <= 0) {
                    continue;
                }
            }
            Point2D s = localToScreen(x, y, z);
            if (s == null) {
                continue;
            }
            double dx = s.getX() - bildschirmX;
            double dy = s.getY() - bildschirmY;
            double abstand = dx * dx + dy * dy;
            if (abstand < besterAbstand) {
                besterAbstand = abstand;
                bestes = gezeichnet.get(i);
            }
        }
        return Optional.ofNullable(bestes);
    }

    /** Abstand vom Erdmittelpunkt, an dem ein Flugzeug dieser Höhe gezeichnet wird. */
    public double radiusFuer(double flughoeheMeter) {
        return parameter().radiusFuer(flughoeheMeter);
    }

    /** Alles, was zum Berechnen des Meshes gebraucht wird, als unveränderlicher Schnappschuss. */
    record Parameter(double erdradius, double modellLaenge, double hoeheProKm, Farbmodus farbmodus, String auswahl) {

        double radiusFuer(double flughoeheMeter) {
            return erdradius + MINDEST_HOEHE + flughoeheMeter / 1000 * hoeheProKm;
        }
    }

    private Parameter parameter() {
        return new Parameter(erdradius, modellLaenge, hoeheProKm, farbmodus, auswahlIcao);
    }

    // ---- Zeichnen ------------------------------------------------------------------------------

    /**
     * Rechnet das Mesh im Hintergrund neu. Läuft schon eine Rechnung, wird danach noch einmal
     * gerechnet, damit nie zwei gleichzeitig laufen und die letzte Änderung immer ankommt.
     */
    private void neuZeichnen(boolean struktur) {
        if (struktur) {
            strukturNoetig.set(true);
        }
        if (!rechnetGerade.compareAndSet(false, true)) {
            nochmal.set(true);
            return;
        }
        rechner.execute(this::rechnen);
    }

    private void rechnen() {
        try {
            boolean struktur = strukturNoetig.getAndSet(false);
            List<LiveFlugzeug> jetzt = bewegung ? vorausrechnen(daten, Instant.now()) : daten;
            FlugzeugModell m = modell;
            Parameter par = parameter();
            Mesh neu = baueMesh(jetzt, m, par, struktur, 1.0);
            String icao = auswahlIcao;
            LiveFlugzeug ausgewaehlt = null;
            if (icao != null) {
                for (LiveFlugzeug f : jetzt) {
                    if (icao.equals(f.icao24())) {
                        ausgewaehlt = f;
                        break;
                    }
                }
            }
            // von weit weg zusätzlich eine große Kopie, damit man das gewählte Flugzeug findet
            TriangleMesh auswahlMesh = ausgewaehlt == null || auswahlGroesse < GROSS_AB ? null
                    : baueMesh(List.of(ausgewaehlt), m, par, true, auswahlGroesse).mesh();
            Platform.runLater(() -> anwenden(neu, jetzt, auswahlMesh));
        } catch (RuntimeException e) {
            System.out.println("[Flugzeuge] Fehler beim Zeichnen: " + e);
        } finally {
            rechnetGerade.set(false);
            if (nochmal.getAndSet(false)) {
                neuZeichnen(false);
            }
        }
    }

    private void anwenden(Mesh neu, List<LiveFlugzeug> jetzt, TriangleMesh auswahlMesh) {
        TriangleMesh mesh = (TriangleMesh) flugzeuge.getMesh();
        if (neu.mesh() != null) {
            flugzeuge.setMesh(neu.mesh());
        } else if (mesh != null && mesh.getPoints().size() == neu.punkte().length) {
            mesh.getPoints().set(0, neu.punkte(), 0, neu.punkte().length);
        } else {
            // Liste hat sich inzwischen geändert: beim nächsten Mal komplett neu
            neuZeichnen(true);
            return;
        }
        gezeichnet = jetzt;
        mitten = neu.mitten();
        auswahlView.setMesh(auswahlMesh);
        auswahlView.setVisible(auswahlMesh != null);
        nachZeichnen.run();
    }

    /** Positionen jetzt: aus Geschwindigkeit, Kurs und Zeit seit der letzten Meldung. */
    static List<LiveFlugzeug> vorausrechnen(List<LiveFlugzeug> liste, Instant jetzt) {
        List<LiveFlugzeug> ergebnis = new ArrayList<>(liste.size());
        for (LiveFlugzeug f : liste) {
            Instant gemeldet = f.letztePosition() != null ? f.letztePosition() : f.letzterKontakt();
            if (f.aufBoden() || gemeldet == null || f.geschwindigkeitKmh() == null || f.kursGrad() == null
                    || f.geschwindigkeitKmh() < 1) {
                ergebnis.add(f);
                continue;
            }
            double sekunden = Math.max(0, Math.min(MAX_VORAUS_SEKUNDEN,
                    (jetzt.toEpochMilli() - gemeldet.toEpochMilli()) / 1000.0));
            double[] p = Geo.ziel(f.breitengrad(), f.laengengrad(), f.kursGrad(),
                    f.geschwindigkeitKmh() * sekunden / 3600);
            ergebnis.add(f.mitPosition(p[0], p[1]));
        }
        return ergebnis;
    }

    /** Ergebnis einer Rechnung: neues Mesh (bei Strukturänderung, sonst null), Punkte und Flugzeugmitten. */
    record Mesh(TriangleMesh mesh, float[] punkte, float[] mitten) {
    }

    /** Kopiert das Modell für jedes Flugzeug an seine Position, gedreht in Flugrichtung, in ein Mesh. */
    static Mesh baueMesh(List<LiveFlugzeug> liste, FlugzeugModell modell, Parameter ebene, boolean struktur,
            double groesse) {
        LatLon umrechnung = new LatLon();
        int modellPunkte = modell.anzahlPunkte();
        int modellDreiecke = modell.anzahlDreiecke();
        double laenge = ebene.modellLaenge() * groesse;
        Farbmodus modus = ebene.farbmodus();
        String auswahl = ebene.auswahl();

        // Außenseite eines Dreiecks ist für JavaFX die Seite, auf die (b - a) x (c - a) zeigt.
        // Die Umrechnung (vorne, rechts, oben) -> Welt spiegelt; je nach Modell müssen die
        // Dreiecke daher umgedreht werden, damit ihre Außenseite außen liegt.
        boolean umdrehen = modell.volumen * spiegelung() < 0;

        float[] punkte = new float[liste.size() * modellPunkte * 3];
        float[] mitten = new float[liste.size() * 3];
        float[] texturen = struktur ? new float[liste.size() * 2] : null;
        int[] flaechen = struktur ? new int[liste.size() * modellDreiecke * 6] : null;
        int p = 0;
        int t = 0;
        int f = 0;
        int nummer = 0;

        for (LiveFlugzeug flugzeug : liste) {
            double lat = Math.toRadians(flugzeug.breitengrad());
            double lon = Math.toRadians(flugzeug.laengengrad());
            Point3D mitte = umrechnung.geoToPoint(flugzeug.breitengrad(), flugzeug.laengengrad(),
                    ebene.radiusFuer(flugzeug.flughoehe()));
            mitten[nummer * 3] = (float) mitte.getX();
            mitten[nummer * 3 + 1] = (float) mitte.getY();
            mitten[nummer * 3 + 2] = (float) mitte.getZ();

            // Richtungen an dieser Stelle, passend zu LatLon.geoToPoint:
            // oben = vom Erdmittelpunkt weg, norden/osten = entlang der Oberfläche
            double sinLat = Math.sin(lat);
            double cosLat = Math.cos(lat);
            double sinLon = Math.sin(lon);
            double cosLon = Math.cos(lon);
            double[] oben = {-cosLat * sinLon, -sinLat, cosLat * cosLon};
            double[] norden = {sinLat * sinLon, -cosLat, -sinLat * cosLon};
            double[] osten = {-cosLon, 0, -sinLon};

            // Kurs: 0 = Norden, 90 = Osten
            double kurs = Math.toRadians(flugzeug.kursGrad() == null ? 0 : flugzeug.kursGrad());
            double[] vorne = new double[3];
            for (int i = 0; i < 3; i++) {
                vorne[i] = norden[i] * Math.cos(kurs) + osten[i] * Math.sin(kurs);
            }
            double[] rechts = {
                vorne[1] * oben[2] - vorne[2] * oben[1],
                vorne[2] * oben[0] - vorne[0] * oben[2],
                vorne[0] * oben[1] - vorne[1] * oben[0],
            };

            for (int i = 0; i < modellPunkte; i++) {
                double v = modell.punkte[i * 3] * laenge;
                double r = modell.punkte[i * 3 + 1] * laenge;
                double o = modell.punkte[i * 3 + 2] * laenge;
                punkte[p++] = (float) (mitte.getX() + vorne[0] * v + rechts[0] * r + oben[0] * o);
                punkte[p++] = (float) (mitte.getY() + vorne[1] * v + rechts[1] * r + oben[1] * o);
                punkte[p++] = (float) (mitte.getZ() + vorne[2] * v + rechts[2] * r + oben[2] * o);
            }

            if (struktur) {
                // Farbe über die Textur: Position im Farbverlauf
                int texel = flugzeug.icao24().equals(auswahl) ? TEXEL_AUSWAHL : texel(flugzeug, modus);
                texturen[t++] = (float) ((texel + 0.5) / TEXTURBREITE);
                texturen[t++] = 0.5f;

                int ersterPunkt = nummer * modellPunkte;
                for (int i = 0; i < modellDreiecke * 3; i += 3) {
                    int a = modell.dreiecke[i];
                    int b = modell.dreiecke[umdrehen ? i + 2 : i + 1];
                    int c = modell.dreiecke[umdrehen ? i + 1 : i + 2];
                    flaechen[f++] = ersterPunkt + a;
                    flaechen[f++] = nummer;
                    flaechen[f++] = ersterPunkt + b;
                    flaechen[f++] = nummer;
                    flaechen[f++] = ersterPunkt + c;
                    flaechen[f++] = nummer;
                }
            }
            nummer++;
        }

        if (!struktur) {
            return new Mesh(null, punkte, mitten);
        }
        TriangleMesh mesh = new TriangleMesh();
        mesh.getPoints().addAll(punkte, 0, p);
        mesh.getTexCoords().addAll(texturen, 0, t);
        mesh.getFaces().addAll(flaechen, 0, f);
        return new Mesh(mesh, punkte, mitten);
    }

    /** Welches Texel der Farbtextur ein Flugzeug bekommt. */
    static int texel(LiveFlugzeug f, Farbmodus modus) {
        if (f.notfall()) {
            return TEXEL_NOTFALL;
        }
        if (f.aufBoden()) {
            return TEXEL_BODEN;
        }
        double anteil = switch (modus) {
            case HOEHE -> f.flughoehe() / 12500;
            case GESCHWINDIGKEIT -> f.geschwindigkeitKmh() == null ? 0 : f.geschwindigkeitKmh() / 1000;
            case STEIGRATE -> f.steigrateMs() == null ? 0.5 : 0.5 + f.steigrateMs() / 30;
            case EINFARBIG -> 0.5;
        };
        return (int) Math.round(Math.max(0, Math.min(1, anteil)) * (FARBSTUFEN - 1));
    }

    /**
     * +1 oder -1: ob die Umrechnung (vorne, rechts, oben) -> Welt die Form spiegelt.
     * Wird an einem Beispielpunkt ausgerechnet; die Richtung ist überall gleich.
     */
    static double spiegelung() {
        // Basis wie in baueMesh bei 0°/0°, Kurs 0: vorne = Norden, oben = nach außen
        double[] oben = {0, 0, 1};
        double[] vorne = {0, -1, 0};
        double[] rechts = {
            vorne[1] * oben[2] - vorne[2] * oben[1],
            vorne[2] * oben[0] - vorne[0] * oben[2],
            vorne[0] * oben[1] - vorne[1] * oben[0],
        };
        double det = vorne[0] * (rechts[1] * oben[2] - rechts[2] * oben[1])
                - vorne[1] * (rechts[0] * oben[2] - rechts[2] * oben[0])
                + vorne[2] * (rechts[0] * oben[1] - rechts[1] * oben[0]);
        return Math.signum(det);
    }

    // ---- Farben ----------------------------------------------------------------------------------

    private void farbenSetzen() {
        PhongMaterial material = new PhongMaterial(Color.WHITE);
        material.setDiffuseMap(verlauf(farbmodus, 1.0));
        material.setSelfIlluminationMap(verlauf(farbmodus, EIGENLEUCHTEN));
        flugzeuge.setMaterial(material);
    }

    /** Farbe an einer Stelle des Verlaufs (0 bis 1). */
    static Color farbe(Farbmodus modus, double anteil) {
        return switch (modus) {
            // grün (tief) über gelb zu rot (Reiseflughöhe)
            case HOEHE -> Color.hsb(120 * (1 - anteil), 0.9, 1);
            // blau (langsam) über violett zu orange (schnell)
            case GESCHWINDIGKEIT -> Color.hsb((220 + 170 * anteil) % 360, 0.85, 1);
            // blau = sinkt, grau = hält Höhe, orange = steigt
            case STEIGRATE -> anteil < 0.5
                    ? Color.web("#3b82f6").interpolate(Color.web("#d8dee9"), anteil * 2)
                    : Color.web("#d8dee9").interpolate(Color.web("#ff9f1c"), (anteil - 0.5) * 2);
            case EINFARBIG -> FARBE_EINFARBIG;
        };
    }

    /** Farbtextur: Verlauf, dann ein Texel für Notfälle und eins für Flugzeuge am Boden. */
    private static WritableImage verlauf(Farbmodus modus, double hell) {
        WritableImage bild = new WritableImage(TEXTURBREITE, 1);
        PixelWriter stift = bild.getPixelWriter();
        for (int x = 0; x < FARBSTUFEN; x++) {
            stift.setColor(x, 0, farbe(modus, x / (double) (FARBSTUFEN - 1)).deriveColor(0, 1, hell, 1));
        }
        stift.setColor(TEXEL_NOTFALL, 0, FARBE_NOTFALL.deriveColor(0, 1, Math.max(hell, 0.8), 1));
        stift.setColor(TEXEL_BODEN, 0, Color.gray(0.6).deriveColor(0, 1, hell, 1));
        stift.setColor(TEXEL_AUSWAHL, 0, FARBE_AUSWAHL.deriveColor(0, 1, Math.max(hell, 0.8), 1));
        return bild;
    }

    private static WritableImage einfarbig(Color farbe) {
        WritableImage bild = new WritableImage(1, 1);
        bild.getPixelWriter().setColor(0, 0, farbe);
        return bild;
    }
}
