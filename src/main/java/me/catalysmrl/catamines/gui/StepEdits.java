package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.AdminPermission;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.RegionDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.yaml.PercentPattern;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/**
 * Changes to one step that the block list menu and the step menu share: its region, what it fills with (blocks, a
 * pattern or the schematic) and its pattern. Every change is checked before it's saved.
 */
final class StepEdits {

    private final CataMines plugin;
    private final Player player;
    private final Menu variantMenu;
    private final String mine;
    private final String variant;
    private final int index;

    /** @param variantMenu the variant's menu, where "back" goes from the step's menus */
    StepEdits(CataMines plugin, Player player, Menu variantMenu, String mine, String variant, int index) {
        this.plugin = plugin;
        this.player = player;
        this.variantMenu = variantMenu;
        this.mine = mine;
        this.variant = variant;
        this.index = index;
    }

    Optional<MineDefinition> definition() {
        return plugin.getMineRegistry().get(mine).map(Mine::definition);
    }

    Optional<Step> step() {
        return definition().map(d -> RuleScope.step(d, variant, index));
    }

    /** The menu for this step: its block list, or the step menu for a pattern or the schematic. */
    Menu menu() {
        return step().map(Step::content).orElse(null) instanceof Step.Blocks
                ? new BlockListMenu(plugin, player, variantMenu, mine, variant, index)
                : new StepMenu(plugin, player, variantMenu, mine, variant, index);
    }

    /** Opens the region list; the picked region becomes the step's. */
    void pickRegion(Menu from) {
        new RegionPickMenu(plugin, player, from, mine, region -> {
            edit(from, "region " + region, s -> s.withRegion(region));
            from.open();
        }).open();
    }

    /** Asks what the step fills its region with, then switches it (a plain percent pattern keeps its blocks). */
    void switchContent(Menu from) {
        Step step = step().orElse(null);
        if (step == null)
            return;
        boolean schematic = definition().map(d -> d.regions().get(step.region())
                instanceof RegionDefinition.Schematic).orElse(false);
        new StepTypeMenu(plugin, player, from, step.region(), schematic, kind -> {
            switch (kind) {
                case BLOCKS -> {
                    if (!(step.content() instanceof Step.Blocks)) {
                        List<BlockEntry> blocks = step.content() instanceof Step.Pattern pattern
                                ? PercentPattern.toBlocks(pattern.pattern()).orElse(null) : List.of();
                        if (blocks == null) {
                            Message.GUI_STEP_PATTERN_DROPPED.send(player);
                            blocks = List.of();
                        }
                        Step.Blocks content = new Step.Blocks(blocks);
                        edit(from, "blocks", s -> s.withContent(content));
                    }
                    menu().open();
                }
                case PATTERN -> askPattern(from, step, pattern -> {
                    edit(from, "pattern " + pattern, s -> s.withContent(new Step.Pattern(pattern)));
                    menu().open();
                });
                case SCHEMATIC -> {
                    edit(from, "schematic", s -> s.withContent(new Step.Schematic()));
                    menu().open();
                }
            }
        }).open();
    }

    /** Asks for a new pattern (showing the current one to paste); {@code use} gets it once it's checked. */
    void askPattern(Menu from, Step step, Consumer<String> use) {
        if (!from.allowed("set", mine))
            return;
        ChatInput.ask(plugin, player, Message.GUI_PROMPT_PATTERN, pattern -> {
            String problem = patternProblem(pattern, step.region());
            if (problem == null) {
                use.accept(pattern);
                return;
            }
            if (!problem.isEmpty())
                Message.PATTERN_INVALID.send(player, pattern, problem);
            reopen(from);
        }, () -> reopen(from));
        String current = current(step);
        if (current != null)
            Message.GUI_LINE_CURRENT.send(player, Component.text(current)
                    .clickEvent(ClickEvent.suggestCommand(current)));
    }

    /**
     * Why a pattern can't be used in a region, "" if the player may not use it (already told), null if it's fine.
     */
    @Nullable String patternProblem(String pattern, String region) {
        if (!AdminPermission.allowsBlock(player, pattern)) {
            Message.NO_NBT_PERMISSION.send(player);
            return "";
        }
        String world = definition().map(d -> d.regions().get(region)).map(RegionDefinition::world).orElse(null);
        return world == null ? null : CompiledMine.patternProblem(pattern, world);
    }

    /** What the step fills with, for item texts. */
    static Component content(Step step, Player viewer) {
        return switch (step.content()) {
            case Step.Blocks blocks -> Message.GUI_CONTENT_BLOCKS.component(viewer, blocks.entries().size());
            case Step.Pattern pattern -> Message.GUI_CONTENT_PATTERN.component(viewer, pattern.pattern());
            case Step.Schematic ignored -> Message.GUI_CONTENT_SCHEMATIC.component(viewer);
        };
    }

    /** The step's content as a pattern, to start from when typing a new one. */
    private static @Nullable String current(Step step) {
        return switch (step.content()) {
            case Step.Pattern pattern -> pattern.pattern();
            case Step.Blocks blocks when !blocks.entries().isEmpty() -> String.join(",", blocks.entries().stream()
                    .map(e -> MineMenus.number(Math.round(e.chance() / blocks.totalChance() * 1000) / 10.0) + "%"
                            + e.block()).toList());
            default -> null;
        };
    }

    /** Saves a change to the step, if it brings no new problems (a schematic in a region without one, ...). */
    boolean edit(Menu from, String what, UnaryOperator<Step> change) {
        return from.editMineChecked(mine, "set", "variant " + variant + " step " + (index + 1) + " " + what,
                d -> RuleScope.withStep(d, variant, index, change));
    }

    private void reopen(Menu menu) {
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (player.isOnline())
                menu.open();
        });
    }
}
