import javafx.geometry.Point3D;

public class LatLon {

    public Point3D geoToPoint(double latitude, double longitude, double radius) {

        double latRad = Math.toRadians(latitude);
        double lonRad = Math.toRadians(-longitude);

        double x = radius * Math.cos(latRad) * Math.sin(lonRad);

        double y = -radius * Math.sin(latRad);

        double z = radius * Math.cos(latRad) * Math.cos(lonRad);

        return new Point3D(x, y, z);
    }
}
