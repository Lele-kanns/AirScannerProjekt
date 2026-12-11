package flightapi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class FlugFilterTest {

    static LiveFlugzeug flug(String rufzeichen, String land, double hoehe, double kmh, boolean boden, String squawk) {
        return new LiveFlugzeug(rufzeichen.toLowerCase(), rufzeichen, land, 50.0, 8.0, hoehe, hoehe, boden, kmh, 90.0,
                0.0, squawk, 4, null, null, false, 0);
    }

    private final List<LiveFlugzeug> alle = List.of(
            flug("DLH1", "Germany", 11000, 850, false, "1000"),
            flug("DLH2", "Germany", 3000, 400, false, "7700"),
            flug("BAW3", "United Kingdom", 9000, 900, false, "2000"),
            flug("DLH4", "Germany", 0, 20, true, "1000"));

    private List<String> namen(FlugFilter filter) {
        return filter.anwenden(alle).stream().map(LiveFlugzeug::rufzeichen).toList();
    }

    @Test
    void standardNurInDerLuftHoechsteZuerst() {
        assertEquals(List.of("DLH1", "BAW3", "DLH2"), namen(new FlugFilter()));
        assertTrue(new FlugFilter().istStandard());
    }

    @Test
    void filterWieFlightsNow() {
        assertEquals(List.of("DLH1", "DLH2"), namen(new FlugFilter().rufzeichen("dlh")));
        assertEquals(List.of("BAW3"), namen(new FlugFilter().land("kingdom")));
        assertEquals(List.of("DLH1", "BAW3"), namen(new FlugFilter().minHoehe(5000.0)));
        assertEquals(List.of("DLH2"), namen(new FlugFilter().maxHoehe(5000.0)));
        assertEquals(List.of("BAW3"), namen(new FlugFilter().minGeschwindigkeit(880.0)));
        assertEquals(List.of("DLH4"), namen(new FlugFilter().wo(FlugFilter.Wo.AM_BODEN)));
        assertEquals(4, namen(new FlugFilter().wo(FlugFilter.Wo.ALLE)).size());
        assertEquals(List.of("DLH2"), namen(new FlugFilter().nurNotfaelle(true)));
        assertFalse(new FlugFilter().rufzeichen("DLH").istStandard());
        assertTrue(new FlugFilter().rufzeichen("  ").istStandard(), "leer = egal");
    }

    @Test
    void sortierung() {
        assertEquals(List.of("BAW3", "DLH1", "DLH2"),
                namen(new FlugFilter().sortierung(FlugFilter.Sortierung.GESCHWINDIGKEIT)));
        assertEquals(List.of("BAW3", "DLH1", "DLH2"),
                namen(new FlugFilter().sortierung(FlugFilter.Sortierung.RUFZEICHEN)));
    }
}
