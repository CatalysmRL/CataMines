package me.catalysmrl.catamines.model;

import me.catalysmrl.catamines.model.yaml.MineReader;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The copy methods the GUI and commands edit mines with. */
class EditsTest {

    static MineDefinition diamondMine() throws Exception {
        try (InputStream in = EditsTest.class.getResourceAsStream("/mines/Diamond_Mine.yml")) {
            return MineReader.read(new String(in.readAllBytes(), StandardCharsets.UTF_8), "Diamond_Mine");
        }
    }

    @Test
    void changingAWeightKeepsTheBlocksDropsAndRules() throws Exception {
        Step center = diamondMine().variants().get("jackpot").steps().get(1);
        Step.Blocks blocks = (Step.Blocks) center.content();
        BlockEntry before = blocks.entries().getFirst();
        assertFalse(before.drops().isEmpty());

        Step.Blocks changed = blocks.withWeight("DIAMOND_BLOCK", 42);
        BlockEntry after = changed.entries().getFirst();
        assertEquals(42, after.weight());
        assertEquals(before.drops(), after.drops());
        assertEquals(before.triggers(), after.triggers());
        assertEquals(1, changed.entries().size());
    }

    @Test
    void addsAndRemovesBlocks() {
        Step.Blocks blocks = new Step.Blocks(List.of()).withWeight("stone", 100).withWeight("diamond_ore", 10);
        assertEquals(List.of("stone", "diamond_ore"), blocks.entries().stream().map(BlockEntry::block).toList());
        assertEquals(110, blocks.totalWeight());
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

        Step air = jackpot.steps().getFirst().withRefill(Step.Refill.AIR);
        assertEquals(Step.Refill.AIR, air.refill());
        assertEquals(jackpot.steps().getFirst().content(), air.content());

        MineDefinition withoutJackpot = mine.withoutVariant("jackpot");
        assertEquals(List.of("normal"), List.copyOf(withoutJackpot.variants().keySet()));
        assertEquals(mine.regions(), withoutJackpot.regions());
    }

    @Test
    void renamesAVariantInPlace() throws Exception {
        MineDefinition mine = diamondMine();
        MineDefinition renamed = mine.withVariantRenamed("normal", "common");
        assertEquals(List.of("common", "jackpot"), List.copyOf(renamed.variants().keySet()));
        assertEquals(mine.variants().get("normal"), renamed.variants().get("common"));
    }

    @Test
    void renamesARegionWithItsStepsAndRules() throws Exception {
        MineDefinition mine = diamondMine();
        Triggers.Rule enter = new Triggers.Rule(null, List.of(), List.of("message{m=hi}"), List.of(), false, List.of(),
                List.of(), null, null, null, List.of("center", "cube"), false);
        mine = mine.withTriggers(mine.triggers().with("enter", List.of(enter)));
        MineDefinition renamed = mine.withRegionRenamed("center", "core");
        assertEquals(List.of("cube", "core"), List.copyOf(renamed.regions().keySet()));
        assertEquals(mine.regions().get("center"), renamed.regions().get("core"));
        assertEquals(List.of("cube", "core"), renamed.variants().get("jackpot").steps().stream().map(Step::region)
                .toList());
        assertEquals(List.of("core", "cube"), renamed.triggers().get("enter").getFirst().regions());
    }

    @Test
    void swapsSteps() throws Exception {
        Variant jackpot = diamondMine().variants().get("jackpot");
        Variant swapped = jackpot.withStepsSwapped(0, 1);
        assertEquals(jackpot.steps().get(0), swapped.steps().get(1));
        assertEquals(jackpot.steps().get(1), swapped.steps().get(0));
    }

    @Test
    void movesVariantsAndBlocks() throws Exception {
        MineDefinition mine = diamondMine();
        List<String> names = List.copyOf(mine.variants().keySet());
        MineDefinition moved = mine.withVariantMoved(names.get(1), -1);
        assertEquals(List.of(names.get(1), names.get(0)), List.copyOf(moved.variants().keySet()).subList(0, 2));
        assertEquals(mine, moved); // maps ignore the order...
        assertFalse(moved.sameAs(mine)); // ...so edits are compared with this
        assertTrue(mine.withVariantMoved(names.getFirst(), -1).sameAs(mine));

        Step.Blocks blocks = new Step.Blocks(List.of(new BlockEntry("stone", 1, Triggers.NONE),
                new BlockEntry("dirt", 2, Triggers.NONE)));
        assertEquals("dirt", blocks.withMoved("stone", 1).entries().getFirst().block());
        assertEquals(blocks, blocks.withMoved("dirt", 1));
        assertEquals(blocks, blocks.withMoved("gravel", 1));
    }

    @Test
    void changingABlockKeepsItsChanceDropsAndRules() throws Exception {
        Step center = diamondMine().variants().get("jackpot").steps().get(1);
        Step.Blocks blocks = (Step.Blocks) center.content();
        BlockEntry before = blocks.entries().getFirst();
        BlockEntry after = before.withBlock("emerald_block");
        assertEquals("emerald_block", after.block());
        assertEquals(before.weight(), after.weight());
        assertEquals(before.drops(), after.drops());
        assertEquals("center", center.withRegion("cube").withRegion("center").region());
    }
}
