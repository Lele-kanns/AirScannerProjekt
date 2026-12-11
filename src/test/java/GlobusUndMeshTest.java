import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import flightapi.LiveFlugzeug;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javafx.geometry.Point3D;
import javafx.scene.shape.TriangleMesh;
import javafx.scene.transform.Rotate;
import org.junit.jupiter.api.Test;

class GlobusUndMeshTest {

    private static final double R = 6371;

    @Test
    void hinDrehenBringtOrtNachVorne() {
        LatLon umrechnung = new LatLon();
        double[][] orte = {{50.03, 8.57}, {40.64, -73.78}, {-33.94, 151.18}, {0, 0}, {0, 180}, {64, -22}};
        for (double[] ort : orte) {
            double[] w = GlobusSteuerung.winkelFuer(ort[0], ort[1]);
            Rotate x = new Rotate(w[0], Rotate.X_AXIS);
            Rotate y = new Rotate(w[1], Rotate.Y_AXIS);
            // Reihenfolge wie root.getTransforms().addAll(rotateX, rotateY): erst y, dann x
            Point3D p = x.transform(y.transform(umrechnung.geoToPoint(ort[0], ort[1], R)));
            assertEquals(0, p.getX(), 1e-6, "x für " + ort[0] + "/" + ort[1]);
            assertEquals(0, p.getY(), 1e-6, "y für " + ort[0] + "/" + ort[1]);
            assertEquals(-R, p.getZ(), 1e-6, "z für " + ort[0] + "/" + ort[1]);
        }
        assertEquals(-170, GlobusSteuerung.kuerzester(190), 1e-9);
        assertEquals(10, GlobusSteuerung.kuerzester(-350), 1e-9);
    }

    @Test
    void vorausrechnenFliegtMitTempoUndKurs() {
        Instant gemeldet = Instant.parse("2026-12-11T12:00:00Z");
        LiveFlugzeug f = new LiveFlugzeug("a", "A1", "X", 50.0, 8.0, 10000.0, 10000.0, false, 900.0, 90.0, 0.0, "1000",
                4, gemeldet, gemeldet, false, 0);
        LiveFlugzeug spaeter = FlugzeugEbene.vorausrechnen(List.of(f), gemeldet.plusSeconds(60)).get(0);
        assertEquals(15, flightapi.Geo.entfernungKm(50, 8, spaeter.breitengrad(), spaeter.laengengrad()), 0.01);
        assertTrue(spaeter.laengengrad() > 8, "nach Osten");
        LiveFlugzeug sehrSpaet = FlugzeugEbene.vorausrechnen(List.of(f), gemeldet.plusSeconds(3600)).get(0);
        assertEquals(45, flightapi.Geo.entfernungKm(50, 8, sehrSpaet.breitengrad(), sehrSpaet.laengengrad()), 0.01,
                "höchstens 180 s voraus");
    }

    /** Jedes Flugzeug im Mesh muss ein positives Volumen haben: sonst zeigen die Außenseiten nach innen (schwarz). */
    @Test
    void dreieckeZeigenNachAussen() {
        Random zufall = new Random(1);
        List<LiveFlugzeug> liste = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            liste.add(new LiveFlugzeug("x" + i, "T" + i, "X", zufall.nextDouble() * 170 - 85, zufall.nextDouble() * 360 - 180,
                    zufall.nextDouble() * 12000, null, false, 800.0, zufall.nextDouble() * 360, 0.0, "1000", 4, null,
                    null, false, 0));
        }
        FlugzeugEbene.Parameter par = new FlugzeugEbene.Parameter(R, 60, 15, FlugzeugEbene.Farbmodus.HOEHE, "x3");
        for (FlugzeugModell modell : List.of(FlugzeugModell.laden("/flugzeug.obj", "+Z", "+Y"),
                FlugzeugModell.laden("/flugzeug_einfach.obj", "+Z", "+Y"), FlugzeugModell.eingebaut())) {
            FlugzeugEbene.Mesh m = FlugzeugEbene.baueMesh(liste, modell, par, true, 1.0);
            TriangleMesh mesh = m.mesh();
            float[] p = mesh.getPoints().toArray(null);
            int[] f = mesh.getFaces().toArray(null);
            int dreieckeProFlugzeug = modell.anzahlDreiecke();
            for (int k = 0; k < liste.size(); k++) {
                double volumen = 0;
                for (int d = k * dreieckeProFlugzeug; d < (k + 1) * dreieckeProFlugzeug; d++) {
                    Point3D a = punkt(p, f[d * 6]);
                    Point3D b = punkt(p, f[d * 6 + 2]);
                    Point3D c = punkt(p, f[d * 6 + 4]);
                    volumen += a.dotProduct(b.crossProduct(c)) / 6;
                }
                assertTrue(volumen > 0, "Flugzeug " + k + " hat Volumen " + volumen);
                // Mitte liegt auf dem richtigen Radius
                LiveFlugzeug fl = liste.get(k);
                Point3D mitte = new Point3D(m.mitten()[k * 3], m.mitten()[k * 3 + 1], m.mitten()[k * 3 + 2]);
                assertEquals(par.radiusFuer(fl.flughoehe()), mitte.magnitude(), 0.01);
            }
            // nur Punkte neu: gleiche Länge, gleiche Werte
            FlugzeugEbene.Mesh nurPunkte = FlugzeugEbene.baueMesh(liste, modell, par, false, 1.0);
            assertEquals(null, nurPunkte.mesh());
            assertEquals(p.length, nurPunkte.punkte().length);
        }
    }

    @Test
    void farbenNachModusUndSonderfaellen() {
        LiveFlugzeug tief = new LiveFlugzeug("a", "A", "X", 0.0, 0.0, 0.0, null, false, 100.0, 0.0, -10.0, "1000", 4,
                null, null, false, 0);
        LiveFlugzeug hoch = new LiveFlugzeug("b", "B", "X", 0.0, 0.0, 13000.0, null, false, 1000.0, 0.0, 10.0, "1000", 4,
                null, null, false, 0);
        LiveFlugzeug notfall = new LiveFlugzeug("c", "C", "X", 0.0, 0.0, 5000.0, null, false, 500.0, 0.0, 0.0, "7600", 4,
                null, null, false, 0);
        assertEquals(0, FlugzeugEbene.texel(tief, FlugzeugEbene.Farbmodus.HOEHE));
        assertEquals(255, FlugzeugEbene.texel(hoch, FlugzeugEbene.Farbmodus.HOEHE));
        assertEquals(255, FlugzeugEbene.texel(hoch, FlugzeugEbene.Farbmodus.GESCHWINDIGKEIT));
        assertTrue(FlugzeugEbene.texel(tief, FlugzeugEbene.Farbmodus.STEIGRATE) < 128);
        assertTrue(FlugzeugEbene.texel(hoch, FlugzeugEbene.Farbmodus.STEIGRATE) > 128);
        assertEquals(256, FlugzeugEbene.texel(notfall, FlugzeugEbene.Farbmodus.HOEHE));
        assertEquals("SW", Oberflaeche.himmelsrichtung(225));
        assertEquals("N", Oberflaeche.himmelsrichtung(359));
        assertEquals("Keine Verbindung zu opensky-network.org", Oberflaeche.kurz(
                "Keine Verbindung zu opensky-network.org: java.net.http.HttpConnectTimeoutException: HTTP connect timed out (Proxy: [DIRECT])"));
        assertEquals("OpenSky: HTTP 500", Oberflaeche.kurz("OpenSky: HTTP 500"));
    }

    private static Point3D punkt(float[] p, int i) {
        return new Point3D(p[i * 3], p[i * 3 + 1], p[i * 3 + 2]);
    }
}
