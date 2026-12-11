package flightapi;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class KonsoleTest {

    @Test
    void optionenWieFlightsNow() {
        Konsole.Optionen o = Konsole.Optionen.lesen(new String[] {"--world", "--callsign", "DLH", "--min-alt", "10000",
            "--sort", "speed", "--all", "--limit", "5", "--enrich", "--box", "50", "8", "51", "9"});
        assertTrue(o.welt);
        assertTrue(o.anreichern);
        assertEquals(5, o.limit);
        assertArrayEquals(new double[] {50, 8, 51, 9}, o.box);
        assertEquals("DLH", o.filter.rufzeichenAnfang());
        assertEquals(10000.0, o.filter.minHoeheMeter());
        assertEquals(FlugFilter.Sortierung.GESCHWINDIGKEIT, o.filter.sortierung());
        assertEquals(FlugFilter.Wo.ALLE, o.filter.wo());
        assertThrows(IllegalArgumentException.class, () -> Konsole.Optionen.lesen(new String[] {"--quatsch"}));
        assertThrows(IllegalArgumentException.class, () -> Konsole.Optionen.lesen(new String[] {"--limit"}));
    }

    @Test
    void detailZeilenMitNotfallUndAnreicherung() {
        LiveFlugzeug f = LiveFlugzeug.aus(Json.parse(LiveFlugzeugTest.ZUSTAND));
        FlugzeugInfo info = new FlugzeugInfo("A350 941", "A359", "Airbus", "D-AIXA", "Lufthansa", "Germany", null, null);
        List<String[]> zeilen = Konsole.zeilen(f, Optional.of(info), Optional.empty(), true);
        String alles = String.join("\n", zeilen.stream().map(z -> z[0] + ": " + z[1]).toList());
        assertTrue(alles.contains("Transponder (Squawk): 7700  !! Notfall !!"), alles);
        assertTrue(alles.contains("Flugzeugtyp: Airbus A350 941 (A359)"), alles);
        assertTrue(alles.contains("Positionsquelle: MLAT"), alles);
        assertTrue(alles.contains("Ziel: -"), alles);
    }
}
