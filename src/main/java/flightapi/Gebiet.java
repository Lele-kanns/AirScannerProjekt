package flightapi;

/**
 * Vordefinierte Gebiete für die Abfrage bei OpenSky. Kleinere Gebiete kosten weniger
 * Abfrage-Guthaben: bis 25 Quadratgrad 1, bis 100 2, bis 400 3, darüber (und weltweit) 4.
 *
 * @see LiveFlugzeuge#imGebiet(Gebiet)
 */
public enum Gebiet {
    WELT("Ganze Welt", -90, -180, 90, 180),
    EUROPA("Europa", 34, -25, 72, 45),
    DEUTSCHLAND("Deutschland", 47.2, 5.8, 55.1, 15.1),
    NORDAMERIKA("Nordamerika", 14, -170, 72, -50),
    SUEDAMERIKA("Südamerika", -56, -92, 14, -30),
    AFRIKA("Afrika", -36, -20, 38, 55),
    ASIEN("Asien", -11, 45, 56, 150),
    OZEANIEN("Ozeanien", -50, 110, 0, 180);

    private final String anzeige;
    public final double breiteMin;
    public final double laengeMin;
    public final double breiteMax;
    public final double laengeMax;

    Gebiet(String anzeige, double breiteMin, double laengeMin, double breiteMax, double laengeMax) {
        this.anzeige = anzeige;
        this.breiteMin = breiteMin;
        this.laengeMin = laengeMin;
        this.breiteMax = breiteMax;
        this.laengeMax = laengeMax;
    }

    /** true, wenn der Punkt im Gebiet liegt. */
    public boolean enthaelt(double breite, double laenge) {
        return breite >= breiteMin && breite <= breiteMax && laenge >= laengeMin && laenge <= laengeMax;
    }

    /** Mitte des Gebiets als {breite, länge}, z. B. zum Hindrehen des Globus. */
    public double[] mitte() {
        return new double[] {(breiteMin + breiteMax) / 2, (laengeMin + laengeMax) / 2};
    }

    /** Abfrage-Guthaben, das eine Abfrage dieses Gebiets bei OpenSky kostet (1 bis 4). */
    public int kosten() {
        if (this == WELT) {
            return 4;
        }
        double flaeche = (breiteMax - breiteMin) * (laengeMax - laengeMin);
        return flaeche <= 25 ? 1 : flaeche <= 100 ? 2 : flaeche <= 400 ? 3 : 4;
    }

    @Override
    public String toString() {
        return anzeige;
    }
}
