import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 3D-Form eines Flugzeugs, die {@link FlugzeugEbene} für jedes Flugzeug auf den Globus setzt.
 *
 * <p>Koordinaten sind (vorne, rechts, oben), die Länge von Nase bis Heck ist auf 1 normiert und der
 * Mittelpunkt liegt bei (0, 0, 0). Die Ebene skaliert und dreht das Modell dann passend.
 *
 * <p>Eigenes Modell: eine OBJ-Datei als {@code src/main/resources/flugzeug.obj} ablegen. Weil das
 * Modell für jedes Flugzeug kopiert wird (oft 10.000 Stück), sollte es <b>wenige Dreiecke</b>
 * haben (am besten unter 300).
 */
public class FlugzeugModell {

    /** Punkte als (vorne, rechts, oben)-Tripel. */
    final float[] punkte;
    /** Dreiecke als Index-Tripel in {@link #punkte}. */
    final int[] dreiecke;
    /**
     * Vorzeichenbehaftetes Volumen in (vorne, rechts, oben)-Koordinaten. Am Vorzeichen erkennt
     * {@link FlugzeugEbene}, ob die Dreiecke umgedreht werden müssen, damit ihre Außenseite nach
     * außen zeigt (sonst sieht man nur die unbeleuchteten Rückseiten und das Flugzeug ist schwarz).
     */
    final double volumen;

    private FlugzeugModell(float[] punkte, int[] dreiecke) {
        this.punkte = punkte;
        this.dreiecke = dreiecke;
        double v = 0;
        for (int i = 0; i + 2 < dreiecke.length; i += 3) {
            int a = dreiecke[i] * 3;
            int b = dreiecke[i + 1] * 3;
            int c = dreiecke[i + 2] * 3;
            v += (punkte[a] * (punkte[b + 1] * punkte[c + 2] - punkte[b + 2] * punkte[c + 1])
                    - punkte[a + 1] * (punkte[b] * punkte[c + 2] - punkte[b + 2] * punkte[c])
                    + punkte[a + 2] * (punkte[b] * punkte[c + 1] - punkte[b + 1] * punkte[c])) / 6;
        }
        this.volumen = v;
    }

    public int anzahlPunkte() {
        return punkte.length / 3;
    }

    public int anzahlDreiecke() {
        return dreiecke.length / 3;
    }

    /**
     * Lädt {@code /flugzeug.obj} aus den Ressourcen, sonst das eingebaute Modell.
     *
     * @param vorne Achse der OBJ-Datei, in die die Nase zeigt, z. B. {@code "+Z"} oder {@code "-X"}
     * @param oben  Achse der OBJ-Datei, die nach oben zeigt, meist {@code "+Y"}
     */
    public static FlugzeugModell laden(String vorne, String oben) {
        return laden("/flugzeug.obj", vorne, oben);
    }

    /**
     * Lädt eine OBJ-Datei aus den Ressourcen, z. B. {@code "/flugzeug_einfach.obj"}; fehlt sie oder
     * ist sie {@code null}, das eingebaute Modell.
     */
    public static FlugzeugModell laden(String ressource, String vorne, String oben) {
        if (ressource == null) {
            return eingebaut();
        }
        String name = ressource.substring(ressource.lastIndexOf('/') + 1);
        try (InputStream obj = FlugzeugModell.class.getResourceAsStream(ressource)) {
            if (obj != null) {
                FlugzeugModell modell = ausObj(obj, vorne, oben);
                System.out.println("[Flugzeugmodell] " + name + " geladen: " + modell.anzahlDreiecke() + " Dreiecke");
                return modell;
            }
        } catch (IOException | RuntimeException e) {
            System.out.println("[Flugzeugmodell] " + name + " nicht lesbar (" + e.getMessage()
                    + "), nehme das eingebaute Modell");
        }
        return eingebaut();
    }

    /** Einfaches Low-Poly-Verkehrsflugzeug mit 26 Dreiecken. */
    public static FlugzeugModell eingebaut() {
        float[] p = {
            // Nase
            3.2f, 0, 0.05f,
            // Rumpf vorne: oben, rechts, unten, links
            2.2f, 0, 0.4f,    2.2f, 0.38f, 0.05f,    2.2f, 0, -0.3f,    2.2f, -0.38f, 0.05f,
            // Rumpf hinten: oben, rechts, unten, links
            -1.8f, 0, 0.4f,   -1.8f, 0.38f, 0.05f,   -1.8f, 0, -0.3f,   -1.8f, -0.38f, 0.05f,
            // Heck
            -3.1f, 0, 0.3f,
            // rechter Flügel: Wurzel vorne, Wurzel hinten, Spitze hinten, Spitze vorne
            0.7f, 0.35f, -0.05f,   -0.5f, 0.35f, -0.05f,   -1.3f, 2.9f, 0.15f,   -0.8f, 2.9f, 0.15f,
            // linker Flügel
            0.7f, -0.35f, -0.05f,  -0.5f, -0.35f, -0.05f,  -1.3f, -2.9f, 0.15f,  -0.8f, -2.9f, 0.15f,
            // rechtes Höhenleitwerk
            -2.3f, 0.15f, 0.3f,    -2.95f, 0.15f, 0.3f,    -3.15f, 1.1f, 0.35f,  -2.75f, 1.1f, 0.35f,
            // linkes Höhenleitwerk
            -2.3f, -0.15f, 0.3f,   -2.95f, -0.15f, 0.3f,   -3.15f, -1.1f, 0.35f, -2.75f, -1.1f, 0.35f,
            // Seitenleitwerk
            -2.1f, 0, 0.38f,       -2.95f, 0, 0.38f,       -3.2f, 0, 1.3f,       -2.85f, 0, 1.3f,
        };
        List<Integer> d = new ArrayList<>();
        // Nase
        add(d, 0, 1, 2, 0, 2, 3, 0, 3, 4, 0, 4, 1);
        // Rumpf
        for (int i = 0; i < 4; i++) {
            int a = 1 + i;
            int a2 = 1 + (i + 1) % 4;
            int b = 5 + i;
            int b2 = 5 + (i + 1) % 4;
            add(d, a, b, b2, a, b2, a2);
        }
        // Heck
        add(d, 9, 6, 5, 9, 7, 6, 9, 8, 7, 9, 5, 8);
        // Flügel, Höhenleitwerke, Seitenleitwerk: je ein Viereck aus zwei Dreiecken
        for (int start : new int[] {10, 14, 18, 22, 26}) {
            add(d, start, start + 1, start + 2, start, start + 2, start + 3);
        }
        return normiert(p, d.stream().mapToInt(Integer::intValue).toArray());
    }

    /** Liest eine OBJ-Datei (nur Punkte {@code v} und Flächen {@code f}; Material und Texturen werden ignoriert). */
    public static FlugzeugModell ausObj(InputStream obj, String vorne, String oben) throws IOException {
        int[] v = achse(vorne);
        int[] o = achse(oben);
        if (v[0] == o[0]) {
            throw new IllegalArgumentException("vorne und oben dürfen nicht dieselbe Achse sein");
        }
        List<float[]> roh = new ArrayList<>();
        List<Integer> dreiecke = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(obj, StandardCharsets.UTF_8))) {
            String zeile;
            while ((zeile = reader.readLine()) != null) {
                String[] t = zeile.trim().split("\\s+");
                if (t[0].equals("v") && t.length >= 4) {
                    roh.add(new float[] {Float.parseFloat(t[1]), Float.parseFloat(t[2]), Float.parseFloat(t[3])});
                } else if (t[0].equals("f") && t.length >= 4) {
                    int[] ecken = new int[t.length - 1];
                    for (int i = 1; i < t.length; i++) {
                        int index = Integer.parseInt(t[i].split("/")[0]);
                        ecken[i - 1] = index > 0 ? index - 1 : roh.size() + index; // negative = relativ
                    }
                    for (int i = 1; i + 1 < ecken.length; i++) { // Vielecke als Fächer zerlegen
                        add(dreiecke, ecken[0], ecken[i], ecken[i + 1]);
                    }
                }
            }
        }
        if (roh.isEmpty() || dreiecke.isEmpty()) {
            throw new IllegalArgumentException("keine Punkte oder Flächen gefunden");
        }
        // rechts = vorne x oben (in den Achsen der Datei)
        float[] vorneVektor = einheit(v);
        float[] obenVektor = einheit(o);
        float[] rechtsVektor = kreuz(vorneVektor, obenVektor);
        float[] p = new float[roh.size() * 3];
        for (int i = 0; i < roh.size(); i++) {
            float[] q = roh.get(i);
            p[i * 3] = punkt(q, vorneVektor);
            p[i * 3 + 1] = punkt(q, rechtsVektor);
            p[i * 3 + 2] = punkt(q, obenVektor);
        }
        return normiert(p, dreiecke.stream().mapToInt(Integer::intValue).toArray());
    }

    /** Mittelpunkt auf (0,0,0) schieben und so skalieren, dass Nase bis Heck = 1 ist. */
    private static FlugzeugModell normiert(float[] p, int[] dreiecke) {
        float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
        float[] max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        for (int i = 0; i < p.length; i++) {
            min[i % 3] = Math.min(min[i % 3], p[i]);
            max[i % 3] = Math.max(max[i % 3], p[i]);
        }
        float laenge = Math.max(max[0] - min[0], 1e-6f);
        float[] n = new float[p.length];
        for (int i = 0; i < p.length; i++) {
            float mitte = (min[i % 3] + max[i % 3]) / 2;
            n[i] = (p[i] - mitte) / laenge;
        }
        return new FlugzeugModell(n, dreiecke);
    }

    private static int[] achse(String text) {
        String t = text.trim().toUpperCase();
        int vorzeichen = t.startsWith("-") ? -1 : 1;
        char c = t.charAt(t.length() - 1);
        int index = switch (c) {
            case 'X' -> 0;
            case 'Y' -> 1;
            case 'Z' -> 2;
            default -> throw new IllegalArgumentException("Achse muss wie +X, -Y oder +Z aussehen: " + text);
        };
        return new int[] {index, vorzeichen};
    }

    private static float[] einheit(int[] achse) {
        float[] v = new float[3];
        v[achse[0]] = achse[1];
        return v;
    }

    private static float[] kreuz(float[] a, float[] b) {
        return new float[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    private static float punkt(float[] a, float[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static void add(List<Integer> liste, int... werte) {
        for (int w : werte) {
            liste.add(w);
        }
    }
}
