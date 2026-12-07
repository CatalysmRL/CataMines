package me.catalysmrl.catamines.runtime;

import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.engine.ResetPlanner;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** The state follows variants that were renamed and steps that were moved in the menus. */
class MineStateEditsTest {

    private static MineState state() {
        MineState state = new MineState();
        state.load(Map.of("variants", 1, ResetPlanner.stepsCycleKey("rare"), 2),
                new ResetPlan(List.of(new ResetPlan.StepRef("rare", 0), new ResetPlan.StepRef("rare", 2),
                        new ResetPlan.StepRef("common", 0))), 1000, 50, 40, Map.of());
        return state;
    }

    @Test
    void renamingAVariantKeepsTheLastResetAndItsCycle() {
        MineState state = state();
        state.renameVariant("rare", "epic");
        assertEquals(List.of(new ResetPlan.StepRef("epic", 0), new ResetPlan.StepRef("epic", 2),
                new ResetPlan.StepRef("common", 0)), state.lastPlan().steps());
        assertEquals(Map.of("variants", 1, ResetPlanner.stepsCycleKey("epic"), 2), state.cyclesSnapshot());
    }

    @Test
    void movingStepsKeepsTheLastReset() {
        MineState state = state();
        state.swapSteps("rare", 0, 1);
        assertEquals(List.of(new ResetPlan.StepRef("rare", 1), new ResetPlan.StepRef("rare", 2),
                new ResetPlan.StepRef("common", 0)), state.lastPlan().steps());
    }
}
