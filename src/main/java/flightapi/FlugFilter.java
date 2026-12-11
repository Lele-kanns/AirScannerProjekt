package flightapi;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Filter für Live-Flugzeuge, mit denselben Möglichkeiten wie die Optionen von
 * {@code flights_now.py} ({@code --callsign}, {@code --country}, {@code --min-alt}, {@code --max-alt},
 * {@code --min-speed}, {@code --ground}, {@code --all}, {@code --sort}).
 *
 * <pre>
 * List&lt;LiveFlugzeug&gt; lufthansaHoch = new FlugFilter()
 *         .rufzeichen("DLH").minHoehe(10000)
 *         .anwenden(live.ueberDeutschland());
 * </pre>
 *
 * Unveränderlich: jede Methode gibt einen neuen Filter zurück.
 */
public record FlugFilter(
        String rufzeichenAnfang,
        String land,
        Double minHoeheMeter,
        Double maxHoeheMeter,
        Double minKmh,
        Wo wo,
        boolean nurNotfaelle,
        Sortierung sortierung) {

    /** Wo die Flugzeuge sein sollen. */
    public enum Wo {
        IN_DER_LUFT("in der Luft"), AM_BODEN("am Boden"), ALLE("in der Luft und am Boden");

        private final String text;

        Wo(String text) {
            this.text = text;
        }

        @Override
        public String toString() {
            return text;
        }
    }

    /** Reihenfolge der Ergebnisse. */
    public enum Sortierung {
        HOEHE("Höhe", Comparator.comparingDouble(LiveFlugzeug::flughoehe).reversed()),
        GESCHWINDIGKEIT("Geschwindigkeit", Comparator.comparingDouble(
                (LiveFlugzeug f) -> f.geschwindigkeitKmh() == null ? 0 : f.geschwindigkeitKmh()).reversed()),
        RUFZEICHEN("Rufzeichen", Comparator.comparing(LiveFlugzeug::name,
                Comparator.nullsLast(Comparator.naturalOrder())));

        private final String text;
        private final Comparator<LiveFlugzeug> vergleich;

        Sortierung(String text, Comparator<LiveFlugzeug> vergleich) {
            this.text = text;
            this.vergleich = vergleich;
        }

        public Comparator<LiveFlugzeug> vergleich() {
            return vergleich;
        }

        @Override
        public String toString() {
            return text;
        }
    }

    /** Filter ohne Einschränkung außer: nur Flugzeuge in der Luft, höchste zuerst. */
    public FlugFilter() {
        this(null, null, null, null, null, Wo.IN_DER_LUFT, false, Sortierung.HOEHE);
    }

    /** Rufzeichen beginnt mit, z. B. {@code DLH} (Lufthansa); leer oder null = egal. */
    public FlugFilter rufzeichen(String anfang) {
        return new FlugFilter(leerZuNull(anfang), land, minHoeheMeter, maxHoeheMeter, minKmh, wo, nurNotfaelle,
                sortierung);
    }

    /** Herkunftsland enthält, z. B. {@code Germany}; leer oder null = egal. */
    public FlugFilter land(String teil) {
        return new FlugFilter(rufzeichenAnfang, leerZuNull(teil), minHoeheMeter, maxHoeheMeter, minKmh, wo,
                nurNotfaelle, sortierung);
    }

    /** Mindesthöhe in Metern; null = egal. */
    public FlugFilter minHoehe(Double meter) {
        return new FlugFilter(rufzeichenAnfang, land, meter, maxHoeheMeter, minKmh, wo, nurNotfaelle, sortierung);
    }

    /** Höchsthöhe in Metern; null = egal. */
    public FlugFilter maxHoehe(Double meter) {
        return new FlugFilter(rufzeichenAnfang, land, minHoeheMeter, meter, minKmh, wo, nurNotfaelle, sortierung);
    }

    /** Mindestgeschwindigkeit in km/h; null = egal. */
    public FlugFilter minGeschwindigkeit(Double kmh) {
        return new FlugFilter(rufzeichenAnfang, land, minHoeheMeter, maxHoeheMeter, kmh, wo, nurNotfaelle,
                sortierung);
    }

    /** In der Luft, am Boden oder alle. */
    public FlugFilter wo(Wo neu) {
        return new FlugFilter(rufzeichenAnfang, land, minHoeheMeter, maxHoeheMeter, minKmh, neu, nurNotfaelle,
                sortierung);
    }

    /** Nur Flugzeuge mit Notfall-Squawk (7500, 7600, 7700). */
    public FlugFilter nurNotfaelle(boolean ja) {
        return new FlugFilter(rufzeichenAnfang, land, minHoeheMeter, maxHoeheMeter, minKmh, wo, ja, sortierung);
    }

    /** Reihenfolge der Ergebnisse von {@link #anwenden(List)}. */
    public FlugFilter sortierung(Sortierung neu) {
        return new FlugFilter(rufzeichenAnfang, land, minHoeheMeter, maxHoeheMeter, minKmh, wo, nurNotfaelle, neu);
    }

    /** true, wenn das Flugzeug durch alle Filter kommt. */
    public boolean passt(LiveFlugzeug f) {
        if (!f.hatPosition()) {
            return false;
        }
        if (wo == Wo.IN_DER_LUFT && f.aufBoden() || wo == Wo.AM_BODEN && !f.aufBoden()) {
            return false;
        }
        if (rufzeichenAnfang != null && (f.rufzeichen() == null
                || !f.rufzeichen().toUpperCase(Locale.ROOT).startsWith(rufzeichenAnfang.toUpperCase(Locale.ROOT)))) {
            return false;
        }
        if (land != null && (f.herkunftsland() == null
                || !f.herkunftsland().toLowerCase(Locale.ROOT).contains(land.toLowerCase(Locale.ROOT)))) {
            return false;
        }
        Double hoehe = f.hoeheMeter();
        if (minHoeheMeter != null && (hoehe == null || hoehe < minHoeheMeter)) {
            return false;
        }
        if (maxHoeheMeter != null && (hoehe == null || hoehe > maxHoeheMeter)) {
            return false;
        }
        if (minKmh != null && (f.geschwindigkeitKmh() == null || f.geschwindigkeitKmh() < minKmh)) {
            return false;
        }
        return !nurNotfaelle || f.notfall();
    }

    /** Alle passenden Flugzeuge, sortiert. */
    public List<LiveFlugzeug> anwenden(List<LiveFlugzeug> flugzeuge) {
        return flugzeuge.stream().filter(this::passt).sorted(sortierung.vergleich()).toList();
    }

    /** true, wenn außer „in der Luft“ und der Sortierung nichts eingeschränkt ist. */
    public boolean istStandard() {
        return rufzeichenAnfang == null && land == null && minHoeheMeter == null && maxHoeheMeter == null
                && minKmh == null && wo == Wo.IN_DER_LUFT && !nurNotfaelle;
    }

    private static String leerZuNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
