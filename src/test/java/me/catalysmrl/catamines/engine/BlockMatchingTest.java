package me.catalysmrl.catamines.engine;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static me.catalysmrl.catamines.engine.BlockMatching.nbtContains;
import static me.catalysmrl.catamines.engine.BlockMatching.statesMatch;
import static me.catalysmrl.catamines.engine.BlockMatching.writtenStates;
import static org.junit.jupiter.api.Assertions.*;

class BlockMatchingTest {

    @Test
    void readsWrittenStates() {
        assertEquals(Map.of(), writtenStates("redstone_ore"));
        assertEquals(Map.of("axis", "y"), writtenStates("minecraft:oak_log[axis=y]"));
        assertEquals(Map.of("instrument", "basedrum", "note", "5"),
                writtenStates("note_block[instrument=BASEDRUM, note=5]"));
        assertEquals(Map.of("facing", "north"), writtenStates("player_head[facing=north]{profile:{name:\"x\"}}"));
        // Brackets inside NBT aren't states
        assertEquals(Map.of(), writtenStates("player_head{profile:{properties:[{name:\"textures\"}]}}"));
        assertEquals(Map.of(), writtenStates("player_head|Notch"));
    }

    @Test
    void onlyWrittenStatesCount() {
        Map<String, String> actual = Map.of("instrument", "basedrum", "note", "5", "powered", "true");
        assertTrue(statesMatch(Map.of(), actual));
        assertTrue(statesMatch(Map.of("note", "5"), actual));
        assertTrue(statesMatch(Map.of("instrument", "basedrum", "note", "5"), actual));
        assertFalse(statesMatch(Map.of("note", "6"), actual));
        assertFalse(statesMatch(Map.of("powered", "false"), actual));
        assertFalse(statesMatch(Map.of("lit", "true"), actual), "a state the block doesn't have");
    }

    @Test
    void nbtNeedsWhatIsWritten() {
        Map<String, Object> head = Map.of("profile", Map.of(
                "name", "Ruby",
                "id", List.of(1, 2, 3, 4),
                "properties", List.of(Map.of("name", "textures", "value", "abc", "signature", "sig"))));
        assertTrue(nbtContains(head, Map.of("profile", Map.of("name", "Ruby"))));
        assertFalse(nbtContains(head, Map.of("profile", Map.of("name", "Sapphire"))));
        assertTrue(nbtContains(head, Map.of("profile", Map.of("properties",
                List.of(Map.of("name", "textures", "value", "abc"))))), "the signature the game added doesn't matter");
        assertFalse(nbtContains(head, Map.of("profile", Map.of("properties",
                List.of(Map.of("name", "textures", "value", "xyz"))))));
        assertFalse(nbtContains(head, Map.of("CustomName", "x")));
        assertFalse(nbtContains(null, Map.of("profile", Map.of())));
    }

    @Test
    void numbersCompareByValue() {
        assertTrue(nbtContains(Map.of("a", (byte) 1), Map.of("a", 1)));
        assertTrue(nbtContains(Map.of("a", 0.5f), Map.of("a", 0.5d)));
        assertFalse(nbtContains(Map.of("a", 2L), Map.of("a", 1)));
        assertFalse(nbtContains(Map.of("a", "1"), Map.of("a", 1)));
    }
}
