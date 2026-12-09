import javafx.geometry.Point3D;
import javafx.scene.Group;
import javafx.scene.paint.Color;
import javafx.scene.shape.MeshView;

import java.util.List;

public class Country {

    private final String name;
    private final Color color;
    private final List<List<GeoPoint>> polygons;
    private MeshView mesh;
    private MeshView fillMesh;
    private MeshView borderMesh;
    private Group borderGroup;

    public Group getBorderGroup() {
        return borderGroup;
    }

    public void setBorderGroup(Group borderGroup) {
        this.borderGroup = borderGroup;
    }

    public MeshView getFillMesh() {
        return fillMesh;
    }

    public void setFillMesh(MeshView fillMesh) {
        this.fillMesh = fillMesh;
    }

    public MeshView getBorderMesh() {
        return borderMesh;
    }

    public void setBorderMesh(MeshView borderMesh) {
        this.borderMesh = borderMesh;
    }

    public Country(
            String name,
            Color color,
            List<List<GeoPoint>> polygons
    ) {
        this.name = name;
        this.color = color;
        this.polygons = polygons;
    }

    public MeshView getMesh() {
        return mesh;
    }

    public void setMesh(MeshView mesh) {
        this.mesh = mesh;
    }

    public String getName() {
        return name;
    }

    public Color getColor() {
        return color;
    }

    public List<List<GeoPoint>> getPolygons() {
        return polygons;
    }
}