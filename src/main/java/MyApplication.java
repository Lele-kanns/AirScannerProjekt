import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import javafx.application.Application;
import javafx.geometry.Point3D;
import javafx.geometry.Pos;
import javafx.scene.*;
import javafx.scene.control.Button;
import javafx.scene.image.Image;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.PhongMaterial;
import javafx.scene.shape.*;
import javafx.scene.text.Text;
import javafx.scene.transform.Rotate;
import javafx.stage.Stage;
import earcut4j.Earcut;
import java.io.File;
import java.util.*;

public class MyApplication extends Application {

    public double earthRadius = 6371;

    private double anchorX;
    private double anchorY;

    // CHANGED: Remember which mouse button started the drag
    private MouseButton dragButton;

    private final Rotate rotateX = new Rotate(0, Rotate.X_AXIS);
    private final Rotate rotateY = new Rotate(0, Rotate.Y_AXIS);

    private PerspectiveCamera camera;
    private double cameraDistance = 25000;

    // GEÄNDERT: Die Kameragruppe kippt um einen Punkt auf der Erdoberfläche.
    private final Group cameraPivot = new Group();
    private final Rotate cameraTiltTransform = new Rotate(0, Rotate.X_AXIS);

    public LatLon planeLocation = new LatLon();

    private static final double MIN_DISTANCE = 7000;
    private static final double MAX_DISTANCE = 25000;

    private final Map<String, Country> countries = new HashMap<>();

    private final Random random = new Random();

    private Color randomCountryColor() {

        return Color.hsb(random.nextDouble() * 360, 0.6, 0.8);
    }

    @Override
    public void start(Stage stage) {

       // Test.load();

        // Start menu
        Text title = new Text("Earth Viewer");
        title.setFill(Color.WHITE);
        title.setStyle("-fx-font-size: 40px;");

        Button startButton = new Button("Start");
        startButton.setPrefSize(200, 60);

        VBox menuRoot = new VBox(30);
        menuRoot.setAlignment(Pos.CENTER);
        menuRoot.getChildren().addAll(title, startButton);
        menuRoot.setStyle("-fx-background-color: black;");

        Scene menuScene = new Scene(menuRoot, 1000, 700);

        // Earth and country markers
        Group root = new Group();

        Sphere sphere = new Sphere((int) earthRadius);

        Image earthTexture = new Image(getClass().getResource("/earth.jpg").toExternalForm());

        PhongMaterial material = new PhongMaterial();
        material.setDiffuseMap(earthTexture);
        sphere.setMaterial(material);

        root.getChildren().add(sphere);

        sphere.setVisible(false);


        Group countryFillLayer = new Group();
        Group countryBorderLayer = new Group();

        root.getChildren().add(countryFillLayer);

        root.getChildren().add(countryBorderLayer);


        loadGeoJson(countryFillLayer, countryBorderLayer);
        loadCoastlines(root);
        FlugzeugEbene flugzeugEbene = new FlugzeugEbene(earthRadius); // Live-Flugzeuge als 3D-Modelle
        root.getChildren().add(flugzeugEbene);

        countries.forEach((key, value) -> System.out.println(key + ": " + value));





        // Rotate the Earth and its markers
        root.getTransforms().addAll(rotateX, rotateY);

        // GEÄNDERT: Die Kamera erbt die Drehung ihres Elternknotens.
        cameraPivot.setTranslateZ(-earthRadius);
        cameraPivot.getTransforms().add(cameraTiltTransform);

        // Camera
        camera = new PerspectiveCamera(true);
        camera.setTranslateZ(-(cameraDistance - earthRadius));
        camera.setNearClip(1);
        camera.setFarClip(1000000);
        cameraPivot.getChildren().add(camera);

        // CHANGED: Earth and camera pivot are separate scene elements
        Group sceneRoot = new Group(root, cameraPivot);
        // GEÄNDERT: Der Globus ist eine SubScene, darüber liegt die Bedienoberfläche
        SubScene globus = new SubScene(sceneRoot, 1000, 700, true, SceneAntialiasing.BALANCED);
        globus.setFill(Color.BLACK);
        globus.setCamera(camera);
        Oberflaeche oberflaeche = new Oberflaeche(globus, root, flugzeugEbene, rotateX, rotateY, camera, earthRadius);
        Scene scene = new Scene(oberflaeche, 1400, 860);
        Pane eingabe = oberflaeche.globusBereich(); // Maussteuerung nur über dem Globus, nicht über den Bedienelementen

        // CHANGED: Capture mouse presses, releases, and drags
        eingabe.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
            anchorX = e.getSceneX();
            anchorY = e.getSceneY();
            dragButton = e.getButton();
        });

        eingabe.addEventFilter(MouseEvent.MOUSE_RELEASED, e -> {
            dragButton = null;
        });

        eingabe.addEventFilter(MouseEvent.MOUSE_DRAGGED, e -> {
            double deltaX = e.getSceneX() - anchorX;
            double deltaY = e.getSceneY() - anchorY;

            if (dragButton == MouseButton.PRIMARY) {
                // Left mouse button: rotate the Earth
                rotateY.setAngle(rotateY.getAngle() - deltaX * 0.3);
                rotateX.setAngle(rotateX.getAngle() + deltaY * 0.3);

            } else if (dragButton == MouseButton.SECONDARY) {
                // GEÄNDERT: Nach oben ziehen kippt, nach unten ziehen richtet auf.
                double tilt = cameraTiltTransform.getAngle() - deltaY * 0.3;
                cameraTiltTransform.setAngle(Math.max(0, Math.min(80, tilt)));
            }

            anchorX = e.getSceneX();
            anchorY = e.getSceneY();
        });
        // END CHANGED

        // Zoom with the mouse wheel
        eingabe.setOnScroll(event -> {

            double normalized = (cameraDistance - MIN_DISTANCE) / (MAX_DISTANCE - MIN_DISTANCE);

            double factor = 1 + normalized * 14;

            cameraDistance *= Math.exp(-event.getDeltaY() * factor * 0.0003);

            cameraDistance = Math.max(MIN_DISTANCE, Math.min(MAX_DISTANCE, cameraDistance));

            // CHANGED: Position camera relative to the pivot
            camera.setTranslateZ(-(cameraDistance - earthRadius));
        });

        startButton.setOnAction(event -> stage.setScene(scene));

        stage.setTitle("AirScanner");
        stage.setScene(menuScene);
        stage.show();
    }


    ///////////////////// *AB HIER SIND METHODEN* /////////////////////////////////////////

    private List<GeoPoint> processPolygon(JsonNode polygon) {

        JsonNode outerRing = polygon.get(0);

        List<GeoPoint> points = new ArrayList<>();

        for (JsonNode coordinate : outerRing) {

            double lon = coordinate.get(0).asDouble();
            double lat = coordinate.get(1).asDouble();

            points.add(new GeoPoint(lat, lon));
        }

        return points;
    }

    //////////////////////////////////////////////////////////////////////////////////

    private Point3D to3D(GeoPoint point, double radius) {

        return planeLocation.geoToPoint(point.lat(), point.lon(), radius);
    }

    ///////////////////////////////////////////////////////////////////////////////////////

    private Node createConnection(Point3D origin, Point3D target, Color color) {

        Point3D diff = target.subtract(origin);

        double height = diff.magnitude();

        Point3D midpoint = origin.midpoint(target);

        Cylinder cylinder =
                new Cylinder(2, height);

        cylinder.setMaterial(
                new PhongMaterial(color)
        );

        cylinder.setTranslateX(midpoint.getX());
        cylinder.setTranslateY(midpoint.getY());
        cylinder.setTranslateZ(midpoint.getZ());

        Point3D yAxis = new Point3D(0, 1, 0);

        Point3D axisOfRotation = yAxis.crossProduct(diff);

        double angle = Math.toDegrees(Math.acos(yAxis.normalize().dotProduct(diff.normalize())));

        if (axisOfRotation.magnitude() > 0) {

            cylinder.getTransforms().add(new Rotate(angle, axisOfRotation));
        }

        return cylinder;
    }

    ////////////////////////////////////////////////////////////////////////////////////////////////////////

    private Group buildCountryBorders(List<GeoPoint> points, Color color) {

        Group borders = new Group();

        for (int i = 0; i < points.size(); i++) {

            Point3D start = to3D(points.get(i), earthRadius );

            Point3D end = to3D(points.get((i + 1) % points.size()), earthRadius );

            Node line = createConnection(start, end, color);

            borders.getChildren().add(line);
        }

        return borders;
    }

    ////////////////////////////////////////////////////////////////////////////////////////////////

    private MeshView buildCountryFill(List<GeoPoint> polygon, Color color) {

        if (polygon.size() > 2 && polygon.get(0).equals(polygon.get(polygon.size() - 1))) {

            polygon = new ArrayList<>(polygon);

            polygon.remove(polygon.size() - 1);
        }

        double centerLat = 0;
        double centerLon = 0;

        for (GeoPoint point : polygon) {

            centerLat += point.lat();
            centerLon += point.lon();
        }

        centerLat /= polygon.size();
        centerLon /= polygon.size();

        double[] vertices = new double[polygon.size() * 2];

        for (int i = 0; i < polygon.size(); i++) {

            GeoPoint point = polygon.get(i);

            double x = (point.lon() - centerLon) * Math.cos(Math.toRadians(centerLat));

            double y = point.lat() - centerLat;
            vertices[i * 2] = x;
            vertices[i * 2 + 1] = y;
        }

        List<Integer> triangles = Earcut.earcut(vertices);

        TriangleMesh mesh = new TriangleMesh();

        for (GeoPoint point : polygon) {

            Point3D p = planeLocation.geoToPoint(point.lat(), point.lon(), earthRadius );

            mesh.getPoints().addAll((float) p.getX(), (float) p.getY(), (float) p.getZ());
        }

        mesh.getTexCoords().addAll(0, 0);

        for (int i = 0; i < triangles.size(); i += 3) {

            mesh.getFaces().addAll(triangles.get(i), 0, triangles.get(i + 1), 0, triangles.get(i + 2), 0);
        }

        MeshView meshView = new MeshView(mesh);

        meshView.setCullFace(CullFace.BACK);

        PhongMaterial material = new PhongMaterial();

        material.setDiffuseColor(color);

        meshView.setMaterial(material);

        return meshView;
    }

    ////////////////////////////////////////////////////////////////////////////////////////////////////////

    private void loadGeoJson(Group fillLayer, Group borderLayer) {

        try {

            ObjectMapper mapper = new ObjectMapper();

            JsonNode json = mapper.readTree(new File("src/main/resources/countries.geojson"));

            JsonNode features = json.get("features");

            System.out.println("Feature count: " + features.size());

            for (JsonNode feature : features) {

                JsonNode properties = feature.get("properties");

                String countryName = properties != null && properties.get("ADMIN") != null ? properties.get("ADMIN").asText() : "UNKNOWN";

                JsonNode geometry = feature.get("geometry");

                if (geometry == null) {
                    continue;
                }

                String type = geometry.get("type").asText();

                List<List<GeoPoint>> polygons = new ArrayList<>();

                if ("Polygon".equals(type)) {
                    polygons.add(processPolygon(geometry.get("coordinates")));
                }

                else if ("MultiPolygon".equals(type)) {

                    for (JsonNode polygon : geometry.get("coordinates")) {
                        polygons.add(processPolygon(polygon));
                    }
                }

                else {
                    continue;
                }

                Color color = randomCountryColor();

                Country country = new Country(countryName, color, polygons);

                Group countryBorders = new Group();

                for (List<GeoPoint> polygon : polygons) {

                    Group borderGroup = buildCountryBorders(polygon, color);

                    countryBorders.getChildren().add(borderGroup);

                    MeshView fill = buildCountryFill(polygon, color);
                    fillLayer.getChildren().add(fill);
                }

                country.setBorderGroup(countryBorders);

                countries.put(countryName, country
                );

                fillLayer.getChildren().add(countryBorders);
                borderLayer.getChildren().add(countryBorders);
            }

            System.out.println("Countries loaded: " + countries.size());

        } catch (Exception e) {

            e.printStackTrace();
        }
    }


    ////////////////////////////////////////////////////////////////////////////////////**Ab Hier kanst du die sachen Bearbeiten Leandro Coastlines

    private void loadCoastlines(Group root) {

        try {

            ObjectMapper mapper = new ObjectMapper();

            JsonNode json = mapper.readTree(new File("src/main/resources/coastlines.geojson"));

            JsonNode features = json.get("features");

            for (JsonNode feature : features) {

                JsonNode geometry = feature.get("geometry");

                if (geometry == null) {
                    continue;
                }

                String type = geometry.get("type").asText();

                if ("LineString".equals(type)) {
                    processLineString(geometry.get("coordinates"), root);
                }

                if ("MultiLineString".equals(type)) {

                    for (JsonNode line : geometry.get("coordinates")) {
                        processLineString(line, root);
                    }
                }
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /////////////////////////////////////////////////////////////////////////////////////////////////////

    private void processLineString(JsonNode line, Group root) {

        for (JsonNode coordinate : line) {

            double lon = coordinate.get(0).asDouble();
            double lat = coordinate.get(1).asDouble();

            Point3D point = planeLocation.geoToPoint(lat, lon, earthRadius + 25);

            Sphere marker = new Sphere(8);

            marker.setMaterial(new PhongMaterial(Color.LIME));

            marker.setTranslateX(point.getX());
            marker.setTranslateY(point.getY());
            marker.setTranslateZ(point.getZ());

            root.getChildren().add(marker);
        }
    }
}
