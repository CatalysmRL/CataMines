package me.catalysmrl.catamines.worldedit;

import com.sk89q.worldedit.math.BlockVector2;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.math.Vector2;
import com.sk89q.worldedit.math.Vector3;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.regions.CylinderRegion;
import com.sk89q.worldedit.regions.EllipsoidRegion;
import com.sk89q.worldedit.regions.Polygonal2DRegion;
import com.sk89q.worldedit.regions.Region;

import java.util.ArrayList;
import java.util.List;

/**
 * Points along the outline of a region, in world coordinates (block edges, not centers), for showing it with
 * particles: the edges of boxes, the rims and sides of cylinders and polygons, three rings of spheres (and the cut
 * of a cut sphere). Other shapes get the box around them.
 */
public final class RegionOutline {

    /** At most this many points; larger outlines get further apart. */
    public static final int MAX_POINTS = 2500;
    private static final double STEP = 0.5;

    private final List<Vector3> points = new ArrayList<>();
    private final double step;

    private RegionOutline(double step) {
        this.step = step;
    }

    public static List<Vector3> of(Region region) {
        RegionOutline outline = new RegionOutline(STEP);
        outline.add(region);
        if (outline.points.size() <= MAX_POINTS)
            return outline.points;
        // Same shape, points further apart
        RegionOutline coarse = new RegionOutline(STEP * outline.points.size() / MAX_POINTS);
        coarse.add(region);
        return coarse.points;
    }

    private void add(Region region) {
        switch (region) {
            case CutRegion cut when cut.inner() instanceof EllipsoidRegion e ->
                    ellipsoid(e, cut.getMinimumPoint().y(), cut.getMaximumPoint().y() + 1);
            case EllipsoidRegion e -> ellipsoid(e, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY);
            case CylinderRegion c -> {
                Vector2 r = c.getRadius().add(0.5, 0.5);
                double cx = c.getCenter().x() + 0.5, cz = c.getCenter().z() + 0.5;
                double bottom = c.getMinimumY(), top = c.getMaximumY() + 1;
                ring(cx, bottom, cz, r.x(), r.z());
                ring(cx, top, cz, r.x(), r.z());
                line(cx + r.x(), bottom, cz, cx + r.x(), top, cz);
                line(cx - r.x(), bottom, cz, cx - r.x(), top, cz);
                line(cx, bottom, cz + r.z(), cx, top, cz + r.z());
                line(cx, bottom, cz - r.z(), cx, top, cz - r.z());
            }
            case Polygonal2DRegion p -> {
                List<BlockVector2> corners = p.getPoints();
                double bottom = p.getMinimumY(), top = p.getMaximumY() + 1;
                for (int i = 0; i < corners.size(); i++) {
                    BlockVector2 a = corners.get(i), b = corners.get((i + 1) % corners.size());
                    double ax = a.x() + 0.5, az = a.z() + 0.5, bx = b.x() + 0.5, bz = b.z() + 0.5;
                    line(ax, bottom, az, bx, bottom, bz);
                    line(ax, top, az, bx, top, bz);
                    line(ax, bottom, az, ax, top, az);
                }
            }
            case CuboidRegion c -> box(c.getMinimumPoint(), c.getMaximumPoint());
            default -> box(region.getMinimumPoint(), region.getMaximumPoint());
        }
    }

    /** Rings around the middle (flat, north-south, east-west), only between {@code bottom} and {@code top}. */
    private void ellipsoid(EllipsoidRegion e, double bottom, double top) {
        Vector3 r = e.getRadius().add(0.5, 0.5, 0.5);
        Vector3 c = e.getCenter().add(0.5, 0.5, 0.5);
        if (c.y() >= bottom && c.y() <= top)
            ring(c.x(), c.y(), c.z(), r.x(), r.z());
        int steps = steps(2 * Math.PI * Math.max(r.x(), Math.max(r.y(), r.z())));
        for (int i = 0; i < steps; i++) {
            double angle = 2 * Math.PI * i / steps;
            double y = c.y() + Math.sin(angle) * r.y();
            if (y < bottom || y > top)
                continue;
            points.add(Vector3.at(c.x() + Math.cos(angle) * r.x(), y, c.z()));
            points.add(Vector3.at(c.x(), y, c.z() + Math.cos(angle) * r.z()));
        }
        // Where it's cut: the flat ring at that height
        for (double y : new double[] { bottom, top }) {
            double dy = (y - c.y()) / r.y();
            if (Double.isFinite(y) && Math.abs(dy) < 1) {
                double scale = Math.sqrt(1 - dy * dy);
                ring(c.x(), y, c.z(), r.x() * scale, r.z() * scale);
            }
        }
    }

    private void box(BlockVector3 min, BlockVector3 max) {
        double x1 = min.x(), y1 = min.y(), z1 = min.z();
        double x2 = max.x() + 1, y2 = max.y() + 1, z2 = max.z() + 1;
        for (double y : new double[] { y1, y2 }) {
            line(x1, y, z1, x2, y, z1);
            line(x1, y, z2, x2, y, z2);
            line(x1, y, z1, x1, y, z2);
            line(x2, y, z1, x2, y, z2);
        }
        line(x1, y1, z1, x1, y2, z1);
        line(x2, y1, z1, x2, y2, z1);
        line(x1, y1, z2, x1, y2, z2);
        line(x2, y1, z2, x2, y2, z2);
    }

    private void ring(double cx, double y, double cz, double rx, double rz) {
        int steps = steps(2 * Math.PI * Math.max(rx, rz));
        for (int i = 0; i < steps; i++) {
            double angle = 2 * Math.PI * i / steps;
            points.add(Vector3.at(cx + Math.cos(angle) * rx, y, cz + Math.sin(angle) * rz));
        }
    }

    private void line(double x1, double y1, double z1, double x2, double y2, double z2) {
        double length = Math.sqrt((x2 - x1) * (x2 - x1) + (y2 - y1) * (y2 - y1) + (z2 - z1) * (z2 - z1));
        int steps = steps(length);
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            points.add(Vector3.at(x1 + (x2 - x1) * t, y1 + (y2 - y1) * t, z1 + (z2 - z1) * t));
        }
    }

    private int steps(double length) {
        return Math.max(1, (int) Math.ceil(length / step));
    }
}
