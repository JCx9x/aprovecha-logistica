package logistica.juncan.shared;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.PrecisionModel;

/**
 * Posición WGS84 tal como viaja en la API ({@code {"lat": 37.39, "lon": -5.98}}). En la base de
 * datos se guarda como {@code geography(Point, 4326)}, con el orden (lon, lat) de PostGIS.
 */
public record GeoPoint(
        @NotNull @DecimalMin("-90") @DecimalMax("90") Double lat,
        @NotNull @DecimalMin("-180") @DecimalMax("180") Double lon) {

    public static final int SRID = 4326;
    private static final GeometryFactory FACTORY = new GeometryFactory(new PrecisionModel(), SRID);

    public Point toPoint() {
        return FACTORY.createPoint(new Coordinate(lon, lat));
    }

    public static GeoPoint from(Point point) {
        return point == null ? null : new GeoPoint(point.getY(), point.getX());
    }

    /** Línea que une los puntos en orden (ruta provisional o geometría de un tramo). */
    public static LineString line(Point... points) {
        Coordinate[] coords = new Coordinate[points.length];
        for (int i = 0; i < points.length; i++) {
            coords[i] = points[i].getCoordinate();
        }
        return FACTORY.createLineString(coords);
    }
}
