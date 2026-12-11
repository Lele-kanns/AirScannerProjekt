import flightapi.LiveFlugzeug;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.geometry.Point2D;
import javafx.geometry.Point3D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SubScene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.stage.Stage;
import javafx.util.Duration;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Optional;
import javax.imageio.ImageIO;

/**
 * Startet AirScanner, klickt auf „Start“, sucht ein Flugzeug, klickt eins an, zoomt und speichert
 * Bildschirmfotos. Nur zum Testen (z. B. ohne Bildschirm unter Xvfb):
 * <pre>
 *   mvn test-compile exec:java -Dexec.classpathScope=test -Dexec.mainClass=Bildschirmfoto -Dairscanner.demo=true
 * </pre>
 * Optionen: {@code -Dfoto.ordner=...}, {@code -Dfoto.suche=DLH} (sucht und wählt ein Flugzeug).
 */
public class Bildschirmfoto extends MyApplication {

    private Stage stage;

    public static void main(String[] args) {
        Application.launch(Bildschirmfoto.class, args);
    }

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        super.start(stage);
        Button start = (Button) stage.getScene().lookup(".button");
        start.fire();
        String ordner = System.getProperty("foto.ordner", "target/fotos");
        new File(ordner).mkdirs();
        nach(8, () -> speichern(stage.getScene(), ordner + "/1-uebersicht.png"));
        nach(9, () -> {
            String suche = System.getProperty("foto.suche", "DLH");
            Node feld = stage.getScene().lookup(".text-field");
            if (feld instanceof TextField t) {
                t.setText(suche);
                t.fireEvent(new javafx.event.ActionEvent());
            }
        });
        nach(12, this::anklickenPruefen);
        nach(14, () -> speichern(stage.getScene(), ordner + "/2-auswahl.png"));
        nach(14.5, () -> stage.getScene().getRoot().lookupAll(".button").stream()
                .filter(n -> n instanceof Button k && "Hinfliegen".equals(k.getText()))
                .findFirst().ifPresent(n -> ((Button) n).fire()));
        nach(16.5, () -> {
            for (int i = 0; i < Integer.getInteger("foto.zoom", 6); i++) {
                zoomen(300);
            }
        });
        nach(21, () -> speichern(stage.getScene(), ordner + "/3-nah.png"));
        nach(22, Platform::exit);
    }

    /** Klickt auf die Bildschirmposition eines anderen sichtbaren Flugzeugs und prüft, ob es gewählt wird. */
    private void anklickenPruefen() {
        FlugzeugEbene ebene = finden(stage.getScene().getRoot(), FlugzeugEbene.class);
        String vorher = ebene.getAuswahl();
        LatLon umrechnung = new LatLon();
        for (LiveFlugzeug f : ebene.gezeichnet()) {
            if (f.icao24().equals(vorher)) {
                continue;
            }
            Point3D p = umrechnung.geoToPoint(f.breitengrad(), f.laengengrad(), ebene.radiusFuer(f.flughoehe()));
            Point2D s = ebene.localToScreen(p);
            Node bereich = stage.getScene().lookup(".globus");
            Point2D lokal = bereich.screenToLocal(s);
            if (lokal == null || !bereich.getLayoutBounds().contains(lokal)) {
                continue;
            }
            Optional<LiveFlugzeug> treffer = ebene.naechstesFlugzeug(s.getX(), s.getY(), 3);
            if (treffer.isEmpty()) {
                continue; // liegt hinter dem Globus
            }
            Point2D szene = bereich.localToScene(lokal);
            for (javafx.event.EventType<MouseEvent> typ : java.util.List.of(MouseEvent.MOUSE_PRESSED,
                    MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED)) {
                Event.fireEvent(bereich, new MouseEvent(typ, lokal.getX(), lokal.getY(), s.getX(), s.getY(),
                        MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, true, false, true, null));
            }
            Label titel = (Label) stage.getScene().lookup(".info-titel");
            System.out.println("[Test] geklickt auf " + treffer.get().name() + " bei " + szene
                    + " -> gewählt: " + ebene.getAuswahl() + " / Info: " + (titel == null ? "-" : titel.getText())
                    + (treffer.get().icao24().equals(ebene.getAuswahl()) ? "  OK" : "  FEHLER"));
            return;
        }
        System.out.println("[Test] kein Flugzeug zum Anklicken gefunden FEHLER");
    }

    private void zoomen(double delta) {
        Node bereich = stage.getScene().lookup(".globus");
        Event.fireEvent(bereich, new ScrollEvent(ScrollEvent.SCROLL, 500, 400, 500, 400, false, false, false, false,
                false, false, 0, delta, 0, delta, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null));
    }

    static <T> T finden(Node start, Class<T> klasse) {
        if (klasse.isInstance(start)) {
            return klasse.cast(start);
        }
        if (start instanceof SubScene sub) {
            return finden(sub.getRoot(), klasse);
        }
        if (start instanceof Parent p) {
            for (Node kind : p.getChildrenUnmodifiable()) {
                T t = finden(kind, klasse);
                if (t != null) {
                    return t;
                }
            }
        }
        return null;
    }

    private static void nach(double sekunden, Runnable aktion) {
        PauseTransition p = new PauseTransition(Duration.seconds(sekunden));
        p.setOnFinished(e -> aktion.run());
        p.play();
    }

    static void speichern(Scene szene, String datei) {
        WritableImage bild = szene.snapshot(null);
        int b = (int) bild.getWidth();
        int h = (int) bild.getHeight();
        BufferedImage ausgabe = new BufferedImage(b, h, BufferedImage.TYPE_INT_ARGB);
        PixelReader leser = bild.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < b; x++) {
                ausgabe.setRGB(x, y, leser.getArgb(x, y));
            }
        }
        try {
            ImageIO.write(ausgabe, "png", new File(datei));
            System.out.println("[Foto] " + datei);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
