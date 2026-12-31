package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.AdminPermission;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.RegionDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.worldedit.PatternContent;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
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
        Consumer<String> pick = region -> {
            edit(from, "region " + region, s -> s.withRegion(region));
            from.open();
        };
        new RegionPickMenu(plugin, player, from, mine, pick, pick).open();
    }

    /** What the step refills on a reset: everything, or only mined-out spots. Schematics always paste everything. */
    void refillButton(Menu menu, int slot, Step step) {
        if (step.content() instanceof Step.Schematic)
            return;
        boolean air = step.refill() == Step.Refill.AIR;
        menu.set(slot, Icons.item(Material.BRUSH, Icons.STEP_REFILL, player,
                (air ? Message.GUI_REPLACE_AIR : Message.GUI_REPLACE_ALL).component(player)), type -> {
            boolean reset = type == ClickType.DROP || type == ClickType.CONTROL_DROP;
            Step.Refill next = air || reset ? Step.Refill.ALL : Step.Refill.AIR;
            edit(menu, "refill " + next.name().toLowerCase(Locale.ROOT), s -> s.withRefill(next));
        });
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
                                ? PatternContent.blocks(pattern.pattern()).orElse(null) : List.of();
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
                    edit(from, "pattern " + pattern, s -> s.withContent(PatternContent.of(pattern)));
                    menu().open();
                });
                case SCHEMATIC -> {
                    edit(from, "schematic", s -> s.withContent(new Step.Schematic()));
                    menu().open();
                }
            }
        }).open();
    }

    /** Asks for a new pattern (starting with the current one); {@code use} gets it once it's checked. */
    void askPattern(Menu from, Step step, Consumer<String> use) {
        if (!from.allowed("set", mine))
            return;
        Prompts.ask(from, Message.GUI_PROMPT_PATTERN, Input.text(current(step)), pattern -> {
            String problem = patternProblem(pattern, step.region());
            if (problem == null) {
                use.accept(pattern);
                return;
            }
            if (!problem.isEmpty())
                Message.PATTERN_INVALID.send(player, pattern, problem);
            reopen(from);
        }, () -> reopen(from));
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
                    .map(e -> MineMenus.number(Math.round(e.weight() / blocks.totalWeight() * 1000) / 10.0) + "%"
                            + e.block()).toList());
            default -> null;
        };
    }

    /** Saves a change to the step, if it brings no new problems (a schematic in a region without one, ...). */
    void edit(Menu from, String what, UnaryOperator<Step> change) {
        from.editMineChecked(mine, "set", "variant " + variant + " step " + (index + 1) + " " + what,
                d -> RuleScope.withStep(d, variant, index, change));
    }

    private void reopen(Menu menu) {
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (player.isOnline())
                menu.open();
        });
    }
}
