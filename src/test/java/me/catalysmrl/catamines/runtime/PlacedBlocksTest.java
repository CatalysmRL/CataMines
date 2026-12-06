package me.catalysmrl.catamines.runtime;

import me.catalysmrl.catamines.engine.ResetPlan;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PlacedBlocksTest {

    private static final MineState.Pos A = new MineState.Pos("world", 1, 64, -3);
    private static final MineState.Pos B = new MineState.Pos("mines world", 10, 5, 7);

    @Test
    void remembersPlacedBlocksByType() {
        MineState state = new MineState();
        state.placed(A, "minecraft:stone");
        assertTrue(state.isPlaced(A, "minecraft:stone"));
        // Something else is there now (the block was replaced): a mine block again
        assertFalse(state.isPlaced(A, "minecraft:diamond_ore"));
        assertFalse(state.isPlaced(B, "minecraft:stone"));
        state.unplaced(A);
        assertFalse(state.isPlaced(A, "minecraft:stone"));
    }

    @Test
    void aResetForgetsThem() {
        MineState state = new MineState();
        state.placed(A, "minecraft:stone");
        state.recordReset(ResetPlan.EMPTY, 1000, 50);
        assertFalse(state.isPlaced(A, "minecraft:stone"));
        assertEquals(0, state.placedCount());
    }

    @Test
    void savesAndLoadsThem() {
        MineState state = new MineState();
        state.recordReset(ResetPlan.EMPTY, 1000, 50);
        state.placed(A, "minecraft:stone");
        state.placed(B, "minecraft:oak_door");
        String yaml = MineStateIO.write(state);

        MineState loaded = new MineState();
        MineStateIO.read(yaml, loaded);
        assertTrue(loaded.isPlaced(A, "minecraft:stone"));
        assertTrue(loaded.isPlaced(B, "minecraft:oak_door"));
        assertEquals(2, loaded.placedCount());
        assertEquals(50, loaded.totalBlocks());
    }
}
