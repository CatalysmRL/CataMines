package me.catalysmrl.catamines.model;

import java.util.List;
import java.util.Objects;

/**
 * Floating text at a mine ({@code holograms:} in the mine file).
 *
 * @param lines MiniMessage lines with placeholders like {@code <mine.next-reset>}; empty for the language file's
 */
public record Hologram(String world, double x, double y, double z, List<String> lines) {

    public Hologram {
        Objects.requireNonNull(world);
        lines = List.copyOf(lines);
    }

    public Hologram withLines(List<String> lines) {
        return new Hologram(world, x, y, z, lines);
    }

    public Hologram moved(String world, double dx, double dy, double dz) {
        return new Hologram(world, x + dx, y + dy, z + dz, lines);
    }

    public double distanceSquared(double x, double y, double z) {
        return (this.x - x) * (this.x - x) + (this.y - y) * (this.y - y) + (this.z - z) * (this.z - z);
    }
}
