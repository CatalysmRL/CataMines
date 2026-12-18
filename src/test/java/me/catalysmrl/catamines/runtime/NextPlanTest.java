package me.catalysmrl.catamines.runtime;

import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.yaml.MineReader;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** The next reset is rolled ahead and kept, so warnings can tell which variant comes. */
class NextPlanTest {

    private static MineDefinition mine() throws Exception {
        return MineReader.read("""
                format-version: 1
                regions:
                  cube: { type: cuboid, world: world, min: [0, 0, 0], max: [9, 9, 9] }
                variants:
                  common:
                    weight: 90
                    steps:
                      - { fill: cube, pattern: stone }
                  special:
                    weight: 10
                    steps:
                      - { fill: cube, pattern: beacon }
                """, "test");
    }

    @Test
    void theRollIsKeptUntilTheReset() throws Exception {
        MineDefinition mine = mine();
        Random random = new Random(1);
        for (int i = 0; i < 50; i++) {
            MineState state = new MineState();
            ResetPlan announced = state.nextPlan(mine, random);
            // Asking again (another warning, a placeholder) doesn't roll again
            assertSame(announced, state.nextPlan(mine, random));
            assertEquals(announced, state.takeNextPlan(mine, random));
            assertNull(state.peekNextPlan());
        }
    }

    @Test
    void aForcedVariantKeepsTheRollForTheResetAfter() throws Exception {
        MineDefinition mine = mine();
        MineState state = new MineState();
        Random random = new Random(2);
        ResetPlan announced = state.nextPlan(mine, random);
        assertEquals(List.of("special"), state.rollVariant(mine, "special", random).variants());
        assertEquals(announced, state.takeNextPlan(mine, random));
    }

    @Test
    void aRollThatNoLongerFitsIsRolledAgain() throws Exception {
        MineDefinition mine = mine();
        MineState state = new MineState();
        state.setNextPlan(new ResetPlan(List.of(new ResetPlan.StepRef("removed", 0))));
        assertNotEquals(List.of("removed"), state.nextPlan(mine, new Random(3)).variants());
    }

    @Test
    void renamingAVariantKeepsTheRoll() throws Exception {
        MineState state = new MineState();
        state.setNextPlan(new ResetPlan(List.of(new ResetPlan.StepRef("rare", 0))));
        state.renameVariant("rare", "special");
        assertEquals(List.of("special"), state.peekNextPlan().variants());
    }

    @Test
    void theRollIsSaved() throws Exception {
        MineState state = new MineState();
        state.setNextPlan(new ResetPlan(List.of(new ResetPlan.StepRef("special", 0))));
        MineState read = new MineState();
        MineStateIO.read(MineStateIO.write(state), read);
        assertEquals(state.peekNextPlan(), read.peekNextPlan());
    }
}
