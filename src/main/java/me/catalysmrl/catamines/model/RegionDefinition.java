package me.catalysmrl.catamines.model;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/** A named shape: any WorldEdit selection type, or a schematic placement. */
public sealed interface RegionDefinition {

    String world();

    /** The {@code type:} key in the file. */
    String type();

    record Cuboid(String world, Vec3 min, Vec3 max) implements RegionDefinition {
        public Cuboid {
            Objects.requireNonNull(world);
            Objects.requireNonNull(min);
            Objects.requireNonNull(max);
        }

        @Override
        public String type() {
            return "cuboid";
        }
    }

    record Poly2d(String world, List<Vec2> points, int minY, int maxY) implements RegionDefinition {
        public Poly2d {
            Objects.requireNonNull(world);
            points = List.copyOf(points);
        }

        @Override
        public String type() {
            return "poly2d";
        }
    }

    /**
     * A sphere or ellipsoid. {@code minY}/{@code maxY} cut it: only the part between them (both included) belongs to
     * it, like a dome on the ground with {@code minY} at ground level. Null = not cut there.
     */
    record Ellipsoid(String world, Vec3 center, Radius3 radius, @Nullable Integer minY, @Nullable Integer maxY)
            implements RegionDefinition {
        public Ellipsoid {
            Objects.requireNonNull(world);
            Objects.requireNonNull(center);
            Objects.requireNonNull(radius);
        }

        public Ellipsoid(String world, Vec3 center, Radius3 radius) {
            this(world, center, radius, null, null);
        }

        public boolean cut() {
            return minY != null || maxY != null;
        }

        public Ellipsoid withCut(@Nullable Integer minY, @Nullable Integer maxY) {
            return new Ellipsoid(world, center, radius, minY, maxY);
        }

        /** The lowest and highest layer it has, with the cut. */
        public int lowestY() {
            int bottom = (int) Math.floor(center.y() - radius.y());
            return minY == null ? bottom : Math.max(bottom, minY);
        }

        public int highestY() {
            int top = (int) Math.ceil(center.y() + radius.y());
            return maxY == null ? top : Math.min(top, maxY);
        }

        @Override
        public String type() {
            return "ellipsoid";
        }
    }

    record Cylinder(String world, Vec3 center, Radius2 radius, int minY, int maxY) implements RegionDefinition {
        public Cylinder {
            Objects.requireNonNull(world);
            Objects.requireNonNull(center);
            Objects.requireNonNull(radius);
        }

        @Override
        public String type() {
            return "cylinder";
        }
    }

    record Convex(String world, List<Vec3> points) implements RegionDefinition {
        public Convex {
            Objects.requireNonNull(world);
            points = List.copyOf(points);
        }

        @Override
        public String type() {
            return "convex";
        }
    }

    /** Pasted instead of filled; steps using it have no content. */
    record Schematic(String world, String file, Vec3 origin, int rotate) implements RegionDefinition {
        public Schematic {
            Objects.requireNonNull(world);
            Objects.requireNonNull(file);
            Objects.requireNonNull(origin);
        }

        public Schematic withRotate(int rotate) {
            return new Schematic(world, file, origin, rotate);
        }

        @Override
        public String type() {
            return "schematic";
        }
    }

    record Vec3(int x, int y, int z) {
    }

    record Vec2(int x, int z) {
    }

    record Radius3(double x, double y, double z) {
    }

    record Radius2(double x, double z) {
    }
}
