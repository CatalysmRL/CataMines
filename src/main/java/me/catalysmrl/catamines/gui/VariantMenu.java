package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.AdminPermission;
import me.catalysmrl.catamines.items.ItemLibrary;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.RegionDefinition;
import me.catalysmrl.catamines.model.RollMode;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.model.Variant;
import me.catalysmrl.catamines.model.yaml.MineReader;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.IntStream;

/**
 * A variant's steps, in the order they run. Click edits a step, shift click moves it up or down, Q removes it. The
 * emerald adds a step (pick its region, then blocks, a pattern or the schematic), the anvil sets the variant's weight and
 * the button next to the arrow renames it. Clicking an item in your inventory makes it the variant's icon.
 */
public final class VariantMenu extends PagedMenu<Integer> {

    private final String mine;
    private String variant;

    public VariantMenu(CataMines plugin, Player player, Menu parent, String mine, String variant) {
        super(plugin, player, parent);
        this.mine = mine;
        this.variant = variant;
    }

    @Override
    protected Component title() {
        return Message.GUI_TITLE_VARIANT.component(player, mine, variant);
    }

    private Optional<MineDefinition> definition() {
        return plugin.getMineRegistry().get(mine).map(Mine::definition);
    }

    private Optional<Variant> current() {
        return definition().map(d -> d.variants().get(variant));
    }

    @Override
    protected List<Integer> entries() {
        return current().map(v -> IntStream.range(0, v.steps().size()).boxed().toList()).orElse(List.of());
    }

    @Override
    protected void draw() {
        if (current().isEmpty()) {
            // Variant deleted meanwhile
            Bukkit.getScheduler().runTask(plugin, () -> parent.open());
            return;
        }
        super.draw();
        MineDefinition definition = definition().orElseThrow();
        Variant v = current().orElseThrow();
        RollMode roll = v.stepsRoll();
        set(bar() + ROLL, Icons.item(Material.COMPARATOR, Icons.STEPS_ROLL, player, roll.toString(),
                MineMenus.rollDescription(roll, MineMenus.Group.STEPS, player)), type -> {
            RollMode next = MineMenus.nextRoll(roll, type, MineMenus.Group.STEPS, v.steps().size());
            if (!next.equals(roll))
                editMine(mine, "set", "variant " + variant + " steps-roll " + next, d -> {
                    Variant changed = d.variants().get(variant);
                    return changed == null ? d : d.withVariant(variant, changed.withStepsRoll(next));
                });
        });
        double total = definition.variants().values().stream().mapToDouble(Variant::weight).sum();
        set(bar() + RULES, Icons.item(Material.WRITABLE_BOOK, Icons.VARIANT_RULES, player, MineMenus.ruleCount(v.triggers())),
                type -> new TriggersMenu(plugin, player, this, mine, RuleScope.variant(variant),
                        Component.text(variant)).open());
        MineMenus.Odds odds = MineMenus.Odds.of(definition.variantsRoll(), MineMenus.Group.VARIANTS);
        set(bar() + ODDS, MineMenus.oddsButton(player, Message.GUI_ODDS_WHAT_VARIANT, odds, v.weight(), total),
                type -> MineMenus.oddsButtonClick(this, player, mine, odds, v.weight(), type, 1,
                        Double.MAX_VALUE, this::setWeight));
        set(bar() + ICON, Icons.item(MineMenus.iconItem(v), Icons.VARIANT_ICON, player, variant,
                (v.icon() != null ? Message.GUI_ICON_OWN : Message.GUI_ICON_AUTO).component(player)), type -> {
            if (type == ClickType.DROP || type == ClickType.CONTROL_DROP) {
                if (v.icon() != null)
                    setIcon(null);
            } else if (allowed("set", mine)) {
                ask(Message.GUI_PROMPT_VARIANT_RENAME, Input.text(variant), this::rename, variant);
            }
        });
        set(bar() + ADD, Icons.item(Material.EMERALD, Icons.STEP_ADD, player), type -> {
            if (allowed("set", mine))
                new RegionPickMenu(plugin, player, this, mine, this::pickContent, this::pickContent).open();
        });
    }

    /** An item clicked in the player's inventory becomes the variant's icon. */
    @Override
    protected boolean ownItemClicked(ItemStack item, ClickType type) {
        return setIcon(ItemLibrary.toGiveSyntax(item));
    }

    /** Renames a variant; the last reset and its step cycle keep pointing at it. */
    private void rename(String to) {
        String from = variant;
        MineDefinition definition = definition().orElse(null);
        if (definition == null || from.equals(to))
            return;
        if (!MineReader.NAME.matcher(to).matches()) {
            Message.CREATE_INVALID_NAME.send(player);
            return;
        }
        if (definition.variants().containsKey(to)) {
            Message.GUI_VARIANT_EXISTS.send(player, to);
            return;
        }
        variant = to; // before saving, which draws this menu again
        if (!editMine(mine, "set", "rename variant " + from + " to " + to, d -> d.withVariantRenamed(from, to))) {
            variant = from;
            return;
        }
        plugin.getMineRegistry().get(mine).ifPresent(found -> {
            found.state().renameVariant(from, to);
            plugin.getMineRegistry().saveState(found);
        });
    }

    private boolean setIcon(@Nullable String icon) {
        return editMine(mine, "settings", "variant " + variant + " icon " + (icon == null ? "default" : icon), d -> {
            Variant changed = d.variants().get(variant);
            return changed == null ? d : d.withVariant(variant, changed.withIcon(icon));
        });
    }

    /** After the region of a new step is picked: what it fills the region with. */
    private void pickContent(String region) {
        boolean schematic = definition().map(d -> d.regions().get(region) instanceof RegionDefinition.Schematic)
                .orElse(false);
        new StepTypeMenu(plugin, player, this, region, schematic, kind -> {
            switch (kind) {
                case BLOCKS -> {
                    if (addStep(region, new Step.Blocks(List.of())))
                        new BlockListMenu(plugin, player, this, mine, variant, entries().size() - 1).open();
                    else
                        open();
                }
                case PATTERN -> askPattern(region, pattern -> addStep(region, new Step.Pattern(pattern)));
                case SCHEMATIC -> {
                    addStep(region, new Step.Schematic());
                    open();
                }
            }
        }).open();
    }

    /** Asks for a pattern and checks it before {@code use} gets it; this menu opens again either way. */
    private void askPattern(String region, Consumer<String> use) {
        ask(Message.GUI_PROMPT_PATTERN, Input.text(null), pattern -> {
            if (!AdminPermission.allowsBlock(player, pattern)) {
                Message.NO_NBT_PERMISSION.send(player);
                return;
            }
            String world = definition().map(d -> d.regions().get(region)).map(RegionDefinition::world).orElse(null);
            String problem = world == null ? null : CompiledMine.patternProblem(pattern, world);
            if (problem != null)
                Message.PATTERN_INVALID.send(player, pattern, problem);
            else
                use.accept(pattern);
        });
    }

    /** Adds a step at the end. */
    private boolean addStep(String region, Step.Content content) {
        return editMine(mine, "set", "variant " + variant + " add step " + region, d -> {
            Variant changed = d.variants().get(variant);
            return changed == null ? d : d.withVariant(variant, changed.withAddedStep(new Step(region, content,
                    Step.DEFAULT_CHANCE, Triggers.NONE)));
        });
    }

    private void setWeight(double weight) {
        editMine(mine, "set", "variant " + variant + " weight", d -> {
            Variant changed = d.variants().get(variant);
            return changed == null ? d : d.withVariant(variant, changed.withWeight(weight));
        });
    }

    @Override
    protected ItemStack icon(Integer index) {
        Step step = current().orElseThrow().steps().get(index);
        Component content = StepEdits.content(step, player);
        Object replace = (step.refill() == Step.Refill.AIR ? Message.GUI_REPLACE_AIR : Message.GUI_REPLACE_ALL)
                .component(player);
        Variant v = current().orElseThrow();
        double total = v.steps().stream().mapToDouble(Step::chance).sum();
        return Icons.item(MineMenus.iconItem(step), Icons.STEP, player, index + 1, step.region(), content, replace,
                MineMenus.Odds.of(v.stepsRoll(), MineMenus.Group.STEPS).text(step.chance(), total, player));
    }

    @Override
    protected @Nullable Click click(Integer index) {
        return type -> {
            Step step = current().map(v -> index < v.steps().size() ? v.steps().get(index) : null).orElse(null);
            if (step == null)
                return;
            switch (type) {
                case LEFT, RIGHT -> new StepEdits(plugin, player, this, mine, variant, index).menu().open();
                case SHIFT_LEFT -> move(index, -1);
                case SHIFT_RIGHT -> move(index, 1);
                case DROP, CONTROL_DROP -> editMine(mine, "unset", "variant " + variant + " delete step " + (index + 1),
                        d -> {
                            Variant changed = d.variants().get(variant);
                            return changed == null || index >= changed.steps().size() ? d
                                    : d.withVariant(variant, changed.withoutStep(index));
                        });
                default -> {
                }
            }
        };
    }

    /** Swaps a step with the one before (-1) or after (1) it; the last reset keeps pointing at the same steps. */
    private void move(int index, int by) {
        int to = index + by;
        if (to < 0 || to >= entries().size())
            return;
        if (editMine(mine, "set", "variant " + variant + " move step " + (index + 1) + " to " + (to + 1), d -> {
            Variant changed = d.variants().get(variant);
            return changed == null || Math.max(index, to) >= changed.steps().size() ? d
                    : d.withVariant(variant, changed.withStepsSwapped(index, to));
        })) {
            plugin.getMineRegistry().get(mine).ifPresent(found -> {
                found.state().swapSteps(variant, index, to);
                plugin.getMineRegistry().saveState(found);
            });
        }
    }
}
