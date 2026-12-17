package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.RollMode;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.model.Variant;
import me.catalysmrl.catamines.model.yaml.MineReader;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * A mine's variants with their weights. Click opens one; shift-click changes its weight, Q deletes it. The emerald
 * adds an empty variant and opens it. Edits need {@code catamines.set}, deleting
 * {@code catamines.unset}; all can be undone with {@code /cm undo}.
 */
public final class VariantListMenu extends PagedMenu<String> {

    private final String mine;

    public VariantListMenu(CataMines plugin, Player player, Menu parent, String mine) {
        super(plugin, player, parent);
        this.mine = mine;
    }

    @Override
    protected Component title() {
        return Message.GUI_TITLE_VARIANTS.component(player, mine);
    }

    private Optional<MineDefinition> definition() {
        return plugin.getMineRegistry().get(mine).map(Mine::definition);
    }

    @Override
    protected List<String> entries() {
        return definition().map(d -> List.copyOf(d.variants().keySet())).orElse(List.of());
    }

    @Override
    protected void draw() {
        if (definition().isEmpty()) {
            Bukkit.getScheduler().runTask(plugin, () -> new MineListMenu(plugin, player).open());
            return;
        }
        super.draw();
        MineDefinition definition = definition().orElseThrow();
        RollMode roll = definition.variantsRoll();
        set(bar() + ROLL, Icons.item(Material.COMPARATOR, Icons.VARIANTS_ROLL, player, roll.toString(),
                MineMenus.rollDescription(roll, MineMenus.Group.VARIANTS, player)), type -> {
            RollMode next = MineMenus.nextRoll(roll, type, MineMenus.Group.VARIANTS, definition.variants().size());
            if (!next.equals(roll))
                editMine(mine, "set", "variants-roll " + next, d -> d.withVariantsRoll(next));
        });
        set(bar() + ADD, Icons.item(Material.EMERALD, Icons.VARIANT_ADD, player), type -> {
            if (allowed("set", mine))
                askThen(Message.GUI_PROMPT_VARIANT_NAME, this::addVariant);
        });
    }

    @Override
    protected ItemStack icon(String name) {
        MineDefinition definition = definition().orElseThrow();
        Variant variant = definition.variants().get(name);
        double total = definition.variants().values().stream().mapToDouble(Variant::weight).sum();
        MineMenus.Odds odds = MineMenus.Odds.of(definition.variantsRoll(), MineMenus.Group.VARIANTS);
        return Icons.item(MineMenus.iconItem(variant), Icons.VARIANT, player, name,
                odds.text(variant.weight(), total, player), variant.steps().size());
    }

    @Override
    protected @Nullable Click click(String name) {
        return type -> {
            Variant current = definition().map(d -> d.variants().get(name)).orElse(null);
            if (current == null)
                return;
            MineMenus.Odds odds = MineMenus.Odds.of(definition().orElseThrow().variantsRoll(),
                    MineMenus.Group.VARIANTS);
            if (MineMenus.editOdds(this, player, mine, odds, current.weight(), type, 1, Double.MAX_VALUE,
                    w -> weight(name, w)))
                return;
            switch (type) {
                case LEFT -> new VariantMenu(plugin, player, this, mine, name).open();
                case RIGHT -> {
                    if (allowed("set", mine))
                        ask(Message.GUI_PROMPT_VARIANT_RENAME, answer -> rename(name, answer), name);
                }
                case DROP, CONTROL_DROP -> {
                    if (entries().size() > 1) {
                        editMine(mine, "unset", "delete variant " + name, d -> d.withoutVariant(name));
                        return;
                    }
                    // A mine needs a variant: empty the last one instead (no steps)
                    if (editMine(mine, "unset", "clear variant " + name, d -> {
                        Variant last = d.variants().get(name);
                        return last == null ? d : d.withVariant(name, new Variant(last.weight(), List.of(),
                                last.stepsRoll(), last.triggers()));
                    }))
                        Message.GUI_LAST_VARIANT.send(player);
                }
                default -> {
                }
            }
        };
    }

    private void weight(String name, double weight) {
        editMine(mine, "set", "variant " + name + " weight " + MineMenus.number(weight), d -> {
            Variant variant = d.variants().get(name);
            return variant == null ? d : d.withVariant(name, variant.withWeight(weight));
        });
    }

    /** Renames a variant; the last reset and its step cycle keep pointing at it. */
    private void rename(String from, String to) {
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
        if (editMine(mine, "set", "rename variant " + from + " to " + to, d -> d.variants().containsKey(from)
                && !d.variants().containsKey(to) ? d.withVariantRenamed(from, to) : d)) {
            plugin.getMineRegistry().get(mine).ifPresent(found -> {
                found.state().renameVariant(from, to);
                plugin.getMineRegistry().saveState(found);
            });
        }
    }

    /** Adds an empty variant and opens it, so its first step can be added. */
    private void addVariant(String name) {
        MineDefinition definition = definition().orElse(null);
        if (definition == null)
            return;
        if (!MineReader.NAME.matcher(name).matches()) {
            Message.CREATE_INVALID_NAME.send(player);
            reopenLater();
            return;
        }
        if (definition.variants().containsKey(name)) {
            Message.GUI_VARIANT_EXISTS.send(player, name);
            reopenLater();
            return;
        }
        Variant variant = new Variant(Variant.DEFAULT_WEIGHT, List.of(), RollMode.ALL, Triggers.NONE);
        if (editMine(mine, "set", "add variant " + name, d -> d.withVariant(name, variant)))
            new VariantMenu(plugin, player, this, mine, name).open();
        else
            reopenLater();
    }
}
