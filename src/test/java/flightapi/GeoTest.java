package flightapi;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class GeoTest {

    @Test
    void entfernungFrankfurtNewYork() {
        // FRA (50.0333, 8.5706) – JFK (40.6413, -73.7781): etwa 6.200 km
        assertEquals(6200, Geo.entfernungKm(50.0333, 8.5706, 40.6413, -73.7781), 30);
        assertEquals(0, Geo.entfernungKm(10, 20, 10, 20), 1e-9);
    }

    @Test
    void kursHimmelsrichtungen() {
        assertEquals(0, Geo.kurs(0, 0, 10, 0), 1e-6);
        assertEquals(90, Geo.kurs(0, 0, 0, 10), 1e-6);
        assertEquals(180, Geo.kurs(10, 0, 0, 0), 1e-6);
        assertEquals(270, Geo.kurs(0, 10, 0, 0), 1e-6);
    }

    @Test
    void zielUndZurueck() {
        double[] p = Geo.ziel(50, 8, 45, 500);
        assertEquals(500, Geo.entfernungKm(50, 8, p[0], p[1]), 0.01);
        double[] ueberDatumsgrenze = Geo.ziel(0, 179, 90, 300);
        assertEquals(-178.3, ueberDatumsgrenze[1], 0.1);
    }

    @Test
    void zwischenpunkte() {
        double[] start = Geo.zwischen(50, 8, 40, -73, 0);
        double[] ende = Geo.zwischen(50, 8, 40, -73, 1);
        double[] mitte = Geo.zwischen(50, 8, 40, -73, 0.5);
        assertEquals(50, start[0], 1e-9);
        assertEquals(8, start[1], 1e-9);
        assertEquals(40, ende[0], 1e-9);
        assertEquals(-73, ende[1], 1e-9);
        double ganz = Geo.entfernungKm(50, 8, 40, -73);
        assertEquals(ganz / 2, Geo.entfernungKm(50, 8, mitte[0], mitte[1]), 0.01);
        assertEquals(ganz / 2, Geo.entfernungKm(mitte[0], mitte[1], 40, -73), 0.01);
    }

    @Test
    void laengeNormalisieren() {
        assertEquals(-170, Geo.normalisiereLaenge(190), 1e-9);
        assertEquals(170, Geo.normalisiereLaenge(-190), 1e-9);
        assertEquals(0, Geo.normalisiereLaenge(360), 1e-9);
    }
}
