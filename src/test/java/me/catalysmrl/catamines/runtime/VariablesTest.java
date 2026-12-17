package me.catalysmrl.catamines.runtime;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class VariablesTest {

    private static final UUID ALEX = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID STEVE = UUID.fromString("00000000-0000-0000-0000-000000000002");

    @Test
    void parsesScopes() {
        assertEquals(new Variables.Ref(Variables.Scope.MINE_PLAYER, "blocks"), Variables.parse("mine.player.blocks"));
        assertEquals(new Variables.Ref(Variables.Scope.MINE, "jackpot"), Variables.parse("Mine.Jackpot"));
        assertEquals(new Variables.Ref(Variables.Scope.PLAYER, "level"), Variables.parse("player.level"));
        assertEquals(new Variables.Ref(Variables.Scope.GLOBAL, "x"), Variables.parse("global.x"));
        assertEquals("mine.player.blocks", Variables.parse("mine.player.blocks").toString());
        assertThrows(IllegalArgumentException.class, () -> Variables.parse("blocks"));
        assertThrows(IllegalArgumentException.class, () -> Variables.parse("player.a b"));
        assertThrows(IllegalArgumentException.class, () -> Variables.parse("mine."));
    }

    @Test
    void keepsScopesApart() {
        Variables vars = new Variables(Path.of("unused.yml"));
        Variables.Ref minePlayer = Variables.parse("mine.player.blocks");
        Variables.Ref player = Variables.parse("player.blocks");
        vars.set(minePlayer, "a", ALEX, "5");
        vars.set(minePlayer, "b", ALEX, "7");
        vars.set(player, "a", ALEX, "12");
        assertEquals("5", vars.get(minePlayer, "a", ALEX));
        assertEquals("7", vars.get(minePlayer, "b", ALEX));
        assertEquals("12", vars.get(player, "b", ALEX));
        assertNull(vars.get(minePlayer, "a", STEVE));
        assertNull(vars.get(minePlayer, "a", null));

        vars.set(minePlayer, "a", STEVE, "1");
        vars.clearAllPlayers(minePlayer, "a");
        assertNull(vars.get(minePlayer, "a", ALEX));
        assertNull(vars.get(minePlayer, "a", STEVE));
        assertEquals("7", vars.get(minePlayer, "b", ALEX));

        vars.renameMine("b", "c");
        assertEquals("7", vars.get(minePlayer, "c", ALEX));
        vars.deleteMine("c");
        assertNull(vars.get(minePlayer, "c", ALEX));
    }

    @Test
    void clearsAVariableEverywhere() {
        Variables vars = new Variables(Path.of("unused.yml"));
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        Variables.Ref blocks = Variables.parse("mine.player.blocks");
        vars.set(blocks, "gold", a, "5");
        vars.set(blocks, "gold", b, "7");
        vars.set(blocks, "iron", a, "1");
        vars.set(Variables.parse("mine.player.other"), "gold", a, "x");

        assertEquals(2, vars.clear(blocks, "gold"));
        assertNull(vars.get(blocks, "gold", a));
        assertEquals("1", vars.get(blocks, "iron", a));
        assertEquals("x", vars.get(Variables.parse("mine.player.other"), "gold", a));

        assertEquals(1, vars.clear(blocks, null));
        assertEquals(java.util.Set.of("mine.player.other"), vars.names());
        assertEquals(0, vars.clear(Variables.parse("player.nothing"), null));
    }

    @Test
    void writesAndReadsTheFile() {
        Variables vars = new Variables(Path.of("unused.yml"));
        vars.set(Variables.parse("global.total"), null, null, "100");
        vars.set(Variables.parse("mine.jackpot"), "gold", null, "2.5");
        vars.set(Variables.parse("mine.player.blocks"), "gold", ALEX, "42");
        vars.set(Variables.parse("player.title"), null, STEVE, "Miner");
        String yaml = vars.write();

        Variables again = new Variables(Path.of("unused.yml"));
        again.read(yaml);
        assertEquals("100", again.get(Variables.parse("global.total"), null, null));
        assertEquals("2.5", again.get(Variables.parse("mine.jackpot"), "gold", null));
        assertEquals("42", again.get(Variables.parse("mine.player.blocks"), "gold", ALEX));
        assertEquals("Miner", again.get(Variables.parse("player.title"), null, STEVE));
        assertEquals(yaml, again.write());
    }

    @Test
    void timedValuesEnd() {
        long[] now = { 1_000 };
        Variables vars = new Variables(Path.of("unused.yml"));
        vars.clock(() -> now[0]);
        Variables.Ref booster = Variables.parse("player.booster");
        vars.setFor(booster, null, ALEX, "2", java.time.Duration.ofMinutes(30));
        vars.set(booster, null, ALEX, "3"); // rules keep the end
        assertEquals(java.time.Duration.ofMinutes(30), vars.timeLeft(booster, null, ALEX));

        // The end survives saving and loading
        Variables loaded = new Variables(Path.of("unused.yml"));
        loaded.clock(() -> now[0]);
        loaded.read(vars.write());
        assertEquals("3", loaded.get(booster, null, ALEX));

        now[0] += java.time.Duration.ofMinutes(30).toMillis();
        assertNull(vars.get(booster, null, ALEX));
        assertNull(vars.timeLeft(booster, null, ALEX));
        assertNull(loaded.get(booster, null, ALEX));
        assertFalse(vars.write().contains("ends"));

        // Setting it again without a time makes it last
        vars.setFor(booster, null, STEVE, "2", java.time.Duration.ofMinutes(1));
        vars.setFor(booster, null, STEVE, "2", null);
        now[0] += java.time.Duration.ofHours(1).toMillis();
        assertEquals("2", vars.get(booster, null, STEVE));
    }
}
