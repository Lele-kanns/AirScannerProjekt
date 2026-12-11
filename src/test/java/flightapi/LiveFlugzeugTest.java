package flightapi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LiveFlugzeugTest {

    /** Ein State Vector wie von OpenSky mit extended=1 (18 Felder). */
    static final String ZUSTAND = "[\"3c6444\",\"DLH400  \",\"Germany\",1700000000,1700000005,8.57,50.03,"
            + "10972.8,false,250.0,295.5,-5.2,null,11200.0,\"7700\",true,2,6]";

    @Test
    void liestAlleFelder() {
        LiveFlugzeug f = LiveFlugzeug.aus(Json.parse(ZUSTAND));
        assertEquals("3c6444", f.icao24());
        assertEquals("DLH400", f.rufzeichen());
        assertEquals("Germany", f.herkunftsland());
        assertEquals(50.03, f.breitengrad());
        assertEquals(8.57, f.laengengrad());
        assertEquals(10972.8, f.hoeheMeter());
        assertEquals(11200.0, f.geoHoeheMeter());
        assertFalse(f.aufBoden());
        assertEquals(900.0, f.geschwindigkeitKmh(), 1e-9);
        assertEquals(295.5, f.kursGrad());
        assertEquals(-5.2, f.steigrateMs());
        assertEquals("7700", f.squawk());
        assertTrue(f.spi());
        assertEquals("MLAT", f.positionsquelleText());
        assertEquals("schwer (> 136 t)", f.kategorieText());
        assertEquals(Instant.ofEpochSecond(1700000000), f.letztePosition());
        assertEquals(Instant.ofEpochSecond(1700000005), f.letzterKontakt());
        assertTrue(f.notfall());
        assertEquals("Notfall", f.notfallText());
        assertEquals(36000, f.hoeheFuss(), 1);
        assertEquals(486, f.geschwindigkeitKnoten(), 1);
    }

    @Test
    void fehlendeWerteWerdenNull() {
        LiveFlugzeug f = LiveFlugzeug.aus(Json.parse(
                "[\"abc123\",\"   \",\"France\",null,null,null,null,null,true,null,null,null,null,null,null,false,0]"));
        assertNull(f.rufzeichen());
        assertFalse(f.hatPosition());
        assertEquals(0, f.flughoehe());
        assertEquals("abc123", f.name());
        assertNull(f.kategorie()); // ohne extended=1 fehlt das 18. Feld
        assertEquals("unbekannt", f.kategorieText());
        assertFalse(f.notfall());
        assertNull(f.notfallText());
    }

    @Test
    void liestGespeicherteAntwort(@TempDir Path ordner) throws Exception {
        Path datei = ordner.resolve("cache.json");
        Files.writeString(datei, "{\"time\":1700000000,\"states\":[" + ZUSTAND + ","
                + "[\"aaaaaa\",\"EWG1\",\"Germany\",1,1,9.0,51.0,3000.0,false,200.0,90.0,0.0,null,3050.0,\"1000\",false,0,4],"
                + "[\"bbbbbb\",\"X\",\"Germany\",1,1,null,null,null,true,null,null,null,null,null,null,false,0,0]]}");
        List<LiveFlugzeug> liste = LiveFlugzeuge.ausDatei(datei);
        assertEquals(2, liste.size(), "ohne Position wird weggelassen");
        assertEquals("DLH400", liste.get(0).rufzeichen(), "höchstes zuerst");
        assertEquals(List.of("EWG1"), LiveFlugzeuge.mitRufzeichen(liste, "ewg").stream().map(LiveFlugzeug::rufzeichen).toList());
    }

    @Test
    void mitPositionBehaeltRest() {
        LiveFlugzeug f = LiveFlugzeug.aus(Json.parse(ZUSTAND)).mitPosition(1, 2);
        assertEquals(1, f.breitengrad());
        assertEquals(2, f.laengengrad());
        assertEquals("DLH400", f.rufzeichen());
        assertEquals("7700", f.squawk());
    }
}
