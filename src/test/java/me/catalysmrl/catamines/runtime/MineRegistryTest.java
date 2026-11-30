package me.catalysmrl.catamines.runtime;

import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.yaml.MineReader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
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
                        blocks: [ { block: stone, chance: 1 } ]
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
        assertTrue(registry.contains("good"));
        assertFalse(registry.contains("broken"));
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
}
