package me.catalysmrl.catamines.model;

import me.catalysmrl.catamines.model.yaml.MineReader;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The copy methods the GUI and commands edit mines with. */
class EditsTest {

    static MineDefinition diamondMine() throws Exception {
        try (java.io.InputStream in = EditsTest.class.getResourceAsStream("/mines/Diamond_Mine.yml")) {
            return MineReader.read(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8), "Diamond_Mine");
        }
    }

    @Test
    void changingAChanceKeepsTheBlocksDropsAndRules() throws Exception {
        Step center = diamondMine().variants().get("jackpot").steps().get(1);
        Step.Blocks blocks = (Step.Blocks) center.content();
        BlockEntry before = blocks.entries().getFirst();
        assertFalse(before.drops().isEmpty());

        Step.Blocks changed = blocks.withChance("DIAMOND_BLOCK", 42);
        BlockEntry after = changed.entries().getFirst();
        assertEquals(42, after.chance());
        assertEquals(before.drops(), after.drops());
        assertEquals(before.triggers(), after.triggers());
        assertEquals(1, changed.entries().size());
    }

    @Test
    void addsAndRemovesBlocks() {
        Step.Blocks blocks = new Step.Blocks(List.of()).withChance("stone", 100).withChance("diamond_ore", 10);
        assertEquals(List.of("stone", "diamond_ore"), blocks.entries().stream().map(BlockEntry::block).toList());
        assertEquals(110, blocks.totalChance());
        assertEquals(1, blocks.indexOf("Diamond_Ore"));
        assertEquals(List.of("stone"), blocks.without("diamond_ore").entries().stream().map(BlockEntry::block).toList());
        assertEquals(-1, blocks.indexOf("dirt"));
    }

    @Test
    void editsDrops() {
        Drops.Item coal = new Drops.Item("coal", 1, 1, 100, false, List.of());
        // A first custom drop replaces the vanilla drops, like writing a drops: list
        Drops drops = Drops.NONE.withAdded(coal);
        assertTrue(drops.replace());
        assertEquals(List.of(coal), drops.items());

        Drops kept = drops.withReplace(false).withAdded(new Drops.Item("@rare", 1, 1, 5, false, List.of()));
        assertFalse(kept.replace());
        assertEquals(2, kept.items().size());

        Drops.Item changed = coal.withAmount(1, 3).withChance(50).withFortune(true);
        assertEquals(new Drops.Item("coal", 1, 3, 50, true, List.of()), changed);
        assertEquals(changed, kept.withItem(0, changed).items().getFirst());

        // Removing the last item: with vanilla drops kept, nothing custom is left
        assertEquals(Drops.NONE, kept.without(1).without(0));
        // With vanilla drops replaced, an empty list stays (the block drops nothing)
        assertEquals(new Drops(true, List.of()), drops.without(0));
    }

    @Test
    void editsVariantsAndSteps() throws Exception {
        MineDefinition mine = diamondMine();
        Variant jackpot = mine.variants().get("jackpot");

        Variant heavier = jackpot.withWeight(25);
        assertEquals(25, heavier.weight());
        assertEquals(jackpot.steps(), heavier.steps());

        Step extra = new Step("center", new Step.Blocks(List.of()), Step.DEFAULT_CHANCE, Triggers.NONE);
        Variant added = jackpot.withAddedStep(extra);
        assertEquals(3, added.steps().size());
        assertEquals(extra, added.steps().get(2));
        assertEquals(jackpot.steps(), added.withoutStep(2).steps());

        Step air = jackpot.steps().getFirst().withReplace(Step.Replace.AIR);
        assertEquals(Step.Replace.AIR, air.replace());
        assertEquals(jackpot.steps().getFirst().content(), air.content());

        MineDefinition withoutJackpot = mine.withoutVariant("jackpot");
        assertEquals(List.of("normal"), List.copyOf(withoutJackpot.variants().keySet()));
        assertEquals(mine.regions(), withoutJackpot.regions());
    }
}
