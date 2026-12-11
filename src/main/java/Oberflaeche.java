import flightapi.FlugFilter;
import flightapi.FlugRoute;
import flightapi.FlugzeugInfo;
import flightapi.Flughafen;
import flightapi.Gebiet;
import flightapi.Geo;
import flightapi.LiveFlugzeug;
import javafx.animation.AnimationTimer;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.SubScene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Rotate;
import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Bedienoberfläche über dem 3D-Globus: Suchleiste, Filter, Flugliste, Statistik, Einstellungen,
 * Infos zum ausgewählten Flugzeug, Notfall-Hinweis, Legende und Statuszeile.
 *
 * <p>Der Globus selbst bleibt, wie er in {@link MyApplication} gebaut wird; er liegt hier als
 * {@link SubScene} unter den Bedienelementen.
 */
public class Oberflaeche extends StackPane {

    private static final DateTimeFormatter UHR = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter UHR_KURZ = DateTimeFormatter.ofPattern("HH:mm");
    private static final int LISTE_MAX = 400;

    private final Pane globusBereich = new Pane();
    private final FlugzeugEbene ebene;
    private final RoutenEbene routen;
    private final FlugDaten daten;
    private final GlobusSteuerung steuerung;

    private List<LiveFlugzeug> alle = List.of();
    private List<LiveFlugzeug> sichtbar = List.of();
    private FlugFilter filter = new FlugFilter();
    private String auswahl;
    private FlugDaten.Details details;
    private boolean folgen;
    private double massstab = 1;

    // Bedienelemente, die später aktualisiert werden
    private final Label status = new Label("lade …");
    private final Label fps = new Label();
    private final Label notfallBanner = new Label();
    private final HBox hinweisBanner = new HBox(10);
    private final Label hinweisText = new Label();
    private final TextField suche = new TextField();
    private final Label anzahlFilter = new Label();
    private final ListView<LiveFlugzeug> liste = new ListView<>();
    private final VBox statistik = new VBox(6);
    private final ImageView legendeBild = new ImageView();
    private final Label[] legendeText = {new Label(), new Label(), new Label()};
    private final VBox info = new VBox(8);
    private final Label kontoText = new Label();
    private final Label schwebeInfo = new Label();
    private VBox seite;

    public Oberflaeche(SubScene globus, Group erde, FlugzeugEbene ebene, Rotate drehungX, Rotate drehungY,
            Node kamera, double erdradius) {
        this.ebene = ebene;
        this.daten = new FlugDaten();
        this.steuerung = new GlobusSteuerung(drehungX, drehungY);
        this.routen = new RoutenEbene(erdradius);
        erde.getChildren().add(routen);
        ebene.setKamera(kamera);
        ebene.setNachZeichnen(this::nachZeichnen);
        // Auswahl und Route wachsen mit dem Abstand der Kamera, damit sie auch von weit weg zu sehen sind
        kamera.translateZProperty().addListener((o, alt, z) -> {
            double ueberOberflaeche = -z.doubleValue();
            massstab = Math.max(0.03, Math.min(1, ueberOberflaeche / 18600));
            ebene.setAuswahlGroesse(1.5 + 2.5 * massstab);
            nachZeichnen();
        });

        getStylesheets().add(getClass().getResource("/airscanner.css").toExternalForm());
        getStyleClass().add("airscanner");

        // Globus unten, füllt das ganze Fenster. Die Länder usw. braucht niemand anzuklicken;
        // ohne Mausprüfung für die vielen 3D-Teile reagiert alles schneller.
        erde.setMouseTransparent(true);
        globusBereich.getStyleClass().add("globus");
        globus.widthProperty().bind(globusBereich.widthProperty());
        globus.heightProperty().bind(globusBereich.heightProperty());
        globusBereich.getChildren().add(globus);
        globusBereich.addEventHandler(MouseEvent.MOUSE_CLICKED, this::geklickt);
        globusBereich.addEventHandler(MouseEvent.MOUSE_DRAGGED, e -> {
            folgen = false;
            steuerung.anhalten();
        });
        globusBereich.addEventHandler(MouseEvent.MOUSE_MOVED, this::schweben);
        globusBereich.addEventHandler(MouseEvent.MOUSE_EXITED, e -> schwebeInfo.setVisible(false));

        BorderPane oben = new BorderPane();
        oben.setPickOnBounds(false);
        oben.setTop(new VBox(leiste(), banner()));
        seite = seite();
        oben.setLeft(seite);
        oben.setRight(info);
        oben.setBottom(fusszeile());
        info.getStyleClass().addAll("panel", "info");
        info.setVisible(false);
        info.setManaged(false);
        BorderPane.setMargin(info, new Insets(8));
        BorderPane.setAlignment(info, Pos.TOP_RIGHT);

        schwebeInfo.getStyleClass().add("schwebe");
        schwebeInfo.setVisible(false);
        schwebeInfo.setMouseTransparent(true);
        schwebeInfo.setManaged(false);

        getChildren().addAll(globusBereich, oben, schwebeInfo);

        daten.beiAenderung(this::neueDaten);
        tastatur();
        bildrate();
        Timeline sekunde = new Timeline(new KeyFrame(javafx.util.Duration.seconds(1), e -> statusZeigen()));
        sekunde.setCycleCount(Timeline.INDEFINITE);
        sekunde.play();
        legendeAktualisieren();
        daten.starten();
    }

    /** Bereich, in dem der Globus liegt: hier gehören die Maus-Steuerungen des Globus hin. */
    public Pane globusBereich() {
        return globusBereich;
    }

    // ---- Aufbau ----------------------------------------------------------------------------------

    private Node leiste() {
        Label titel = new Label("✈  AirScanner");
        titel.getStyleClass().add("logo");

        suche.setPromptText("Rufzeichen, Kennung oder ICAO, z. B. DLH400");
        suche.setPrefColumnCount(22);
        suche.setOnAction(e -> suchen(suche.getText()));
        Button suchen = new Button("Suchen");
        suchen.setOnAction(e -> suchen(suche.getText()));

        ChoiceBox<Gebiet> gebiet = new ChoiceBox<>();
        gebiet.getItems().setAll(Gebiet.values());
        gebiet.setValue(daten.getGebiet());
        gebiet.setTooltip(new Tooltip("Welches Gebiet bei OpenSky abgefragt wird. Kleinere Gebiete kosten "
                + "weniger Abfrage-Guthaben."));
        gebiet.setOnAction(e -> {
            Gebiet g = gebiet.getValue();
            daten.setGebiet(g);
            if (g != Gebiet.WELT) {
                double[] mitte = g.mitte();
                steuerung.hinDrehen(mitte[0], mitte[1], 1.5);
            }
        });

        Button neu = new Button("⟳ Neu laden");
        neu.setTooltip(new Tooltip("Sofort neu laden (F5)"));
        neu.setOnAction(e -> daten.jetztLaden());

        ToggleButton panels = new ToggleButton("☰ Bereiche");
        panels.setSelected(true);
        panels.setTooltip(new Tooltip("Seitenleiste ein-/ausblenden (H)"));
        panels.selectedProperty().addListener((o, alt, an) -> {
            seite.setVisible(an);
            seite.setManaged(an);
        });

        Region luecke = new Region();
        HBox.setHgrow(luecke, Priority.ALWAYS);
        status.getStyleClass().add("status");
        status.setMinWidth(0); // lieber den Status kürzen als die Knöpfe

        Label gebietText = new Label("Gebiet");
        HBox leiste = new HBox(8, titel, suche, suchen, gebietText, gebiet, neu, panels, luecke, status);
        for (Node n : List.of(titel, suchen, gebietText, gebiet, neu, panels)) {
            ((Region) n).setMinWidth(Region.USE_PREF_SIZE);
        }
        suche.setMinWidth(160);
        leiste.setAlignment(Pos.CENTER_LEFT);
        leiste.getStyleClass().add("leiste");
        return leiste;
    }

    private Node banner() {
        notfallBanner.getStyleClass().add("notfall");
        notfallBanner.setVisible(false);
        notfallBanner.setManaged(false);
        notfallBanner.setOnMouseClicked(e -> sichtbar.stream().filter(LiveFlugzeug::notfall).findFirst()
                .ifPresent(f -> auswaehlen(f, true)));

        Button demo = new Button("Demo-Verkehr zeigen");
        demo.setMinWidth(Region.USE_PREF_SIZE);
        demo.setOnAction(e -> daten.setDemoModus(true));
        hinweisText.setWrapText(true);
        HBox.setHgrow(hinweisText, Priority.ALWAYS);
        hinweisBanner.getChildren().setAll(hinweisText, demo);
        hinweisBanner.setAlignment(Pos.CENTER_LEFT);
        hinweisBanner.getStyleClass().add("hinweis");
        hinweisBanner.setVisible(false);
        hinweisBanner.setManaged(false);

        VBox box = new VBox(6, notfallBanner, hinweisBanner);
        box.setAlignment(Pos.TOP_CENTER);
        box.setPickOnBounds(false);
        box.setPadding(new Insets(6, 300, 0, 300));
        return box;
    }

    private VBox seite() {
        TitledPane filterBereich = new TitledPane("Filter", filterInhalt());
        TitledPane listenBereich = new TitledPane("Flugliste", listenInhalt());
        TitledPane statistikBereich = new TitledPane("Statistik", statistik);
        TitledPane einstellungen = new TitledPane("Einstellungen", einstellungenInhalt());
        listenBereich.setExpanded(false);
        statistikBereich.setExpanded(true);
        einstellungen.setExpanded(false);
        statistik.getStyleClass().add("statistik");

        VBox bereiche = new VBox(6, filterBereich, listenBereich, statistikBereich, einstellungen);
        ScrollPane rollen = new ScrollPane(bereiche);
        rollen.setFitToWidth(true);
        rollen.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        rollen.getStyleClass().add("rollen");

        VBox box = new VBox(rollen);
        box.setPrefWidth(300);
        box.setMaxWidth(300);
        box.setPadding(new Insets(8));
        box.setPickOnBounds(false);
        rollen.setMaxHeight(Double.MAX_VALUE);
        VBox.setVgrow(rollen, Priority.SOMETIMES);
        return box;
    }

    private Node filterInhalt() {
        TextField rufzeichen = new TextField();
        rufzeichen.setPromptText("beginnt mit, z. B. DLH");
        TextField land = new TextField();
        land.setPromptText("enthält, z. B. Germany");
        Slider minHoehe = new Slider(0, 13000, 0);
        Slider maxHoehe = new Slider(0, 13000, 13000);
        Slider minKmh = new Slider(0, 1000, 0);
        Label minHoeheText = new Label();
        Label maxHoeheText = new Label();
        Label minKmhText = new Label();
        ChoiceBox<FlugFilter.Wo> wo = new ChoiceBox<>();
        wo.getItems().setAll(FlugFilter.Wo.values());
        wo.setValue(FlugFilter.Wo.IN_DER_LUFT);
        CheckBox notfaelle = new CheckBox("nur Notfälle (Squawk 7500/7600/7700)");

        Runnable anwenden = () -> {
            minHoeheText.setText(minHoehe.getValue() < 1 ? "egal" : String.format(Locale.GERMANY, "%,.0f m", minHoehe.getValue()));
            maxHoeheText.setText(maxHoehe.getValue() > 12999 ? "egal" : String.format(Locale.GERMANY, "%,.0f m", maxHoehe.getValue()));
            minKmhText.setText(minKmh.getValue() < 1 ? "egal" : String.format(Locale.GERMANY, "%,.0f km/h", minKmh.getValue()));
            filter = filter.rufzeichen(rufzeichen.getText()).land(land.getText())
                    .minHoehe(minHoehe.getValue() < 1 ? null : minHoehe.getValue())
                    .maxHoehe(maxHoehe.getValue() > 12999 ? null : maxHoehe.getValue())
                    .minGeschwindigkeit(minKmh.getValue() < 1 ? null : minKmh.getValue())
                    .wo(wo.getValue())
                    .nurNotfaelle(notfaelle.isSelected());
            filterAnwenden();
        };
        rufzeichen.textProperty().addListener((o, a, n) -> anwenden.run());
        land.textProperty().addListener((o, a, n) -> anwenden.run());
        minHoehe.valueProperty().addListener((o, a, n) -> anwenden.run());
        maxHoehe.valueProperty().addListener((o, a, n) -> anwenden.run());
        minKmh.valueProperty().addListener((o, a, n) -> anwenden.run());
        wo.setOnAction(e -> anwenden.run());
        notfaelle.setOnAction(e -> anwenden.run());

        Button zuruecksetzen = new Button("Zurücksetzen");
        zuruecksetzen.setOnAction(e -> {
            rufzeichen.clear();
            land.clear();
            minHoehe.setValue(0);
            maxHoehe.setValue(13000);
            minKmh.setValue(0);
            wo.setValue(FlugFilter.Wo.IN_DER_LUFT);
            notfaelle.setSelected(false);
            anwenden.run();
        });
        filterZuruecksetzen = zuruecksetzen::fire;
        anwenden.run();

        GridPane g = raster();
        int z = 0;
        g.addRow(z++, new Label("Rufzeichen"), rufzeichen);
        g.addRow(z++, new Label("Land"), land);
        g.addRow(z++, new Label("Höhe ab"), minHoeheText);
        g.add(minHoehe, 0, z++, 2, 1);
        g.addRow(z++, new Label("Höhe bis"), maxHoeheText);
        g.add(maxHoehe, 0, z++, 2, 1);
        g.addRow(z++, new Label("Tempo ab"), minKmhText);
        g.add(minKmh, 0, z++, 2, 1);
        g.addRow(z++, new Label("Zeigen"), wo);
        g.add(notfaelle, 0, z++, 2, 1);
        anzahlFilter.getStyleClass().add("hinweis-klein");
        HBox unten = new HBox(8, zuruecksetzen, anzahlFilter);
        unten.setAlignment(Pos.CENTER_LEFT);
        g.add(unten, 0, z, 2, 1);
        return g;
    }

    private Runnable filterZuruecksetzen = () -> { };

    private Node listenInhalt() {
        ChoiceBox<FlugFilter.Sortierung> sortierung = new ChoiceBox<>();
        sortierung.getItems().setAll(FlugFilter.Sortierung.values());
        sortierung.setValue(FlugFilter.Sortierung.HOEHE);
        sortierung.setOnAction(e -> {
            filter = filter.sortierung(sortierung.getValue());
            listeAktualisieren();
        });
        liste.setPrefHeight(260);
        liste.setCellFactory(v -> new ListCell<>() {
            @Override
            protected void updateItem(LiveFlugzeug f, boolean leer) {
                super.updateItem(f, leer);
                getStyleClass().remove("notfall-zeile");
                if (leer || f == null) {
                    setText(null);
                    return;
                }
                setText(String.format(Locale.GERMANY, "%-8s %,7.0f m  %4.0f km/h",
                        f.name(), f.flughoehe(), f.geschwindigkeitKmh() == null ? 0 : f.geschwindigkeitKmh()));
                if (f.notfall()) {
                    getStyleClass().add("notfall-zeile");
                }
            }
        });
        liste.setOnMouseClicked(e -> {
            LiveFlugzeug f = liste.getSelectionModel().getSelectedItem();
            if (f != null) {
                auswaehlen(f, true);
            }
        });
        Label hinweis = new Label("Klick auf einen Eintrag fliegt hin. Höchstens " + LISTE_MAX + " Einträge.");
        hinweis.getStyleClass().add("hinweis-klein");
        hinweis.setWrapText(true);
        HBox kopf = new HBox(8, new Label("Sortieren nach"), sortierung);
        kopf.setAlignment(Pos.CENTER_LEFT);
        return new VBox(6, kopf, liste, hinweis);
    }

    private Node einstellungenInhalt() {
        ChoiceBox<Integer> intervall = new ChoiceBox<>();
        intervall.getItems().setAll(15, 30, 60, 120, 300);
        intervall.setValue(daten.getIntervall());
        intervall.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(Integer s) {
                return s == null ? "" : s < 60 ? s + " Sekunden" : (s / 60) + " Minute" + (s >= 120 ? "n" : "");
            }

            @Override
            public Integer fromString(String s) {
                return null;
            }
        });
        intervall.setOnAction(e -> daten.setIntervall(intervall.getValue()));

        ChoiceBox<FlugzeugEbene.Farbmodus> farbe = new ChoiceBox<>();
        farbe.getItems().setAll(FlugzeugEbene.Farbmodus.values());
        farbe.setValue(ebene.getFarbmodus());
        farbe.setOnAction(e -> {
            ebene.setFarbmodus(farbe.getValue());
            legendeAktualisieren();
        });

        ChoiceBox<FlugzeugEbene.Detail> detail = new ChoiceBox<>();
        detail.getItems().setAll(FlugzeugEbene.Detail.values());
        detail.setValue(ebene.getDetail());
        detail.setTooltip(new Tooltip("Weniger Details = flüssiger, wenn sehr viele Flugzeuge zu sehen sind"));
        detail.setOnAction(e -> ebene.setDetail(detail.getValue()));

        Slider groesse = new Slider(20, 200, FlugzeugEbene.MODELL_LAENGE);
        groesse.valueProperty().addListener((o, a, n) -> ebene.setModellLaenge(n.doubleValue()));
        Slider hoehe = new Slider(0, 40, FlugzeugEbene.HOEHE_PRO_KM);
        hoehe.valueProperty().addListener((o, a, n) -> ebene.setHoeheProKm(n.doubleValue()));

        CheckBox bewegung = new CheckBox("Flugzeuge zwischen Abfragen weiterfliegen");
        bewegung.setSelected(true);
        bewegung.setOnAction(e -> ebene.setBewegung(bewegung.isSelected()));
        CheckBox spur = new CheckBox("Flugspur des gewählten Flugzeugs");
        spur.setSelected(true);
        spur.setOnAction(e -> {
            routen.setSpurZeigen(spur.isSelected());
            nachZeichnen();
        });
        CheckBox route = new CheckBox("Route Start → Ziel");
        route.setSelected(true);
        route.setOnAction(e -> {
            routen.setRouteZeigen(route.isSelected());
            nachZeichnen();
        });
        CheckBox demo = new CheckBox("Demo-Verkehr (ohne Internet)");
        demo.setSelected(daten.isDemoModus());
        demo.setOnAction(e -> daten.setDemoModus(demo.isSelected()));
        daten.beiAenderung(s -> demo.setSelected(daten.isDemoModus()));

        kontoText.setWrapText(true);
        kontoText.getStyleClass().add("hinweis-klein");

        GridPane g = raster();
        int z = 0;
        g.addRow(z++, new Label("Neu laden alle"), intervall);
        g.addRow(z++, new Label("Farbe nach"), farbe);
        g.addRow(z++, new Label("Modell"), detail);
        g.add(new Label("Flugzeuggröße"), 0, z++, 2, 1);
        g.add(groesse, 0, z++, 2, 1);
        g.add(new Label("Höhe überzeichnen"), 0, z++, 2, 1);
        g.add(hoehe, 0, z++, 2, 1);
        g.add(bewegung, 0, z++, 2, 1);
        g.add(spur, 0, z++, 2, 1);
        g.add(route, 0, z++, 2, 1);
        g.add(demo, 0, z++, 2, 1);
        g.add(kontoText, 0, z, 2, 1);
        return g;
    }

    private Node fusszeile() {
        legendeBild.setFitWidth(180);
        legendeBild.setFitHeight(10);
        legendeBild.setPreserveRatio(false);
        HBox texte = new HBox(legendeText[0], abstand(), legendeText[1], abstand(), legendeText[2]);
        texte.setPrefWidth(180);
        texte.setMaxWidth(180);
        VBox legende = new VBox(2, legendeBild, texte);
        HBox sonder = new HBox(10, punkt(FlugzeugEbene.FARBE_NOTFALL, "Notfall"), punkt(Color.gray(0.6), "am Boden"),
                punkt(FlugzeugEbene.FARBE_AUSWAHL, "ausgewählt"));
        sonder.setAlignment(Pos.CENTER_LEFT);

        Label hilfe = new Label("Linke Maustaste: drehen · Rechte: kippen · Rad: zoomen · Klick: Flugzeug wählen · "
                + "Esc: abwählen · F: folgen · H: Leiste · F5: neu laden · Strg+F: suchen");
        hilfe.getStyleClass().add("hinweis-klein");
        hilfe.setMinWidth(0);
        legende.setMinWidth(Region.USE_PREF_SIZE);
        fps.setMinWidth(Region.USE_PREF_SIZE);
        Region luecke = new Region();
        HBox.setHgrow(luecke, Priority.ALWAYS);
        fps.getStyleClass().add("hinweis-klein");
        HBox fuss = new HBox(16, legende, sonder, luecke, hilfe, fps);
        fuss.setAlignment(Pos.CENTER_LEFT);
        fuss.getStyleClass().add("fuss");
        return fuss;
    }

    private static Region abstand() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    private static Node punkt(Color farbe, String text) {
        Rectangle r = new Rectangle(10, 10, farbe);
        r.setArcWidth(10);
        r.setArcHeight(10);
        Label l = new Label(text, r);
        l.getStyleClass().add("hinweis-klein");
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    private static GridPane raster() {
        GridPane g = new GridPane();
        g.setHgap(8);
        g.setVgap(6);
        javafx.scene.layout.ColumnConstraints links = new javafx.scene.layout.ColumnConstraints();
        links.setMinWidth(Region.USE_PREF_SIZE);
        javafx.scene.layout.ColumnConstraints rechts = new javafx.scene.layout.ColumnConstraints();
        rechts.setHgrow(Priority.ALWAYS);
        rechts.setFillWidth(true);
        g.getColumnConstraints().setAll(links, rechts);
        return g;
    }

    // ---- Daten -----------------------------------------------------------------------------------

    private void neueDaten(FlugDaten.Stand stand) {
        alle = stand.flugzeuge();
        filterAnwenden();
        statistikAktualisieren();
        statusZeigen();

        boolean keineDaten = alle.isEmpty() && stand.fehler() != null;
        if (keineDaten) {
            hinweisText.setText("Keine Flugdaten: " + kurz(stand.fehler())
                    + (stand.fehler().contains("Verbindung")
                            ? "\nIm Schul- oder Firmennetz: proxy.txt anlegen (siehe README). Zum Ausprobieren geht es auch ohne Internet:"
                            : ""));
            hinweisText.setTooltip(new Tooltip(stand.fehler()));
        }
        hinweisBanner.setVisible(keineDaten);
        hinweisBanner.setManaged(keineDaten);
        kontoText.setText(stand.mitKonto()
                ? "OpenSky-Konto aktiv (4000 Abfrage-Guthaben pro Tag)."
                : "Ohne OpenSky-Konto: 400 Abfrage-Guthaben pro Tag, eine weltweite Abfrage kostet 4. "
                        + "Mit kostenlosem Konto 4000: opensky.json in den Projektordner legen (siehe README).");
    }

    private void filterAnwenden() {
        sichtbar = filter.anwenden(alle);
        ebene.zeigen(sichtbar);
        anzahlFilter.setText(String.format(Locale.GERMANY, "%,d von %,d", sichtbar.size(), alle.size()));
        listeAktualisieren();

        List<LiveFlugzeug> notfaelle = sichtbar.stream().filter(LiveFlugzeug::notfall).toList();
        if (notfaelle.isEmpty()) {
            notfallBanner.setVisible(false);
            notfallBanner.setManaged(false);
        } else {
            notfallBanner.setText("⚠  " + notfaelle.stream().limit(3)
                    .map(f -> f.name() + " – Squawk " + f.squawk() + " (" + f.notfallText() + ")")
                    .collect(Collectors.joining("   ·   "))
                    + (notfaelle.size() > 3 ? "   … und " + (notfaelle.size() - 3) + " weitere" : "")
                    + "   (anklicken)");
            notfallBanner.setVisible(true);
            notfallBanner.setManaged(true);
        }
    }

    private void listeAktualisieren() {
        LiveFlugzeug markiert = liste.getSelectionModel().getSelectedItem();
        liste.getItems().setAll(sichtbar.stream().sorted(filter.sortierung().vergleich()).limit(LISTE_MAX).toList());
        if (markiert != null) {
            liste.getItems().stream().filter(f -> f.icao24().equals(markiert.icao24())).findFirst()
                    .ifPresent(f -> liste.getSelectionModel().select(f));
        }
    }

    private void statistikAktualisieren() {
        long luft = alle.stream().filter(f -> !f.aufBoden()).count();
        List<LiveFlugzeug> fliegend = alle.stream().filter(f -> !f.aufBoden()).toList();
        statistik.getChildren().clear();
        statistik.getChildren().add(zeile("Flugzeuge gesamt", zahl(alle.size())));
        statistik.getChildren().add(zeile("in der Luft", zahl(luft)));
        statistik.getChildren().add(zeile("am Boden", zahl(alle.size() - luft)));
        statistik.getChildren().add(zeile("angezeigt", zahl(sichtbar.size())));
        fliegend.stream().max(Comparator.comparingDouble(LiveFlugzeug::flughoehe)).ifPresent(f ->
                statistik.getChildren().add(zeile("am höchsten", f.name() + "  " + zahl(Math.round(f.flughoehe())) + " m")));
        fliegend.stream().filter(f -> f.geschwindigkeitKmh() != null)
                .max(Comparator.comparingDouble(LiveFlugzeug::geschwindigkeitKmh)).ifPresent(f ->
                        statistik.getChildren().add(zeile("am schnellsten",
                                f.name() + "  " + zahl(Math.round(f.geschwindigkeitKmh())) + " km/h")));
        fliegend.stream().mapToDouble(LiveFlugzeug::flughoehe).average().ifPresent(h ->
                statistik.getChildren().add(zeile("Ø Flughöhe", zahl(Math.round(h)) + " m")));

        // Höhenverteilung
        statistik.getChildren().add(ueberschrift("Höhenverteilung"));
        String[] baender = {"unter 3 km", "3 – 6 km", "6 – 9 km", "9 – 12 km", "über 12 km"};
        long[] anzahl = new long[5];
        for (LiveFlugzeug f : fliegend) {
            anzahl[(int) Math.min(4, f.flughoehe() / 3000)]++;
        }
        long max = java.util.Arrays.stream(anzahl).max().orElse(1);
        for (int i = 0; i < 5; i++) {
            Color farbe = FlugzeugEbene.farbe(FlugzeugEbene.Farbmodus.HOEHE, Math.min(1, (i * 3000 + 1500) / 12500.0));
            statistik.getChildren().add(balken(baender[i], anzahl[i], max, farbe));
        }

        // Länder
        statistik.getChildren().add(ueberschrift("Häufigste Herkunftsländer"));
        Map<String, Long> laender = alle.stream().filter(f -> f.herkunftsland() != null)
                .collect(Collectors.groupingBy(LiveFlugzeug::herkunftsland, Collectors.counting()));
        List<Map.Entry<String, Long>> top = laender.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(6).toList();
        long maxLand = top.isEmpty() ? 1 : top.get(0).getValue();
        for (Map.Entry<String, Long> e : top) {
            statistik.getChildren().add(balken(e.getKey(), e.getValue(), maxLand, Color.web("#5aa9ff")));
        }
    }

    /** Fehlermeldung ohne technische Details, z. B. „Keine Verbindung zu opensky-network.org“. */
    static String kurz(String fehler) {
        String text = fehler.replaceAll(":\\s*java\\.[\\w.]+(Exception|Error).*$", "");
        return text.length() > 90 ? text.substring(0, 90) + " …" : text;
    }

    private static Node ueberschrift(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("zwischentitel");
        return l;
    }

    private static Node zeile(String name, String wert) {
        Label n = new Label(name);
        Label w = new Label(wert);
        w.getStyleClass().add("wert");
        Region luecke = new Region();
        HBox.setHgrow(luecke, Priority.ALWAYS);
        return new HBox(n, luecke, w);
    }

    private static Node balken(String name, long wert, long max, Color farbe) {
        Label n = new Label(name);
        n.setPrefWidth(110);
        n.setMinWidth(110);
        Rectangle r = new Rectangle(Math.max(2, 80.0 * wert / Math.max(1, max)), 10, farbe);
        r.setArcWidth(4);
        r.setArcHeight(4);
        Label w = new Label(zahl(wert));
        w.getStyleClass().add("hinweis-klein");
        w.setMinWidth(Region.USE_PREF_SIZE);
        HBox box = new HBox(6, n, r, w);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    private void statusZeigen() {
        FlugDaten.Stand s = daten.letzterStand();
        StringBuilder text = new StringBuilder();
        text.append(s.quelle() == FlugDaten.Quelle.OPENSKY ? "● " : "○ ").append(s.quelle());
        if (s.stand() != null) {
            text.append(" · Stand ").append(LocalTime.ofInstant(s.stand(), ZoneId.systemDefault()).format(UHR));
        }
        if (s.naechste() != null) {
            long sek = Math.max(0, Duration.between(Instant.now(), s.naechste()).getSeconds());
            text.append(" · nächste in ").append(sek >= 120 ? (sek / 60) + " min" : sek + " s");
        }
        if (s.guthaben() != null) {
            text.append(" · Guthaben ").append(s.guthaben());
        }
        if (s.fehler() != null) {
            text.append(" · ⚠ ").append(kurz(s.fehler()));
        }
        status.setText(text.toString());
        status.setTooltip(s.fehler() == null ? null : new Tooltip(s.fehler()));
        status.getStyleClass().removeAll("status-fehler", "status-ok");
        status.getStyleClass().add(s.fehler() != null ? "status-fehler" : "status-ok");
        if (auswahl != null) {
            infoWerte();
        }
    }

    private void legendeAktualisieren() {
        legendeBild.setImage(ebene.legendenBild());
        for (int i = 0; i < 3; i++) {
            legendeText[i].setText(ebene.getFarbmodus().legende[i]);
            legendeText[i].getStyleClass().setAll("label", "hinweis-klein");
        }
    }

    // ---- Auswahl und Info ------------------------------------------------------------------------

    private void geklickt(MouseEvent e) {
        if (e.getButton() != MouseButton.PRIMARY || !e.isStillSincePress()) {
            return;
        }
        ebene.naechstesFlugzeug(e.getScreenX(), e.getScreenY(), 14).ifPresent(f -> auswaehlen(f, false));
    }

    private long letztesSchweben;

    private void schweben(MouseEvent e) {
        long jetzt = System.nanoTime();
        if (jetzt - letztesSchweben < 120_000_000L) {
            return;
        }
        letztesSchweben = jetzt;
        Optional<LiveFlugzeug> f = ebene.naechstesFlugzeug(e.getScreenX(), e.getScreenY(), 10);
        if (f.isEmpty()) {
            schwebeInfo.setVisible(false);
            globusBereich.setCursor(null);
            return;
        }
        LiveFlugzeug flug = f.get();
        schwebeInfo.setText(flug.name() + "  ·  " + zahl(Math.round(flug.flughoehe())) + " m  ·  "
                + (flug.geschwindigkeitKmh() == null ? "-" : zahl(Math.round(flug.geschwindigkeitKmh()))) + " km/h"
                + (flug.herkunftsland() != null ? "  ·  " + flug.herkunftsland() : ""));
        schwebeInfo.autosize();
        schwebeInfo.relocate(e.getX() + 14, e.getY() + 14);
        schwebeInfo.setVisible(true);
        globusBereich.setCursor(javafx.scene.Cursor.HAND);
    }

    private void suchen(String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        String s = text.strip().toUpperCase(Locale.ROOT);
        Optional<LiveFlugzeug> treffer = alle.stream().filter(f -> s.equals(upper(f.rufzeichen()))).findFirst()
                .or(() -> alle.stream().filter(f -> s.equalsIgnoreCase(f.icao24())).findFirst())
                .or(() -> alle.stream().filter(f -> upper(f.rufzeichen()).startsWith(s))
                        .min(Comparator.comparing(LiveFlugzeug::name)));
        if (treffer.isEmpty()) {
            suche.getStyleClass().add("fehler");
            suche.setTooltip(new Tooltip("„" + text.strip() + "“ ist gerade nicht in der Luft (oder nicht im Gebiet)"));
            new Timeline(new KeyFrame(javafx.util.Duration.seconds(1.5), e -> suche.getStyleClass().remove("fehler"))).play();
            return;
        }
        LiveFlugzeug f = treffer.get();
        if (!filter.passt(f)) {
            filterZuruecksetzen.run(); // sonst wäre es nicht zu sehen
            if (!filter.passt(f)) {
                filter = filter.wo(FlugFilter.Wo.ALLE);
                filterAnwenden();
            }
        }
        auswaehlen(f, true);
    }

    private static String upper(String s) {
        return s == null ? "" : s.toUpperCase(Locale.ROOT);
    }

    private void auswaehlen(LiveFlugzeug f, boolean hinfliegen) {
        auswahl = f.icao24();
        details = null;
        ebene.setAuswahl(auswahl);
        infoAufbauen(f);
        info.setVisible(true);
        info.setManaged(true);
        daten.details(f, d -> {
            if (d.icao24().equals(auswahl)) {
                details = d;
                ebene.aktuell(auswahl).ifPresent(this::infoAufbauen);
                nachZeichnen();
            }
        });
        if (hinfliegen) {
            steuerung.hinDrehen(f.breitengrad(), f.laengengrad(), 1.6);
        }
        nachZeichnen();
    }

    private void abwaehlen() {
        auswahl = null;
        details = null;
        folgen = false;
        ebene.setAuswahl(null);
        routen.leeren();
        info.setVisible(false);
        info.setManaged(false);
    }

    /** Nach jedem Neuzeichnen der Flugzeuge: Route und Infos nachführen, ggf. folgen. */
    private void nachZeichnen() {
        if (auswahl == null) {
            return;
        }
        Optional<LiveFlugzeug> f = ebene.aktuell(auswahl);
        if (f.isEmpty()) {
            routen.leeren();
            return;
        }
        LiveFlugzeug flug = f.get();
        routen.zeigen(flug, details == null ? null : details.route().orElse(null), daten.spur(auswahl), ebene,
                0.8 + 5 * massstab);
        if (folgen) {
            steuerung.hinDrehen(flug.breitengrad(), flug.laengengrad(), 0.8);
        }
        infoWerte();
    }

    // Felder des Info-Bereichs, die sich laufend ändern
    private final Label infoHoehe = new Label();
    private final Label infoTempo = new Label();
    private final Label infoKurs = new Label();
    private final Label infoSteig = new Label();
    private final Label infoPosition = new Label();
    private final Label infoKontakt = new Label();
    private final Label infoFortschritt = new Label();
    private final ProgressBar fortschritt = new ProgressBar(0);

    private void infoAufbauen(LiveFlugzeug f) {
        info.getChildren().clear();
        info.setPrefWidth(330);
        info.setMaxWidth(330);

        Label name = new Label(f.name());
        name.getStyleClass().add("info-titel");
        Button schliessen = new Button("✕");
        schliessen.getStyleClass().add("schliessen");
        schliessen.setOnAction(e -> abwaehlen());
        Region luecke = new Region();
        HBox.setHgrow(luecke, Priority.ALWAYS);
        HBox kopf = new HBox(8, name, luecke, schliessen);
        kopf.setAlignment(Pos.CENTER_LEFT);
        info.getChildren().add(kopf);

        FlugzeugInfo typ = details == null ? null : details.info().orElse(null);
        FlugRoute route = details == null ? null : details.route().orElse(null);

        if (f.notfall()) {
            Label alarm = new Label("⚠  Squawk " + f.squawk() + ": " + f.notfallText());
            alarm.getStyleClass().add("notfall");
            alarm.setMaxWidth(Double.MAX_VALUE);
            info.getChildren().add(alarm);
        }

        if (route != null) {
            Label airline = new Label(route.airline() != null ? route.airline() : "");
            airline.getStyleClass().add("untertitel");
            Label strecke = new Label((route.start() != null ? route.start().kurz() : "?") + "  →  "
                    + (route.ziel() != null ? route.ziel().kurz() : "?"));
            strecke.getStyleClass().add("strecke");
            strecke.setWrapText(true);
            fortschritt.setMaxWidth(Double.MAX_VALUE);
            infoFortschritt.getStyleClass().add("hinweis-klein");
            infoFortschritt.setWrapText(true);
            info.getChildren().addAll(airline, strecke, fortschritt, infoFortschritt);
        } else if (details == null) {
            Label laden = new Label("lade Typ und Route …");
            laden.getStyleClass().add("hinweis-klein");
            info.getChildren().add(laden);
        } else {
            Label unbekannt = new Label(details.fehler() != null ? "Route nicht geladen: " + details.fehler()
                    : "Route unbekannt");
            unbekannt.getStyleClass().add("hinweis-klein");
            unbekannt.setWrapText(true);
            info.getChildren().add(unbekannt);
        }

        if (typ != null && typ.fotoUrl() != null) {
            ImageView foto = new ImageView();
            foto.setFitWidth(306);
            foto.setPreserveRatio(true);
            info.getChildren().add(foto);
            String icao = f.icao24();
            daten.bild(typ.fotoUrl(), bytes -> {
                if (icao.equals(auswahl)) {
                    foto.setImage(new Image(new ByteArrayInputStream(bytes)));
                }
            });
        }

        GridPane g = raster();
        g.getStyleClass().add("werte");
        int z = 0;
        if (typ != null) {
            String modell = ((typ.hersteller() != null ? typ.hersteller() + " " : "") + (typ.typ() != null ? typ.typ() : "")).strip();
            g.addRow(z++, name("Flugzeugtyp"), wert(modell.isEmpty() ? "-" : modell
                    + (typ.icaoTyp() != null ? " (" + typ.icaoTyp() + ")" : "")));
            g.addRow(z++, name("Kennzeichen"), wert(typ.kennzeichen()));
            g.addRow(z++, name("Halter"), wert(typ.besitzer()));
        }
        g.addRow(z++, name("Land"), wert(f.herkunftsland()));
        g.addRow(z++, name("Höhe"), infoHoehe);
        g.addRow(z++, name("Tempo"), infoTempo);
        g.addRow(z++, name("Kurs"), infoKurs);
        g.addRow(z++, name("Steigrate"), infoSteig);
        g.addRow(z++, name("Squawk"), wert(f.squawk()));
        g.addRow(z++, name("Kategorie"), wert(f.kategorieText()));
        g.addRow(z++, name("Quelle"), wert(f.positionsquelleText() + (f.spi() ? " · SPI" : "")));
        g.addRow(z++, name("Position"), infoPosition);
        g.addRow(z++, name("Letzte Meldung"), infoKontakt);
        g.addRow(z++, name("ICAO-24"), wert(f.icao24()));
        for (Label l : new Label[] {infoHoehe, infoTempo, infoKurs, infoSteig, infoPosition, infoKontakt}) {
            l.getStyleClass().setAll("label", "wert");
        }
        info.getChildren().add(g);

        Button hin = new Button("Hinfliegen");
        hin.setOnAction(e -> ebene.aktuell(auswahl).ifPresent(a -> steuerung.hinDrehen(a.breitengrad(), a.laengengrad(), 1.2)));
        ToggleButton folgenKnopf = new ToggleButton("Folgen");
        folgenKnopf.setSelected(folgen);
        folgenKnopf.setOnAction(e -> folgen = folgenKnopf.isSelected());
        info.getChildren().add(new HBox(8, hin, folgenKnopf));
        infoWerte();
    }

    /** Werte im Info-Bereich, die sich laufend ändern (Höhe, Position, Fortschritt …). */
    private void infoWerte() {
        if (auswahl == null) {
            return;
        }
        Optional<LiveFlugzeug> aktuell = ebene.aktuell(auswahl);
        if (aktuell.isEmpty()) {
            infoKontakt.setText("nicht mehr empfangen");
            return;
        }
        LiveFlugzeug f = aktuell.get();
        infoHoehe.setText(f.aufBoden() ? "am Boden" : zahl(Math.round(f.flughoehe())) + " m  ("
                + zahl(Math.round(f.flughoehe() / 0.3048)) + " ft)");
        infoTempo.setText(f.geschwindigkeitKmh() == null ? "-" : zahl(Math.round(f.geschwindigkeitKmh())) + " km/h  ("
                + zahl(Math.round(f.geschwindigkeitKnoten())) + " kn)");
        infoKurs.setText(f.kursGrad() == null ? "-" : String.format(Locale.GERMANY, "%.0f°  %s  %s", f.kursGrad(),
                pfeil(f.kursGrad()), himmelsrichtung(f.kursGrad())));
        infoSteig.setText(f.steigrateMs() == null ? "-" : Math.abs(f.steigrateMs()) < 0.5 ? "hält Höhe"
                : String.format(Locale.GERMANY, "%+.1f m/s  (%s)", f.steigrateMs(), f.steigrateMs() > 0 ? "steigt" : "sinkt"));
        infoPosition.setText(String.format(Locale.GERMANY, "%.3f° %s, %.3f° %s", Math.abs(f.breitengrad()),
                f.breitengrad() >= 0 ? "N" : "S", Math.abs(f.laengengrad()), f.laengengrad() >= 0 ? "O" : "W"));
        Instant kontakt = f.letzterKontakt();
        infoKontakt.setText(kontakt == null ? "-" : "vor " + Math.max(0, Duration.between(kontakt, Instant.now()).getSeconds())
                + " s (" + LocalTime.ofInstant(kontakt, ZoneId.systemDefault()).format(UHR) + ")");

        FlugRoute route = details == null ? null : details.route().orElse(null);
        if (route != null && route.start() != null && route.ziel() != null && route.start().hatPosition()
                && route.ziel().hatPosition()) {
            Flughafen a = route.start();
            Flughafen b = route.ziel();
            double geflogen = Geo.entfernungKm(a.breitengrad(), a.laengengrad(), f.breitengrad(), f.laengengrad());
            double rest = Geo.entfernungKm(f.breitengrad(), f.laengengrad(), b.breitengrad(), b.laengengrad());
            fortschritt.setProgress(geflogen / Math.max(1, geflogen + rest));
            String ankunft = "";
            if (f.geschwindigkeitKmh() != null && f.geschwindigkeitKmh() > 150 && !f.aufBoden()) {
                Instant eta = Instant.now().plusSeconds((long) (rest / f.geschwindigkeitKmh() * 3600));
                ankunft = " · Ankunft ca. " + LocalTime.ofInstant(eta, ZoneId.systemDefault()).format(UHR_KURZ) + " Uhr";
            }
            infoFortschritt.setText(zahl(Math.round(geflogen)) + " km geflogen · noch " + zahl(Math.round(rest)) + " km"
                    + ankunft + "\nRoute laut adsbdb (gehört zum Rufzeichen, nicht immer exakt)");
        }
    }

    private static Label name(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("hinweis-klein");
        return l;
    }

    private static Label wert(String text) {
        Label l = new Label(text == null || text.isBlank() ? "-" : text);
        l.getStyleClass().add("wert");
        l.setWrapText(true);
        return l;
    }

    static String himmelsrichtung(double kurs) {
        String[] r = {"N", "NO", "O", "SO", "S", "SW", "W", "NW"};
        return r[(int) Math.round(((kurs % 360) + 360) % 360 / 45) % 8];
    }

    private static String pfeil(double kurs) {
        String[] p = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
        return p[(int) Math.round(((kurs % 360) + 360) % 360 / 45) % 8];
    }

    private static String zahl(long wert) {
        return String.format(Locale.GERMANY, "%,d", wert);
    }

    // ---- Tastatur und Bildrate ------------------------------------------------------------------

    private void tastatur() {
        sceneProperty().addListener((o, alt, szene) -> {
            if (szene == null) {
                return;
            }
            szene.getAccelerators().put(new KeyCodeCombination(KeyCode.F, KeyCombination.SHORTCUT_DOWN), suche::requestFocus);
            szene.getAccelerators().put(new KeyCodeCombination(KeyCode.F5), daten::jetztLaden);
            szene.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
                if (e.getTarget() instanceof TextField) {
                    if (e.getCode() == KeyCode.ESCAPE) {
                        globusBereich.requestFocus();
                    }
                    return;
                }
                switch (e.getCode()) {
                    case ESCAPE -> abwaehlen();
                    case F -> {
                        if (auswahl != null) {
                            folgen = !folgen;
                            ebene.aktuell(auswahl).ifPresent(this::infoAufbauen);
                        }
                    }
                    case H -> {
                        seite.setVisible(!seite.isVisible());
                        seite.setManaged(seite.isVisible());
                    }
                    default -> {
                        return;
                    }
                }
                e.consume();
            });
        });
    }

    private void bildrate() {
        new AnimationTimer() {
            private long start;
            private int bilder;

            @Override
            public void handle(long jetzt) {
                if (start == 0) {
                    start = jetzt;
                }
                bilder++;
                if (jetzt - start >= 1_000_000_000L) {
                    fps.setText(String.format(Locale.GERMANY, "%d FPS · %,d Dreiecke", bilder, ebene.dreiecke()));
                    bilder = 0;
                    start = jetzt;
                }
            }
        }.start();
    }
}
