package flightapi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class DemoUndGebietTest {

    private final DemoVerkehr demo = new DemoVerkehr(800);

    @Test
    void flugzeugeBewegenSich() {
        Instant jetzt = Instant.parse("2026-12-11T12:00:00Z");
        Map<String, LiveFlugzeug> vorher = demo.flugzeuge(jetzt).stream()
                .collect(Collectors.toMap(LiveFlugzeug::icao24, Function.identity()));
        List<LiveFlugzeug> nachher = demo.flugzeuge(jetzt.plusSeconds(60));
        assertEquals(demo.anzahl(), nachher.size());
        int bewegt = 0;
        for (LiveFlugzeug f : nachher) {
            assertTrue(f.hatPosition());
            assertTrue(Math.abs(f.breitengrad()) <= 90 && Math.abs(f.laengengrad()) <= 180);
            LiveFlugzeug alt = vorher.get(f.icao24());
            if (!f.aufBoden() && !alt.aufBoden()) {
                double km = Geo.entfernungKm(alt.breitengrad(), alt.laengengrad(), f.breitengrad(), f.laengengrad());
                // in 60 s höchstens ~15 km (900 km/h)
                assertTrue(km < 16, f.rufzeichen() + " " + km);
                if (km > 1) {
                    bewegt++;
                }
            }
        }
        assertTrue(bewegt > demo.anzahl() / 2, "die meisten fliegen");
        assertTrue(nachher.stream().anyMatch(LiveFlugzeug::aufBoden), "einige stehen am Boden");
        assertTrue(nachher.stream().anyMatch(LiveFlugzeug::notfall), "ein Notfall ist dabei");
    }

    @Test
    void kursZeigtZumZiel() {
        LiveFlugzeug f = demo.flugzeuge(Instant.parse("2026-12-11T12:00:00Z")).stream()
                .filter(x -> !x.aufBoden()).findFirst().orElseThrow();
        FlugRoute r = demo.route(f.rufzeichen()).orElseThrow();
        double soll = Geo.kurs(f.breitengrad(), f.laengengrad(), r.ziel().breitengrad(), r.ziel().laengengrad());
        double diff = Math.abs(((f.kursGrad() - soll) + 540) % 360 - 180);
        assertTrue(diff < 2, "Kurs " + f.kursGrad() + " statt " + soll);
        assertTrue(demo.info(f.icao24()).isPresent());
        assertNotEquals(r.start().iata(), r.ziel().iata());
    }

    @Test
    void gebiete() {
        assertEquals(4, Gebiet.WELT.kosten());
        assertEquals(2, Gebiet.DEUTSCHLAND.kosten());
        assertEquals(4, Gebiet.EUROPA.kosten());
        assertTrue(Gebiet.DEUTSCHLAND.enthaelt(50.03, 8.57));
        assertTrue(!Gebiet.DEUTSCHLAND.enthaelt(40.6, -73.7));
        assertTrue(Gebiet.WELT.enthaelt(-89, 179));
        assertEquals(51.15, Gebiet.DEUTSCHLAND.mitte()[0], 1e-9);
    }
}
