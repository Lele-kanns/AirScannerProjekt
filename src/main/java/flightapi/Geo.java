package flightapi;

/**
 * Rechnen auf der Erdkugel: Entfernungen, Kurse und Punkte auf dem Großkreis (kürzester Weg
 * zwischen zwei Orten). Alle Winkel in Grad, Entfernungen in Kilometern.
 */
public final class Geo {

    /** Mittlerer Erdradius in Kilometern. */
    public static final double ERDRADIUS_KM = 6371.0;

    private Geo() {
    }

    /** Entfernung zwischen zwei Punkten in km (Haversine-Formel). */
    public static double entfernungKm(double breite1, double laenge1, double breite2, double laenge2) {
        double p1 = Math.toRadians(breite1);
        double p2 = Math.toRadians(breite2);
        double dp = p2 - p1;
        double dl = Math.toRadians(laenge2 - laenge1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * ERDRADIUS_KM * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    /** Kurs von Punkt 1 nach Punkt 2 in Grad (0 = Norden, 90 = Osten). */
    public static double kurs(double breite1, double laenge1, double breite2, double laenge2) {
        double p1 = Math.toRadians(breite1);
        double p2 = Math.toRadians(breite2);
        double dl = Math.toRadians(laenge2 - laenge1);
        double y = Math.sin(dl) * Math.cos(p2);
        double x = Math.cos(p1) * Math.sin(p2) - Math.sin(p1) * Math.cos(p2) * Math.cos(dl);
        return (Math.toDegrees(Math.atan2(y, x)) + 360) % 360;
    }

    /** Punkt, den man von (breite, laenge) aus mit diesem Kurs nach {@code km} Kilometern erreicht: {breite, länge}. */
    public static double[] ziel(double breite, double laenge, double kursGrad, double km) {
        double d = km / ERDRADIUS_KM;
        double p1 = Math.toRadians(breite);
        double l1 = Math.toRadians(laenge);
        double k = Math.toRadians(kursGrad);
        double p2 = Math.asin(Math.sin(p1) * Math.cos(d) + Math.cos(p1) * Math.sin(d) * Math.cos(k));
        double l2 = l1 + Math.atan2(Math.sin(k) * Math.sin(d) * Math.cos(p1), Math.cos(d) - Math.sin(p1) * Math.sin(p2));
        return new double[] {Math.toDegrees(p2), normalisiereLaenge(Math.toDegrees(l2))};
    }

    /**
     * Punkt auf dem Großkreis zwischen zwei Orten: {@code anteil} 0 = Start, 1 = Ziel. Ergebnis {breite, länge}.
     */
    public static double[] zwischen(double breite1, double laenge1, double breite2, double laenge2, double anteil) {
        double p1 = Math.toRadians(breite1);
        double l1 = Math.toRadians(laenge1);
        double p2 = Math.toRadians(breite2);
        double l2 = Math.toRadians(laenge2);
        double d = entfernungKm(breite1, laenge1, breite2, laenge2) / ERDRADIUS_KM;
        if (d < 1e-9) {
            return new double[] {breite1, laenge1};
        }
        double a = Math.sin((1 - anteil) * d) / Math.sin(d);
        double b = Math.sin(anteil * d) / Math.sin(d);
        double x = a * Math.cos(p1) * Math.cos(l1) + b * Math.cos(p2) * Math.cos(l2);
        double y = a * Math.cos(p1) * Math.sin(l1) + b * Math.cos(p2) * Math.sin(l2);
        double z = a * Math.sin(p1) + b * Math.sin(p2);
        return new double[] {Math.toDegrees(Math.atan2(z, Math.hypot(x, y))), Math.toDegrees(Math.atan2(y, x))};
    }

    /** Länge in den Bereich -180 bis 180 bringen. */
    public static double normalisiereLaenge(double laenge) {
        double l = (laenge + 180) % 360;
        if (l < 0) {
            l += 360;
        }
        return l - 180;
    }
}
