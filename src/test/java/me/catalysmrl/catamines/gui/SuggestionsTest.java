package me.catalysmrl.catamines.gui;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SuggestionsTest {

    private static final Suggestions BLOCKS = new Suggestions(List.of("stone", "diamond_ore", "deepslate_diamond_ore",
            "diamond_block", "furnace", "@key"), Set.of("icon"), Suggestions.ID, null);

    @Test
    void offersSimilarNames() {
        assertEquals(List.of("diamond_ore", "diamond_block", "deepslate_diamond_ore"), BLOCKS.similar("diamond"));
        assertEquals(List.of("diamond_ore", "deepslate_diamond_ore"), BLOCKS.similar("Diamond Ore"));
        assertEquals(List.of("deepslate_diamond_ore"), BLOCKS.similar("deepslate_ore"));
        assertEquals(List.of("diamond_ore"), BLOCKS.similar("diamnd_ore"));
        assertEquals(List.of("furnace[lit=true]"), BLOCKS.similar("furnce[lit=true]")); // the rest is kept
        assertEquals(List.of("@key"), BLOCKS.similar("@ky"));
        assertEquals(List.of(), BLOCKS.similar("xyz"));
    }

    @Test
    void leavesGoodAndOtherValuesAlone() {
        for (String typed : List.of("stone", "STONE", "minecraft:stone", "furnace[lit=true]", "icon", "nexo:ruby", ""))
            assertEquals(List.of(), BLOCKS.similar(typed), typed);
        assertEquals(List.of(), BLOCKS.similar("diamond", "diamond")); // sent again: it's meant that way
    }

    @Test
    void findsTheNameInRuleLines() {
        Suggestions actions = new Suggestions(List.of("message", "money"), Set.of("msg"), Suggestions.ACTION,
                RuleCatalog.Kind.ACTION);
        assertEquals(List.of("message{m=\"hi {x}\"} @trigger"), actions.similar("mesage{m=\"hi {x}\"} @trigger"));
        assertEquals(List.of(), actions.similar("msg{m=hi}"));
        Suggestions conditions = new Suggestions(List.of("permission"), Set.of(), Suggestions.CONDITION,
                RuleCatalog.Kind.CONDITION);
        assertEquals(List.of("!permission{p=vip}"), conditions.similar("!permision{p=vip}"));
        assertEquals(List.of(), conditions.similar("<player.level> > 5"));
        assertEquals(List.of(), conditions.similar("level > 5"));
    }
}
