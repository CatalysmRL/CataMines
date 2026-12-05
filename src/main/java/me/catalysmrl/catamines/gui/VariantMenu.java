package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.RegionDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.model.Variant;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.IntStream;

/**
 * A variant's steps, in the order they run. Left click edits a step's blocks or pattern, right click switches between
 * refilling everything and only air, shift click or a number key changes how often it runs, Q deletes it. The emerald
 * adds a step (pick its region, then blocks, a pattern or the schematic), the anvil sets the weight.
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
                new RegionPickMenu(plugin, player, this, mine, this::pickContent).open();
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
        ask(Message.GUI_PROMPT_PATTERN, pattern -> {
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
                    else if (step.content() instanceof Step.Pattern && allowed("set", mine))
                        askPattern(step.region(), pattern ->
                                editStep(index, "pattern " + pattern, step.withContent(new Step.Pattern(pattern))));
                    else if (step.content() instanceof Step.Schematic)
                        Message.GUI_EDIT_IN_FILE.send(player);
                }
                case RIGHT -> {
                    if (step.content() instanceof Step.Schematic)
                        return;
                    Step.Replace next = step.replace() == Step.Replace.AIR ? Step.Replace.ALL : Step.Replace.AIR;
                    editStep(index, "replace " + next.name().toLowerCase(), step.withReplace(next));
                }
                case SHIFT_LEFT -> setChance(index, step, step.chance() + 10);
                case SHIFT_RIGHT -> setChance(index, step, step.chance() - 10);
                case NUMBER_KEY -> {
                    if (allowed("set", mine))
                        ask(Message.GUI_PROMPT_STEP_CHANCE, answer -> {
                            Double chance = MineMenus.parsePositive(answer.replace("%", "").trim());
                            if (chance == null || chance > 100)
                                Message.GUI_INVALID_NUMBER.send(player, answer);
                            else
                                setChance(index, step, chance);
                        });
                }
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

    /** Sets how often a step runs, between 1 and 100 percent. */
    private void setChance(int index, Step step, double chance) {
        double clamped = Math.clamp(chance, 1, 100);
        editStep(index, "chance " + MineMenus.number(clamped), step.withChance(clamped));
    }

    private boolean editStep(int index, String what, Step step) {
        return editMine(mine, "set", "variant " + variant + " step " + (index + 1) + " " + what, d -> {
            Variant changed = d.variants().get(variant);
            return changed == null || index >= changed.steps().size() ? d
                    : d.withVariant(variant, changed.withStep(index, step));
        });
    }
}
