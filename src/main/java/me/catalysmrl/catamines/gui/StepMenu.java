package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Variant;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * A step that fills with a WorldEdit pattern or the schematic: its pattern, its region and what it fills with. Steps
 * with a block list use {@link BlockListMenu}, which has the same buttons. Needs {@code catamines.set}.
 */
public final class StepMenu extends Menu {

    private final String variant;
    private final int index;
    private final StepEdits edits;

    public StepMenu(CataMines plugin, Player player, Menu parent, String mine, String variant, int index) {
        super(plugin, player, parent);
        this.variant = variant;
        this.index = index;
        this.edits = new StepEdits(plugin, player, parent, mine, variant, index);
    }

    @Override
    protected Component title() {
        return Message.GUI_TITLE_STEP.component(player, variant, index + 1);
    }

    @Override
    protected int rows() {
        return 4;
    }

    @Override
    protected void draw() {
        Step step = edits.step().orElse(null);
        if (step == null || step.content() instanceof Step.Blocks) {
            backLater();
            return;
        }
        String mine = edits.definition().orElseThrow().name();
        if (step.content() instanceof Step.Pattern pattern)
            set(11, Icons.item(Material.PAPER, Icons.STEP_PATTERN, player, pattern.pattern()),
                    type -> edits.askPattern(this, step, typed -> {
                        edits.edit(this, "pattern " + typed, s -> s.withContent(new Step.Pattern(typed)));
                        reopenLater();
                    }));
        else
            set(11, Icons.item(Material.STRUCTURE_BLOCK, Icons.STEP_SCHEMATIC, player), null);
        set(13, Icons.item(Material.MAP, Icons.STEP_REGION, player, step.region()), type -> {
            if (allowed("set", mine))
                edits.pickRegion(this);
        });
        set(15, Icons.item(Material.STONE, Icons.STEP_FILL, player, StepEdits.content(step, player)), type -> {
            if (allowed("set", mine))
                edits.switchContent(this);
        });
        edits.refillButton(this, bar() - 3, step);
        RegenerateButton.forStep(this, plugin, player, bar() - 2, mine, step, edits);
        // Drops and rules for the blocks it places: they aren't in a block list, so they go in block-settings
        plugin.getMineRegistry().get(mine).ifPresent(m -> {
            List<String> placed = BlockSettingsMenu.placedBy(plugin, m, variant, index, step);
            set(bar() - 1, Icons.item(Material.CRAFTER, Icons.STEP_BLOCK_SETTINGS, player, placed.size()),
                    type -> new BlockSettingsMenu(plugin, player, this, mine, placed).open());
        });
        Variant v = edits.definition().map(d -> d.variants().get(variant)).orElseThrow();
        MineMenus.Odds odds = MineMenus.Odds.of(v.stepsRoll(), MineMenus.Group.STEPS);
        double total = v.steps().stream().mapToDouble(Step::chance).sum();
        set(bar() + ODDS, MineMenus.oddsButton(player, Message.GUI_ODDS_WHAT_STEP, odds, step.chance(), total),
                type -> MineMenus.oddsButtonClick(this, player, mine, odds, step.chance(), type, 10, 100,
                        chance -> edits.edit(this, "chance " + MineMenus.number(chance), s -> s.withChance(chance))));
        set(bar() + RULES, Icons.item(Material.WRITABLE_BOOK, Icons.STEP_RULES, player,
                MineMenus.ruleCount(step.triggers())), type -> new TriggersMenu(plugin, player, this, mine,
                RuleScope.step(variant, index), Message.GUI_RULES_OF_STEP.component(player, variant, index + 1))
                .open());
    }
}
