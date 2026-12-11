import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.scene.transform.Rotate;
import javafx.util.Duration;

/**
 * Dreht den Globus so, dass ein bestimmter Ort vorne in der Bildmitte liegt (dort, wo die Kamera
 * hinschaut). Benutzt dieselben beiden Drehungen wie das Ziehen mit der Maus in
 * {@link MyApplication}.
 */
final class GlobusSteuerung {

    private final Rotate drehungX;
    private final Rotate drehungY;
    private Timeline laufend;

    GlobusSteuerung(Rotate drehungX, Rotate drehungY) {
        this.drehungX = drehungX;
        this.drehungY = drehungY;
    }

    /**
     * Winkel {x, y} für die beiden Drehungen, damit der Ort vorne liegt. Die Erde wird erst um die
     * Y-Achse (Länge), dann um die X-Achse (Breite) gedreht; vorne ist der Punkt (0, 0, -Erdradius).
     */
    static double[] winkelFuer(double breite, double laenge) {
        return new double[] {breite, laenge + 180};
    }

    /** Ort nach vorne drehen; {@code sekunden} = 0 heißt sofort. */
    void hinDrehen(double breite, double laenge, double sekunden) {
        double[] ziel = winkelFuer(breite, laenge);
        // um die Y-Achse den kürzeren Weg nehmen
        double y = drehungY.getAngle() + kuerzester(ziel[1] - drehungY.getAngle());
        double x = ziel[0];
        if (laufend != null) {
            laufend.stop();
        }
        if (sekunden <= 0) {
            drehungX.setAngle(x);
            drehungY.setAngle(y);
            return;
        }
        laufend = new Timeline(new KeyFrame(Duration.seconds(sekunden),
                new KeyValue(drehungX.angleProperty(), x, Interpolator.EASE_BOTH),
                new KeyValue(drehungY.angleProperty(), y, Interpolator.EASE_BOTH)));
        laufend.play();
    }

    /** Laufende Drehung abbrechen (z. B. wenn mit der Maus gezogen wird). */
    void anhalten() {
        if (laufend != null) {
            laufend.stop();
        }
    }

    /** Winkel in den Bereich -180 bis 180 bringen. */
    static double kuerzester(double winkel) {
        double w = (winkel + 180) % 360;
        if (w < 0) {
            w += 360;
        }
        return w - 180;
    }
}
