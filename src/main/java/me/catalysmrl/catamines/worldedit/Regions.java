package me.catalysmrl.catamines.worldedit;

import com.sk89q.worldedit.IncompleteRegionException;
import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector2;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.math.Vector2;
import com.sk89q.worldedit.math.Vector3;
import com.sk89q.worldedit.regions.ConvexPolyhedralRegion;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.regions.CylinderRegion;
import com.sk89q.worldedit.regions.EllipsoidRegion;
import com.sk89q.worldedit.regions.Polygonal2DRegion;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.regions.RegionSelector;
import com.sk89q.worldedit.regions.selector.ConvexPolyhedralRegionSelector;
import com.sk89q.worldedit.regions.selector.CuboidRegionSelector;
import com.sk89q.worldedit.regions.selector.CylinderRegionSelector;
import com.sk89q.worldedit.regions.selector.EllipsoidRegionSelector;
import com.sk89q.worldedit.regions.selector.Polygonal2DRegionSelector;
import com.sk89q.worldedit.regions.selector.limit.PermissiveSelectorLimits;
import com.sk89q.worldedit.world.World;
import me.catalysmrl.catamines.model.RegionDefinition;
import me.catalysmrl.catamines.model.RegionDefinition.Vec2;
import me.catalysmrl.catamines.model.RegionDefinition.Vec3;
import org.bukkit.entity.Player;

import java.util.Optional;

/** Converts between {@link RegionDefinition}s and WorldEdit regions. */
public final class Regions {

    private Regions() {
    }

    /** A WorldEdit region for a shape. Not for schematics, which have no shape of their own. */
    public static Region toWorldEdit(RegionDefinition definition, World world) {
        return switch (definition) {
            case RegionDefinition.Cuboid c -> new CuboidRegion(world, vec(c.min()), vec(c.max()));
            case RegionDefinition.Poly2d p -> new Polygonal2DRegion(world,
                    p.points().stream().map(v -> BlockVector2.at(v.x(), v.z())).toList(), p.minY(), p.maxY());
            case RegionDefinition.Ellipsoid e -> {
                Region sphere = new EllipsoidRegion(world, vec(e.center()),
                        Vector3.at(e.radius().x(), e.radius().y(), e.radius().z()));
                yield e.cut() ? new CutRegion(sphere, e.minY() == null ? Integer.MIN_VALUE : e.minY(),
                        e.maxY() == null ? Integer.MAX_VALUE : e.maxY()) : sphere;
            }
            case RegionDefinition.Cylinder c -> new CylinderRegion(world, vec(c.center()),
                    Vector2.at(c.radius().x(), c.radius().z()), c.minY(), c.maxY());
            case RegionDefinition.Convex c -> {
                ConvexPolyhedralRegion region = new ConvexPolyhedralRegion(world);
                c.points().forEach(p -> region.addVertex(vec(p)));
                yield region;
            }
            case RegionDefinition.Schematic s ->
                    throw new IllegalArgumentException("Schematic regions are pasted, not converted");
        };
    }

    /**
     * Makes {@code region} the player's WorldEdit selection, with the same selection type (a cut sphere: the whole
     * sphere; other shapes: the box around them).
     */
    public static void select(Player player, Region region) {
        com.sk89q.worldedit.entity.Player actor = BukkitAdapter.adapt(player);
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(actor);
        World world = region.getWorld();
        Region shape = region instanceof CutRegion cut ? cut.inner() : region;
        RegionSelector selector = switch (shape) {
            case CuboidRegion c -> new CuboidRegionSelector(world, c.getPos1(),
                    c.getPos2());
            case EllipsoidRegion e -> new EllipsoidRegionSelector(world,
                    e.getCenter().toBlockPoint(), e.getRadius());
            case CylinderRegion c -> new CylinderRegionSelector(world,
                    c.getCenter().toVector2().toBlockPoint(), c.getRadius(), c.getMinimumY(), c.getMaximumY());
            case Polygonal2DRegion p -> new Polygonal2DRegionSelector(world,
                    p.getPoints(), p.getMinimumY(), p.getMaximumY());
            case ConvexPolyhedralRegion c -> {
                var convex = new ConvexPolyhedralRegionSelector(world);
                var limits = PermissiveSelectorLimits.getInstance();
                boolean first = true;
                for (BlockVector3 vertex : c.getVertices()) {
                    if (first)
                        convex.selectPrimary(vertex, limits);
                    else
                        convex.selectSecondary(vertex, limits);
                    first = false;
                }
                yield convex;
            }
            default -> new CuboidRegionSelector(world,
                    region.getMinimumPoint(), region.getMaximumPoint());
        };
        session.setRegionSelector(world, selector);
        session.dispatchCUISelection(actor);
    }

    /** The player's current WorldEdit selection. */
    public static Region selection(Player player) throws IncompleteRegionException {
        return WorldEdit.getInstance().getSessionManager().get(BukkitAdapter.adapt(player))
                .getRegionSelector(BukkitAdapter.adapt(player.getWorld())).getRegion();
    }

    /** A definition for a WorldEdit selection, or empty for unsupported selection types (polyhedral). */
    public static Optional<RegionDefinition> fromWorldEdit(Region region) {
        String world = region.getWorld() == null ? "world" : region.getWorld().getName();
        return Optional.ofNullable(switch (region) {
            case CuboidRegion c -> new RegionDefinition.Cuboid(world, vec(c.getMinimumPoint()), vec(c.getMaximumPoint()));
            case Polygonal2DRegion p -> new RegionDefinition.Poly2d(world,
                    p.getPoints().stream().map(v -> new Vec2(v.x(), v.z())).toList(), p.getMinimumY(), p.getMaximumY());
            case EllipsoidRegion e -> new RegionDefinition.Ellipsoid(world, vec(e.getCenter().toBlockPoint()),
                    new RegionDefinition.Radius3(e.getRadius().x(), e.getRadius().y(), e.getRadius().z()));
            case CylinderRegion c -> new RegionDefinition.Cylinder(world, vec(c.getCenter().toBlockPoint()),
                    new RegionDefinition.Radius2(c.getRadius().x(), c.getRadius().z()), c.getMinimumY(), c.getMaximumY());
            case ConvexPolyhedralRegion c -> new RegionDefinition.Convex(world,
                    c.getVertices().stream().map(Regions::vec).toList());
            default -> null;
        });
    }

    static BlockVector3 vec(Vec3 v) {
        return BlockVector3.at(v.x(), v.y(), v.z());
    }

    static Vec3 vec(BlockVector3 v) {
        return new Vec3(v.x(), v.y(), v.z());
    }
}
