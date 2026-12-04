package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Variant;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

/**
 * A variant's steps, in the order they run. Click a block list to edit it, right click switches between refilling
 * everything and only air, Q deletes a step. The emerald adds a step (pick its region), the anvil sets the weight.
 */
public final class VariantMenu extends PagedMenu<Integer> {

    private final String mine;
    private final String variant;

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
        double total = definition.variants().values().stream().mapToDouble(Variant::weight).sum();
        set(bar() + 7, Icons.item(Material.ANVIL, Icons.VARIANT_WEIGHT, player, MineMenus.number(v.weight()),
                MineMenus.number(Math.round(v.weight() / total * 1000) / 10.0)), type -> {
            switch (type) {
                case LEFT -> {
                    if (allowed("set", mine))
                        ask(Message.GUI_PROMPT_WEIGHT, answer -> {
                            Double weight = MineMenus.parsePositive(answer);
                            if (weight == null)
                                Message.GUI_INVALID_NUMBER.send(player, answer);
                            else
                                setWeight(weight);
                        });
                }
                case SHIFT_LEFT -> setWeight(v.weight() + 1);
                case SHIFT_RIGHT -> setWeight(Math.max(1, v.weight() - 1));
                default -> {
                }
            }
        });
        set(bar() + 8, Icons.item(Material.EMERALD, Icons.STEP_ADD, player), type -> {
            if (allowed("set", mine))
                new RegionPickMenu(plugin, player, this, mine, region -> {
                    if (editMine(mine, "set", "variant " + variant + " add step " + region, d -> {
                        Variant changed = d.variants().get(variant);
                        return changed == null ? d : d.withVariant(variant, changed.withAddedStep(
                                new Step(region, new Step.Blocks(List.of()), Step.DEFAULT_CHANCE,
                                        me.catalysmrl.catamines.model.Triggers.NONE)));
                    }))
                        new BlockListMenu(plugin, player, this, mine, variant, entries().size() - 1).open();
                    else
                        open();
                }).open();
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
        Object content = switch (step.content()) {
            case Step.Blocks blocks -> Message.GUI_CONTENT_BLOCKS.component(player, blocks.entries().size());
            case Step.Pattern pattern -> Message.GUI_CONTENT_PATTERN.component(player, pattern.pattern());
            case Step.Schematic ignored -> Message.GUI_CONTENT_SCHEMATIC.component(player);
        };
        Object replace = (step.replace() == Step.Replace.AIR ? Message.GUI_REPLACE_AIR : Message.GUI_REPLACE_ALL)
                .component(player);
        return Icons.item(MineMenus.icon(step), Icons.STEP, player, index + 1, step.region(), content, replace,
                MineMenus.number(step.chance()));
    }

    @Override
    protected @Nullable Click click(Integer index) {
        return type -> {
            Step step = current().map(v -> index < v.steps().size() ? v.steps().get(index) : null).orElse(null);
            if (step == null)
                return;
            switch (type) {
                case LEFT -> {
                    if (step.content() instanceof Step.Blocks)
                        new BlockListMenu(plugin, player, this, mine, variant, index).open();
                    else
                        Message.GUI_EDIT_IN_FILE.send(player);
                }
                case RIGHT -> {
                    if (step.content() instanceof Step.Schematic)
                        return;
                    Step.Replace next = step.replace() == Step.Replace.AIR ? Step.Replace.ALL : Step.Replace.AIR;
                    editStep(index, "replace " + next.name().toLowerCase(), step.withReplace(next));
                }
                case DROP, CONTROL_DROP -> {
                    if (entries().size() <= 1) {
                        // A variant needs a step: empty the last one instead (keeps its region and rules)
                        if (!(step.content() instanceof Step.Schematic) && editStep(index, "clear",
                                step.withContent(new Step.Blocks(List.of()))))
                            Message.GUI_LAST_STEP.send(player);
                        return;
                    }
                    editMine(mine, "unset", "variant " + variant + " delete step " + (index + 1), d -> {
                        Variant changed = d.variants().get(variant);
                        return changed == null || index >= changed.steps().size() ? d
                                : d.withVariant(variant, changed.withoutStep(index));
                    });
                }
                default -> {
                }
            }
        };
    }

    private boolean editStep(int index, String what, Step step) {
        return editMine(mine, "set", "variant " + variant + " step " + (index + 1) + " " + what, d -> {
            Variant changed = d.variants().get(variant);
            return changed == null || index >= changed.steps().size() ? d
                    : d.withVariant(variant, changed.withStep(index, step));
        });
    }
}
