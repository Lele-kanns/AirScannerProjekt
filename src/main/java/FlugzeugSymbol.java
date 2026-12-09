import javafx.scene.DepthTest;
import javafx.scene.Group;
import javafx.scene.paint.Color;
import javafx.scene.shape.Polygon;
import javafx.scene.transform.Affine;

/** Kleines, flaches Flugzeugsymbol für eine Kugel mit Radius 100. */
public class FlugzeugSymbol extends Group {
    private static final double STANDARD_RADIUS = 104;

    private final Group symbol = new Group();
    private final Affine oberflaechenPosition = new Affine();
    private final double radius;

    /** Erstellt ein Symbol mit der Standardgröße und -farbe. */
    public FlugzeugSymbol() {
        this(1.0, Color.GOLD, STANDARD_RADIUS);
    }

    /** Größe relativ zum Standardsymbol und gewünschte Farbe. */
    public FlugzeugSymbol(double groesse, Color farbe, double radius) {
        if (groesse <= 0 || radius <= 0 || farbe == null) {
            throw new IllegalArgumentException(
                    "Größe, Radius und Farbe müssen gültig sein."
            );
        }

        this.radius = radius;

        // Draufsicht: Nase zeigt nach oben. Das Symbol ist 35 % kleiner.
        Polygon silhouette = new Polygon(
                0.0, -3.2,  0.45, -2.6,  0.65, -0.9,
                2.7,  0.7,  2.7,  1.4,   0.65,  0.8,
                0.55, 2.0,  1.3,  2.7,   1.3,  3.1,
                0.0,  2.7, -1.3,  3.1,  -1.3,  2.7,
                -0.55, 2.0, -0.65,  0.8,  -2.7,  1.4,
                -2.7,  0.7, -0.65, -0.9, -0.45, -2.6
        );

        silhouette.setFill(farbe);
        silhouette.setStroke(Color.rgb(70, 45, 0));
        silhouette.setStrokeWidth(0.16);

        symbol.getChildren().add(silhouette);

        double kleinereGroesse = groesse * 0.65;
        symbol.setScaleX(kleinereGroesse);
        symbol.setScaleY(kleinereGroesse);

        getChildren().add(symbol);
        getTransforms().add(oberflaechenPosition);
        setDepthTest(DepthTest.ENABLE);
    }

    /** Setzt die Position auf der Kugel (Grad Nord und Grad Ost). */
    public void setzePosition(double breitengrad, double laengengrad) {
        double lat = Math.toRadians(breitengrad);
        double lon = Math.toRadians(laengengrad);
        double sinLat = Math.sin(lat);
        double cosLat = Math.cos(lat);
        double sinLon = Math.sin(lon);
        double cosLon = Math.cos(lon);

        // Lokales X zeigt nach Osten, lokales Y nach Süden.
        // Die flache Symbolfläche liegt tangential zur Kugeloberfläche.
        oberflaechenPosition.setToTransform(
                cosLon, sinLat * sinLon, -cosLat * sinLon, radius * cosLat * sinLon,
                0,      cosLat,          sinLat,           -radius * sinLat,
                sinLon, -sinLat * cosLon, cosLat * cosLon, -radius * cosLat * cosLon
        );
    }

    /** Kurs in Grad: 0 = Norden, 90 = Osten. */
    public void setzeKurs(double grad) {
        symbol.setRotate(grad);
    }
}