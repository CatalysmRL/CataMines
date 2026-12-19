package me.catalysmrl.catamines.model;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;

/**
 * Floating text at a mine ({@code holograms:} in the mine file), with items and blocks between the lines.
 *
 * @param preset a preset of {@code holograms.yml} for what the hologram doesn't set itself
 * @param own    what the hologram sets itself
 */
public record Hologram(String world, double x, double y, double z, @Nullable String preset, HologramTemplate own) {

    public Hologram {
        Objects.requireNonNull(world);
        Objects.requireNonNull(own);
    }

    /** A new hologram that shows its preset's look (or the default). */
    public static Hologram at(String world, double x, double y, double z, @Nullable String preset) {
        return new Hologram(world, x, y, z, preset, HologramTemplate.NONE);
    }

    /** Text lines, one per string. */
    public static List<HologramLine> texts(List<String> lines) {
        return lines.stream().<HologramLine>map(HologramLine.Text::of).toList();
    }

    public Hologram withOwn(HologramTemplate own) {
        return new Hologram(world, x, y, z, preset, own);
    }

    public Hologram edit(UnaryOperator<HologramTemplate> change) {
        return withOwn(change.apply(own));
    }

    public Hologram withPreset(@Nullable String preset) {
        return new Hologram(world, x, y, z, preset, own);
    }

    public Hologram moved(String world, double dx, double dy, double dz) {
        return new Hologram(world, x + dx, y + dy, z + dz, preset, own);
    }

    public Hologram movedTo(String world, double x, double y, double z) {
        return new Hologram(world, x, y, z, preset, own);
    }

    public double distanceSquared(double x, double y, double z) {
        return (this.x - x) * (this.x - x) + (this.y - y) * (this.y - y) + (this.z - z) * (this.z - z);
    }
}
