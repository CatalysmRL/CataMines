package me.catalysmrl.catamines.engine;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.function.Predicate;

/** Finds connected blocks, like an ore vein. */
public final class Vein {

    public record Pos(int x, int y, int z) {
    }

    private Vein() {
    }

    /**
     * The blocks connected to {@code start} through blocks that {@code belongs} accepts, fewest steps away first.
     *
     * @param start   where to look from; not checked and not part of the result
     * @param corners whether blocks that only touch at an edge or corner are connected too
     * @param max     stops after this many blocks
     */
    public static List<Pos> connected(Pos start, Predicate<Pos> belongs, boolean corners, int max) {
        List<Pos> found = new ArrayList<>();
        Set<Pos> seen = new HashSet<>(Set.of(start));
        Queue<Pos> open = new ArrayDeque<>(List.of(start));
        while (!open.isEmpty()) {
            Pos from = open.remove();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (!corners && Math.abs(dx) + Math.abs(dy) + Math.abs(dz) != 1)
                            continue;
                        if (found.size() >= max)
                            return found;
                        Pos pos = new Pos(from.x + dx, from.y + dy, from.z + dz);
                        if (seen.add(pos) && belongs.test(pos)) {
                            found.add(pos);
                            open.add(pos);
                        }
                    }
                }
            }
        }
        return found;
    }
}
