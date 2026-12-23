package me.catalysmrl.catamines.runtime;

import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.RegionDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.model.Variant;
import me.catalysmrl.catamines.model.yaml.MineReader;
import me.catalysmrl.catamines.model.yaml.MineWriter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class MineRegistryTest {

    @TempDir
    Path dir;
    Path mines;
    Path data;
    MineRegistry registry;

    @BeforeEach
    void setUp() {
        mines = dir.resolve("mines");
        data = dir.resolve("data");
        registry = new MineRegistry(mines, data, Logger.getLogger("test"));
    }

    static MineDefinition definition(String name) throws Exception {
        return MineReader.read("""
                format-version: 1
                regions:
                  main: { type: cuboid, world: world, min: [0, 0, 0], max: [9, 9, 9] }
                variants:
                  main:
                    steps:
                      - fill: main
                        blocks: [ { block: stone, weight: 1 } ]
                """, name);
    }

    @Test
    void createsAndReloadsMines() throws Exception {
        registry.create(definition("alpha"));
        registry.create(definition("beta"));
        assertTrue(Files.exists(mines.resolve("alpha.yml")));

        MineRegistry fresh = new MineRegistry(mines, data, Logger.getLogger("test"));
        MineRegistry.LoadResult result = fresh.loadAll();
        assertEquals(2, result.loaded());
        assertTrue(result.failed().isEmpty());
        assertEquals(List.of("alpha", "beta"), fresh.names());
        assertEquals(definition("alpha"), fresh.get("alpha").orElseThrow().definition());
    }

    @Test
    void reportsBrokenFilesAndLoadsTheRest() throws Exception {
        registry.create(definition("good"));
        Files.writeString(mines.resolve("broken.yml"), "format-version: 1\n");

        MineRegistry.LoadResult result = registry.loadAll();
        assertEquals(1, result.loaded());
        assertEquals(List.of("broken.yml"), List.copyOf(result.failed().keySet()));
        assertTrue(registry.get("good").isPresent());
        assertTrue(registry.get("broken").isEmpty());
        // Not in use, but its name stays taken so its file can't be overwritten by /cm create
        assertTrue(registry.contains("broken"));
        assertEquals(List.of("broken"), List.copyOf(registry.broken().keySet()));
        assertEquals(List.of("broken", "good"), registry.fileNames());
        assertThrows(IllegalStateException.class, () -> registry.create(definition("broken")));
    }

    @Test
    void reloadsOneMine() throws Exception {
        Mine mine = registry.create(definition("alpha"));
        mine.state().blockBroken();
        String good = Files.readString(mines.resolve("alpha.yml"));

        // Fixed or edited: same Mine, state kept
        assertEquals(MineRegistry.ReloadOutcome.LOADED, registry.reload("alpha"));
        assertSame(mine, registry.get("alpha").orElseThrow());

        // Broken: out of use and reported, name still taken
        Files.writeString(mines.resolve("alpha.yml"), "format-version: 1\n");
        assertEquals(MineRegistry.ReloadOutcome.BROKEN, registry.reload("alpha"));
        assertTrue(registry.get("alpha").isEmpty());
        assertTrue(registry.broken().containsKey("alpha"));

        // Fixed again: back in use
        Files.writeString(mines.resolve("alpha.yml"), good);
        assertEquals(MineRegistry.ReloadOutcome.LOADED, registry.reload("alpha"));
        assertTrue(registry.broken().isEmpty());

        // A new file is picked up, a deleted one removed
        Files.writeString(mines.resolve("beta.yml"), good.replace("alpha", "beta"));
        assertEquals(MineRegistry.ReloadOutcome.LOADED, registry.reload("beta"));
        Files.delete(mines.resolve("beta.yml"));
        assertEquals(MineRegistry.ReloadOutcome.REMOVED, registry.reload("beta"));
        assertFalse(registry.contains("beta"));
        assertEquals(MineRegistry.ReloadOutcome.NOT_FOUND, registry.reload("gamma"));
        assertEquals(MineRegistry.ReloadOutcome.NOT_FOUND, registry.reload("../alpha"));
    }

    @Test
    void persistsStateSeparately() throws Exception {
        Mine mine = registry.create(definition("alpha"));
        mine.state().recordReset(new ResetPlan(List.of(new ResetPlan.StepRef("main", 0))), 1234L, 1000);
        mine.state().blockBroken();
        mine.state().cycles().put("variants", 2);
        registry.saveState(mine);
        String mineFile = Files.readString(mines.resolve("alpha.yml"));

        registry.loadAll();
        MineState state = registry.get("alpha").orElseThrow().state();
        assertEquals(1234L, state.lastReset());
        assertEquals(1000, state.totalBlocks());
        assertEquals(999, state.remainingBlocks());
        assertEquals(List.of(new ResetPlan.StepRef("main", 0)), state.lastPlan().steps());
        assertEquals(Map.of("variants", 2), state.cyclesSnapshot());
        // Saving state never touches the mine file
        assertEquals(mineFile, Files.readString(mines.resolve("alpha.yml")));
    }

    @Test
    void movingAddingOrRemovingStepsRollsTheNextResetAgain() throws Exception {
        MineDefinition one = definition("alpha");
        Variant main = one.variants().get("main");
        Step step = main.steps().getFirst();
        MineDefinition two = one.withVariant("main", main.withSteps(List.of(step, step.withRefill(Step.Refill.AIR))));
        MineDefinition swapped = two.withVariant("main", two.variants().get("main").withStepsSwapped(0, 1));

        Mine mine = registry.create(one);
        for (MineDefinition next : List.of(two, swapped, one)) {
            mine.state().nextPlan(mine.definition(), new Random(1));
            registry.update(mine, next);
            assertNull(mine.state().peekNextPlan());
            assertEquals(next.variants().get("main").steps().size(),
                    mine.state().nextPlan(next, new Random(1)).steps().size());
        }

        // Other changes keep what was announced
        ResetPlan announced = mine.state().peekNextPlan();
        registry.update(mine, one.withVariant("main", main.withSteps(List.of(step.withChance(50)))));
        assertSame(announced, mine.state().peekNextPlan());
    }

    @Test
    void anAddedStepRunsOnTheFirstResetAfterItsBlockIsSet() throws Exception {
        Mine mine = registry.create(definition("alpha"));
        Random random = new Random(1);
        mine.state().nextPlan(mine.definition(), random); // rolled right after the last reset

        // Like the menu: the step is added without blocks, then gets one. Holograms ask for the next reset in between
        Variant main = mine.definition().variants().get("main");
        Step empty = new Step("main", new Step.Blocks(List.of()), Step.DEFAULT_CHANCE, Triggers.NONE);
        Variant added = main.withAddedStep(empty);
        registry.update(mine, mine.definition().withVariant("main", added));
        mine.state().nextPlan(mine.definition(), random);
        registry.update(mine, mine.definition().withVariant("main", added.withStep(1,
                empty.withContent(new Step.Blocks(List.of()).withWeight("gold_block", 1)))));

        assertEquals(List.of(new ResetPlan.StepRef("main", 0), new ResetPlan.StepRef("main", 1)),
                mine.state().takeNextPlan(mine.definition(), random).steps());
    }

    @Test
    void editingStepsInTheFileRollsTheNextResetAgain() throws Exception {
        Mine mine = registry.create(definition("alpha"));
        mine.state().nextPlan(mine.definition(), new Random(1));
        Path file = mines.resolve("alpha.yml");
        Variant main = mine.definition().variants().get("main");
        Step step = main.steps().getFirst();
        Files.writeString(file, MineWriter.write(mine.definition().withVariant("main",
                main.withSteps(List.of(step, step.withRefill(Step.Refill.AIR))))));
        registry.reload("alpha");
        assertNull(mine.state().peekNextPlan());
    }

    @Test
    void brokenStateFallsBackToNeverReset() throws Exception {
        registry.create(definition("alpha"));
        Files.createDirectories(data);
        Files.writeString(data.resolve("alpha.yml"), "{{{ not yaml");
        registry.loadAll();
        assertEquals(0, registry.get("alpha").orElseThrow().state().lastReset());
    }

    @Test
    void renamesFilesAndState() throws Exception {
        Mine mine = registry.create(definition("alpha"));
        mine.state().recordReset(ResetPlan.EMPTY, 5L, 10);
        registry.saveState(mine);

        MineDefinition renamed = definition("gamma");
        registry.rename(mine, renamed);

        assertFalse(Files.exists(mines.resolve("alpha.yml")));
        assertTrue(Files.exists(mines.resolve("gamma.yml")));
        assertTrue(Files.exists(data.resolve("gamma.yml")));
        assertSame(mine, registry.get("gamma").orElseThrow());
        assertTrue(registry.get("alpha").isEmpty());

        registry.loadAll();
        assertEquals(5L, registry.get("gamma").orElseThrow().state().lastReset());
    }

    @Test
    void deletesFilesAndState() throws Exception {
        Mine mine = registry.create(definition("alpha"));
        registry.saveState(mine);
        registry.delete(mine);
        assertFalse(Files.exists(mines.resolve("alpha.yml")));
        assertFalse(Files.exists(data.resolve("alpha.yml")));
        assertTrue(registry.names().isEmpty());
    }

    @Test
    void refusesDuplicatesAndNameChangesThroughUpdate() throws Exception {
        Mine mine = registry.create(definition("alpha"));
        assertThrows(IllegalStateException.class, () -> registry.create(definition("alpha")));
        assertThrows(IllegalArgumentException.class, () -> registry.update(mine, definition("other")));
    }

    @Test
    void remainingBlocksNeverGoesNegative() {
        MineState state = new MineState();
        state.recordReset(ResetPlan.EMPTY, 1, 2);
        assertEquals(1, state.blockBroken());
        assertEquals(0, state.blockBroken());
        assertEquals(0, state.blockBroken());
        assertEquals(0.0, state.remainingPercent());
        assertEquals(100.0, new MineState().remainingPercent());
    }

    @Test
    void listsTheNewestMineFirst() throws Exception {
        registry.create(definition("first")).state().setCreated(1_000);
        registry.create(definition("third")).state().setCreated(3_000);
        registry.create(definition("second")).state().setCreated(2_000);
        assertEquals(List.of("third", "second", "first"), registry.newestFirst());
        assertTrue(registry.get("first").orElseThrow().state().created() > 0);

        // The time is kept in the state file
        registry.saveAllStates();
        MineRegistry fresh = new MineRegistry(mines, data, Logger.getLogger("test"));
        fresh.loadAll();
        assertEquals(List.of("third", "second", "first"), fresh.newestFirst());
    }

    @Test
    void knowsWhereBrokenMinesAre() throws Exception {
        registry.create(definition("rule"));
        registry.create(definition("yaml"));
        registry.create(definition("gone"));
        List<RegionDefinition> regions = List.copyOf(definition("x").regions().values());
        String text = Files.readString(mines.resolve("yaml.yml"));
        Files.writeString(mines.resolve("rule.yml"), Files.readString(mines.resolve("rule.yml")) + "nonsense: 1\n");
        Files.writeString(mines.resolve("yaml.yml"), text + "on-break:\n  - \"unclosed\n");
        Files.writeString(mines.resolve("gone.yml"), "format-version: 1\n");

        // The last one only from when it still worked
        assertEquals(0, registry.loadAll().loaded());
        for (String name : List.of("rule", "yaml", "gone"))
            assertEquals(regions, List.copyOf(registry.brokenRegions().get(name)), name);

        // After a restart, from the files
        MineRegistry fresh = new MineRegistry(mines, data, Logger.getLogger("test"));
        fresh.loadAll();
        assertEquals(regions, List.copyOf(fresh.brokenRegions().get("yaml")));
        assertTrue(fresh.brokenRegions().get("gone").isEmpty());

        Files.writeString(mines.resolve("yaml.yml"), text);
        fresh.reload("yaml");
        assertFalse(fresh.brokenRegions().containsKey("yaml"));
    }
}
