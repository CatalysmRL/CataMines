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

    /** A mine whose next reset was rolled as {@code common}. */
    private static MineState commonNext() {
        MineState state = new MineState();
        state.setNextPlan(new ResetPlan(List.of(new ResetPlan.StepRef("common", 0))));
        return state;
    }

    @Test
    void theNextVariantCanBeForcedAndTheRollComesAfter() throws Exception {
        MineDefinition mine = mine();
        Random random = new Random(4);
        MineState state = commonNext();
        assertTrue(state.forceNextVariant(mine, "special", random));
        assertFalse(state.forceNextVariant(mine, "special", random));
        assertEquals(List.of("special"), state.nextPlan(mine, random).variants());
        assertEquals(List.of("special"), state.takeNextPlan(mine, random).variants());
        assertEquals(List.of("common"), state.peekNextPlan().variants());
        assertNull(state.planAfterForced());
    }

    @Test
    void forcingTwiceStillKeepsTheRoll() throws Exception {
        MineDefinition mine = mine();
        Random random = new Random(5);
        MineState state = commonNext();
        state.forceNextVariant(mine, "special", random);
        state.forceNextVariant(mine, "common", random);
        assertEquals(List.of("common"), state.takeNextPlan(mine, random).variants());
        assertEquals(List.of("common"), state.takeNextPlan(mine, random).variants());
    }

    @Test
    void aForcedVariantThatIsGoneFallsBackToTheRoll() throws Exception {
        MineState state = commonNext();
        state.setPlanAfterForced(state.peekNextPlan());
        state.setNextPlan(new ResetPlan(List.of(new ResetPlan.StepRef("removed", 0))));
        assertEquals(List.of("common"), state.nextPlan(mine(), new Random(6)).variants());
        assertNull(state.planAfterForced());
    }

    @Test
    void theForcedVariantIsSavedAndRenamed() throws Exception {
        MineState state = commonNext();
        state.forceNextVariant(mine(), "special", new Random(7));
        state.renameVariant("common", "plain");
        MineState read = new MineState();
        MineStateIO.read(MineStateIO.write(state), read);
        assertEquals(List.of("special"), read.peekNextPlan().variants());
        assertEquals(List.of("plain"), read.planAfterForced().variants());
    }
}
