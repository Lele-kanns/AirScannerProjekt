import flightapi.FlugRoute;
import flightapi.Flughafen;
import flightapi.Geo;
import flightapi.LiveFlugzeug;
import javafx.geometry.Point3D;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.paint.Color;
import javafx.scene.paint.PhongMaterial;
import javafx.scene.shape.Cylinder;
import javafx.scene.shape.Sphere;
import javafx.scene.transform.Rotate;
import java.util.ArrayList;
import java.util.List;

/**
 * Zeichnet für das ausgewählte Flugzeug: die bisherige Flugspur, die Route vom Start über das
 * Flugzeug zum Ziel (Großkreis, also der kürzeste Weg auf der Kugel), die beiden Flughäfen und
 * ein Lot vom Flugzeug auf die Erdoberfläche.
 */
public class RoutenEbene extends Group {

    static final Color FARBE_SPUR = Color.web("#ff9f1c");
    static final Color FARBE_GEFLOGEN = Color.web("#33e1ff");
    static final Color FARBE_NOCH = Color.web("#ffffff");
    static final Color FARBE_START = Color.web("#2ecc71");
    static final Color FARBE_ZIEL = Color.web("#ff4d6d");

    private static final int ABSCHNITTE = 48;

    private final double erdradius;
    private final LatLon umrechnung = new LatLon();
    private boolean spurZeigen = true;
    private boolean routeZeigen = true;

    public RoutenEbene(double erdradius) {
        this.erdradius = erdradius;
        setMouseTransparent(true);
    }

    public void setSpurZeigen(boolean an) {
        spurZeigen = an;
    }

    public void setRouteZeigen(boolean an) {
        routeZeigen = an;
    }

    public void leeren() {
        getChildren().clear();
    }

    /**
     * Zeichnet alles neu.
     *
     * @param f     das Flugzeug an seiner aktuellen Position
     * @param route Route von adsbdb, kann null sein
     * @param spur  gemerkte Positionen {breite, länge, höhe}, älteste zuerst
     * @param ebene für die Höhe, in der Flugzeuge gezeichnet werden
     * @param dicke Linienstärke (wächst mit dem Abstand der Kamera)
     */
    public void zeigen(LiveFlugzeug f, FlugRoute route, List<double[]> spur, FlugzeugEbene ebene, double dicke) {
        List<Node> neu = new ArrayList<>();
        double flugRadius = ebene.radiusFuer(f.flughoehe());
        Point3D hier = punkt(f.breitengrad(), f.laengengrad(), flugRadius);

        // Lot auf die Erde
        neu.add(linie(punkt(f.breitengrad(), f.laengengrad(), erdradius + 2), hier, FARBE_GEFLOGEN, dicke * 0.6));

        if (spurZeigen && !spur.isEmpty()) {
            List<Point3D> punkte = new ArrayList<>();
            for (double[] p : spur) {
                punkte.add(punkt(p[0], p[1], ebene.radiusFuer(p[2])));
            }
            punkte.add(hier);
            neu.addAll(polylinie(punkte, FARBE_SPUR, dicke, false));
        }

        if (routeZeigen && route != null) {
            Flughafen start = route.start();
            Flughafen ziel = route.ziel();
            if (start != null && start.hatPosition()) {
                neu.add(flughafen(start, FARBE_START, dicke));
                neu.addAll(polylinie(bogen(start.breitengrad(), start.laengengrad(), erdradius + 20,
                        f.breitengrad(), f.laengengrad(), flugRadius), FARBE_GEFLOGEN, dicke * 0.7, false));
            }
            if (ziel != null && ziel.hatPosition()) {
                neu.add(flughafen(ziel, FARBE_ZIEL, dicke));
                neu.addAll(polylinie(bogen(f.breitengrad(), f.laengengrad(), flugRadius,
                        ziel.breitengrad(), ziel.laengengrad(), erdradius + 20), FARBE_NOCH, dicke * 0.7, true));
            }
        }
        getChildren().setAll(neu);
    }

    /** Punkte auf dem Großkreis; die Höhe geht gleichmäßig von radius1 zu radius2. */
    private List<Point3D> bogen(double b1, double l1, double radius1, double b2, double l2, double radius2) {
        double km = Geo.entfernungKm(b1, l1, b2, l2);
        int n = Math.max(2, Math.min(ABSCHNITTE, (int) (km / 50)));
        List<Point3D> punkte = new ArrayList<>(n + 1);
        for (int i = 0; i <= n; i++) {
            double anteil = i / (double) n;
            double[] p = Geo.zwischen(b1, l1, b2, l2, anteil);
            // leicht gewölbt, damit die Linie auch bei Radius 20 nicht in die Ländergrenzen taucht
            double r = radius1 + (radius2 - radius1) * anteil + Math.sin(Math.PI * anteil) * Math.min(150, km / 40);
            punkte.add(punkt(p[0], p[1], r));
        }
        return punkte;
    }

    private Node flughafen(Flughafen f, Color farbe, double dicke) {
        Sphere kugel = new Sphere(6 + dicke * 4);
        kugel.setMaterial(leuchtend(farbe));
        Point3D p = punkt(f.breitengrad(), f.laengengrad(), erdradius + 20);
        kugel.setTranslateX(p.getX());
        kugel.setTranslateY(p.getY());
        kugel.setTranslateZ(p.getZ());
        return kugel;
    }

    private List<Node> polylinie(List<Point3D> punkte, Color farbe, double dicke, boolean gestrichelt) {
        List<Node> linien = new ArrayList<>();
        for (int i = 0; i + 1 < punkte.size(); i++) {
            if (gestrichelt && i % 2 == 1) {
                continue;
            }
            linien.add(linie(punkte.get(i), punkte.get(i + 1), farbe, dicke));
        }
        return linien;
    }

    /** Dünner Zylinder von a nach b (wie createConnection in MyApplication). */
    static Node linie(Point3D a, Point3D b, Color farbe, double dicke) {
        Point3D diff = b.subtract(a);
        double laenge = diff.magnitude();
        Cylinder zylinder = new Cylinder(dicke, Math.max(laenge, 0.01), 6);
        zylinder.setMaterial(leuchtend(farbe));
        Point3D mitte = a.midpoint(b);
        zylinder.setTranslateX(mitte.getX());
        zylinder.setTranslateY(mitte.getY());
        zylinder.setTranslateZ(mitte.getZ());
        Point3D yAchse = new Point3D(0, 1, 0);
        Point3D achse = yAchse.crossProduct(diff);
        if (achse.magnitude() > 1e-9 && laenge > 0) {
            double winkel = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, yAchse.dotProduct(diff) / laenge))));
            zylinder.getTransforms().add(new Rotate(winkel, achse));
        }
        return zylinder;
    }

    private static final java.util.Map<Color, PhongMaterial> MATERIALIEN = new java.util.HashMap<>();

    /** Material, das in seiner Farbe selbst leuchtet; eins pro Farbe, wird wiederverwendet. */
    private static PhongMaterial leuchtend(Color farbe) {
        return MATERIALIEN.computeIfAbsent(farbe, RoutenEbene::neuesMaterial);
    }

    private static PhongMaterial neuesMaterial(Color farbe) {
        PhongMaterial m = new PhongMaterial(farbe);
        m.setSpecularColor(Color.TRANSPARENT);
        // Selbstleuchten über eine 1x1-Textur, damit die Linie auch auf der Schattenseite hell ist
        javafx.scene.image.WritableImage bild = new javafx.scene.image.WritableImage(1, 1);
        bild.getPixelWriter().setColor(0, 0, farbe);
        m.setSelfIlluminationMap(bild);
        return m;
    }

    private Point3D punkt(double breite, double laenge, double radius) {
        return umrechnung.geoToPoint(breite, laenge, radius);
    }
}
