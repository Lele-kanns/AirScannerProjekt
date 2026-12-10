import flightapi.FlightApiException;
import flightapi.LiveFlugzeug;
import flightapi.LiveFlugzeuge;
import javafx.application.Platform;
import javafx.geometry.Point3D;
import javafx.scene.Group;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.paint.PhongMaterial;
import javafx.scene.shape.CullFace;
import javafx.scene.shape.MeshView;
import javafx.scene.shape.TriangleMesh;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Zeigt alle Flugzeuge, die gerade in der Luft sind, als 3D-Flugzeuge auf dem Globus: an ihrer
 * Position, in Flugrichtung gedreht und umso höher über der Erde, je höher sie wirklich fliegen.
 *
 * <p>Die Daten kommen live von OpenSky (über {@link LiveFlugzeuge}) und werden regelmäßig im
 * Hintergrund neu geladen. Alle Flugzeuge bilden zusammen ein einziges 3D-Objekt, damit auch
 * mehrere Tausend flüssig laufen. Die Form kommt aus {@link FlugzeugModell}.
 *
 * <p>Benutzung: zur Gruppe hinzufügen, die sich mit der Erde dreht:
 * <pre>
 *   root.getChildren().add(new FlugzeugEbene(earthRadius));
 * </pre>
 */
public class FlugzeugEbene extends Group {

    // ---- Einstellungen -------------------------------------------------------------------

    /** Alle wie viele Sekunden neu geladen wird. OpenSky erlaubt ohne Konto nur begrenzt viele Abfragen pro Tag. */
    private static final int INTERVALL_SEKUNDEN = 60;

    /** true = ganze Welt, false = nur Deutschland (kostet bei OpenSky weniger Abfrage-Guthaben). */
    private static final boolean WELTWEIT = true;

    /** Länge eines Flugzeugs von Nase bis Heck (Erdradius = 6371). */
    private static final double MODELL_LAENGE = 60;

    /** Abstand zur Erdoberfläche bei Flughöhe 0 (über den Küstenlinien-Punkten bei +25). */
    private static final double MINDEST_HOEHE = 40;

    /** Zusätzlicher Abstand pro Kilometer Flughöhe; 15 heißt: 12 km Flughöhe = 180 höher. */
    private static final double HOEHE_PRO_KM = 15;

    /** true = Farbe nach Flughöhe (grün tief, gelb mittel, rot hoch), false = überall {@link #FARBE}. */
    private static final boolean FARBE_NACH_HOEHE = true;

    /** Farbe, wenn {@link #FARBE_NACH_HOEHE} aus ist. */
    private static final Color FARBE = Color.GOLD;

    /** Ab dieser Höhe ist die Farbe ganz rot. */
    private static final double FARBE_MAX_HOEHE_METER = 12500;

    /** Bei einer eigenen flugzeug.obj: in welche Achse der Datei die Nase zeigt und welche oben ist. */
    private static final String OBJ_VORNE = "+Z";
    private static final String OBJ_OBEN = "+Y";

    // ----------------------------------------------------------------------------------------

    private static final int FARBSTUFEN = 256;

    private final double erdradius;
    private final FlugzeugModell modell = FlugzeugModell.laden(OBJ_VORNE, OBJ_OBEN);
    private final MeshView flugzeuge = new MeshView();
    private final LiveFlugzeuge live = new LiveFlugzeuge();

    public FlugzeugEbene(double erdradius) {
        this.erdradius = erdradius;

        PhongMaterial material = new PhongMaterial(FARBE_NACH_HOEHE ? Color.WHITE : FARBE);
        if (FARBE_NACH_HOEHE) {
            material.setDiffuseMap(farbverlauf());
        }
        flugzeuge.setMaterial(material);
        flugzeuge.setCullFace(CullFace.NONE);
        getChildren().add(flugzeuge);

        // Im Hintergrund laden, damit das Fenster nicht hängt. Daemon: endet mit dem Programm.
        ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "Flugdaten");
            thread.setDaemon(true);
            return thread;
        });
        timer.scheduleWithFixedDelay(this::aktualisieren, 0, INTERVALL_SEKUNDEN, TimeUnit.SECONDS);
    }

    /** Lädt die aktuellen Flugzeuge und ersetzt das 3D-Objekt. Läuft im Hintergrund-Thread. */
    private void aktualisieren() {
        String zeit = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        try {
            List<LiveFlugzeug> alle = WELTWEIT ? live.weltweit() : live.ueberDeutschland();
            List<LiveFlugzeug> inDerLuft = LiveFlugzeuge.inDerLuft(alle);
            long dreiecke = (long) inDerLuft.size() * modell.anzahlDreiecke();
            if (dreiecke > 3_000_000) {
                System.out.println("[Flugdaten] Achtung: " + dreiecke + " Dreiecke, das kann ruckeln. "
                        + "Einfacheres Modell nehmen oder WELTWEIT = false setzen.");
            }
            TriangleMesh mesh = baueMesh(inDerLuft, modell, erdradius);
            Platform.runLater(() -> flugzeuge.setMesh(mesh)); // Szene nur im JavaFX-Thread ändern
            System.out.println("[Flugdaten " + zeit + "] " + inDerLuft.size() + " Flugzeuge auf dem Globus");
        } catch (FlightApiException e) {
            System.out.println("[Flugdaten " + zeit + "] nicht geladen: " + e.getMessage());
        } catch (RuntimeException e) {
            // abfangen, sonst würde der Timer stehen bleiben
            System.out.println("[Flugdaten " + zeit + "] Fehler: " + e);
        }
    }

    /** Flughöhe in Metern: barometrisch, sonst GPS, sonst 0. */
    static double flughoehe(LiveFlugzeug f) {
        Double h = f.hoeheMeter() != null ? f.hoeheMeter() : f.geoHoeheMeter();
        return h == null ? 0 : Math.max(0, h);
    }

    /** Abstand vom Erdmittelpunkt, an dem ein Flugzeug gezeichnet wird. */
    static double radiusFuer(LiveFlugzeug f, double erdradius) {
        return erdradius + MINDEST_HOEHE + flughoehe(f) / 1000 * HOEHE_PRO_KM;
    }

    /** Kopiert das Modell für jedes Flugzeug an seine Position, gedreht in Flugrichtung, in ein Mesh. */
    static TriangleMesh baueMesh(List<LiveFlugzeug> liste, FlugzeugModell modell, double erdradius) {
        LatLon umrechnung = new LatLon();
        int modellPunkte = modell.anzahlPunkte();
        int modellDreiecke = modell.anzahlDreiecke();

        float[] punkte = new float[liste.size() * modellPunkte * 3];
        float[] texturen = new float[liste.size() * 2];
        int[] flaechen = new int[liste.size() * modellDreiecke * 6];
        int p = 0;
        int t = 0;
        int f = 0;
        int nummer = 0;

        for (LiveFlugzeug flugzeug : liste) {
            if (!flugzeug.hatPosition()) {
                continue;
            }
            double lat = Math.toRadians(flugzeug.breitengrad());
            double lon = Math.toRadians(flugzeug.laengengrad());
            Point3D mitte = umrechnung.geoToPoint(flugzeug.breitengrad(), flugzeug.laengengrad(),
                    radiusFuer(flugzeug, erdradius));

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

            int ersterPunkt = nummer * modellPunkte;
            for (int i = 0; i < modellPunkte; i++) {
                double v = modell.punkte[i * 3] * MODELL_LAENGE;
                double r = modell.punkte[i * 3 + 1] * MODELL_LAENGE;
                double o = modell.punkte[i * 3 + 2] * MODELL_LAENGE;
                punkte[p++] = (float) (mitte.getX() + vorne[0] * v + rechts[0] * r + oben[0] * o);
                punkte[p++] = (float) (mitte.getY() + vorne[1] * v + rechts[1] * r + oben[1] * o);
                punkte[p++] = (float) (mitte.getZ() + vorne[2] * v + rechts[2] * r + oben[2] * o);
            }

            // Farbe über die Textur: Position im Farbverlauf = Flughöhe
            double anteil = Math.min(1, flughoehe(flugzeug) / FARBE_MAX_HOEHE_METER);
            texturen[t++] = (float) ((Math.round(anteil * (FARBSTUFEN - 1)) + 0.5) / FARBSTUFEN);
            texturen[t++] = 0.5f;

            for (int i = 0; i < modellDreiecke * 3; i++) {
                flaechen[f++] = ersterPunkt + modell.dreiecke[i];
                flaechen[f++] = nummer;
            }
            nummer++;
        }

        TriangleMesh mesh = new TriangleMesh();
        mesh.getPoints().addAll(punkte, 0, p);
        mesh.getTexCoords().addAll(texturen, 0, t);
        mesh.getFaces().addAll(flaechen, 0, f);
        return mesh;
    }

    /** Farbverlauf von Grün (Boden) über Gelb zu Rot (Reiseflughöhe). */
    private static WritableImage farbverlauf() {
        WritableImage bild = new WritableImage(FARBSTUFEN, 1);
        PixelWriter stift = bild.getPixelWriter();
        for (int x = 0; x < FARBSTUFEN; x++) {
            double anteil = x / (double) (FARBSTUFEN - 1);
            stift.setColor(x, 0, Color.hsb(120 * (1 - anteil), 0.9, 1.0));
        }
        return bild;
    }
}
