import flightapi.FlightApiException;
import flightapi.LiveFlugzeug;
import flightapi.LiveFlugzeuge;
import javafx.application.Platform;
import javafx.geometry.Point3D;
import javafx.scene.Group;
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
 * Zeigt alle Flugzeuge, die gerade in der Luft sind, als Punkte auf dem Globus.
 *
 * <p>Die Daten kommen live von OpenSky (über {@link LiveFlugzeuge}) und werden regelmäßig im
 * Hintergrund neu geladen. Alle Punkte bilden zusammen ein einziges 3D-Objekt, damit auch
 * mehrere Tausend Flugzeuge flüssig laufen.
 *
 * <p>Benutzung: zur Gruppe hinzufügen, die sich mit der Erde dreht:
 * <pre>
 *   root.getChildren().add(new FlugzeugPunkte(earthRadius));
 * </pre>
 */
public class FlugzeugPunkte extends Group {

    /** Alle wie viele Sekunden neu geladen wird. OpenSky erlaubt ohne Konto nur begrenzt viele Abfragen pro Tag. */
    private static final int INTERVALL_SEKUNDEN = 60;

    /** true = ganze Welt, false = nur Deutschland (kostet bei OpenSky weniger Abfrage-Guthaben). */
    private static final boolean WELTWEIT = true;

    /** Wie weit die Punkte über der Erdoberfläche schweben (über den Küstenlinien-Punkten bei +25). */
    private static final double HOEHE_UEBER_ERDE = 40;

    /** Größe eines Punktes. */
    private static final float PUNKT_GROESSE = 15;

    private static final Color FARBE = Color.RED;

    private final double radius;
    private final MeshView punkte = new MeshView();
    private final LiveFlugzeuge live = new LiveFlugzeuge();

    public FlugzeugPunkte(double erdradius) {
        this.radius = erdradius + HOEHE_UEBER_ERDE;

        punkte.setMaterial(new PhongMaterial(FARBE));
        punkte.setCullFace(CullFace.NONE);
        getChildren().add(punkte);

        // Im Hintergrund laden, damit das Fenster nicht hängt. Daemon: endet mit dem Programm.
        ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "Flugdaten");
            thread.setDaemon(true);
            return thread;
        });
        timer.scheduleWithFixedDelay(this::aktualisieren, 0, INTERVALL_SEKUNDEN, TimeUnit.SECONDS);
    }

    /** Lädt die aktuellen Flugzeuge und ersetzt die Punkte. Läuft im Hintergrund-Thread. */
    private void aktualisieren() {
        String zeit = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        try {
            List<LiveFlugzeug> alle = WELTWEIT ? live.weltweit() : live.ueberDeutschland();
            List<LiveFlugzeug> inDerLuft = LiveFlugzeuge.inDerLuft(alle);
            TriangleMesh mesh = baueMesh(inDerLuft, radius);
            Platform.runLater(() -> punkte.setMesh(mesh)); // Szene nur im JavaFX-Thread ändern
            System.out.println("[Flugdaten " + zeit + "] " + inDerLuft.size() + " Flugzeuge auf dem Globus");
        } catch (FlightApiException e) {
            System.out.println("[Flugdaten " + zeit + "] nicht geladen: " + e.getMessage());
        } catch (RuntimeException e) {
            // abfangen, sonst würde der Timer stehen bleiben
            System.out.println("[Flugdaten " + zeit + "] Fehler: " + e);
        }
    }

    /** Ein kleines Oktaeder (Doppelpyramide) pro Flugzeug, alle in einem Mesh. */
    static TriangleMesh baueMesh(List<LiveFlugzeug> flugzeuge, double radius) {
        LatLon umrechnung = new LatLon();
        TriangleMesh mesh = new TriangleMesh();
        mesh.getTexCoords().addAll(0, 0);

        float[] ecken = new float[flugzeuge.size() * 6 * 3];
        int[] flaechen = new int[flugzeuge.size() * 8 * 6];
        int e = 0;
        int f = 0;
        int nummer = 0;
        for (LiveFlugzeug flugzeug : flugzeuge) {
            if (!flugzeug.hatPosition()) {
                continue;
            }
            Point3D p = umrechnung.geoToPoint(flugzeug.breitengrad(), flugzeug.laengengrad(), radius);
            float x = (float) p.getX();
            float y = (float) p.getY();
            float z = (float) p.getZ();
            float s = PUNKT_GROESSE;
            float[] punkt = {
                x + s, y, z,   x - s, y, z,   // 0, 1
                x, y + s, z,   x, y - s, z,   // 2, 3
                x, y, z + s,   x, y, z - s,   // 4, 5
            };
            System.arraycopy(punkt, 0, ecken, e, punkt.length);
            e += punkt.length;

            int b = nummer * 6;
            int[][] dreiecke = {
                {0, 2, 4}, {2, 1, 4}, {1, 3, 4}, {3, 0, 4},
                {2, 0, 5}, {1, 2, 5}, {3, 1, 5}, {0, 3, 5},
            };
            for (int[] d : dreiecke) {
                flaechen[f++] = b + d[0];
                flaechen[f++] = 0;
                flaechen[f++] = b + d[1];
                flaechen[f++] = 0;
                flaechen[f++] = b + d[2];
                flaechen[f++] = 0;
            }
            nummer++;
        }
        mesh.getPoints().addAll(ecken, 0, e);
        mesh.getFaces().addAll(flaechen, 0, f);
        return mesh;
    }
}
