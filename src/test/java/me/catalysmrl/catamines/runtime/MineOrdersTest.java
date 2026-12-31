package me.catalysmrl.catamines.runtime;

import me.catalysmrl.catamines.runtime.MineOrders.Sort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MineOrdersTest {

    private static final UUID PLAYER = new UUID(0, 1);
    /** Newest first. */
    private static final List<String> MINES = List.of("coal", "Amber", "diamond", "beryl");

    @TempDir
    Path dir;

    private MineOrders orders() {
        return new MineOrders(dir.resolve("data").resolve("mine-orders.yml"));
    }

    @Test
    void sorts() {
        MineOrders orders = orders();
        assertEquals(MINES, orders.sorted(PLAYER, MINES));
        orders.sort(PLAYER, Sort.OLDEST, MINES);
        assertEquals(List.of("beryl", "diamond", "Amber", "coal"), orders.sorted(PLAYER, MINES));
        orders.sort(PLAYER, Sort.NAME, MINES);
        assertEquals(List.of("Amber", "beryl", "coal", "diamond"), orders.sorted(PLAYER, MINES));
        assertEquals(Sort.NEWEST, orders.sort(new UUID(0, 2)));
    }

    @Test
    void ownOrderStartsAsTheOneBefore() {
        MineOrders orders = orders();
        orders.sort(PLAYER, Sort.NAME, MINES);
        orders.sort(PLAYER, Sort.CUSTOM, MINES);
        assertEquals(List.of("Amber", "beryl", "coal", "diamond"), orders.sorted(PLAYER, MINES));
    }

    @Test
    void movesBothWays() {
        MineOrders orders = orders();
        orders.sort(PLAYER, Sort.CUSTOM, MINES);
        orders.move(PLAYER, "coal", "diamond", MINES);
        assertEquals(List.of("Amber", "diamond", "coal", "beryl"), orders.sorted(PLAYER, MINES));
        orders.move(PLAYER, "beryl", "Amber", MINES);
        assertEquals(List.of("beryl", "Amber", "diamond", "coal"), orders.sorted(PLAYER, MINES));
        // Other orders leave it alone, and it's still there afterwards
        orders.sort(PLAYER, Sort.NAME, MINES);
        orders.move(PLAYER, "beryl", "coal", MINES);
        orders.sort(PLAYER, Sort.CUSTOM, MINES);
        assertEquals(List.of("beryl", "Amber", "diamond", "coal"), orders.sorted(PLAYER, MINES));
    }

    @Test
    void newDeletedAndRenamedMines() {
        MineOrders orders = orders();
        orders.sort(PLAYER, Sort.CUSTOM, MINES);
        orders.renameMine("diamond", "gem");
        assertEquals(List.of("coal", "gem", "beryl", "new"),
                orders.sorted(PLAYER, List.of("new", "coal", "gem", "beryl")));
    }

    @Test
    void savesAndLoads() throws IOException {
        MineOrders orders = orders();
        orders.sort(PLAYER, Sort.CUSTOM, MINES);
        orders.move(PLAYER, "beryl", "coal", MINES);
        orders.saveIfChanged();
        MineOrders loaded = orders();
        loaded.load();
        assertEquals(Sort.CUSTOM, loaded.sort(PLAYER));
        assertEquals(List.of("beryl", "coal", "Amber", "diamond"), loaded.sorted(PLAYER, MINES));
    }
}
