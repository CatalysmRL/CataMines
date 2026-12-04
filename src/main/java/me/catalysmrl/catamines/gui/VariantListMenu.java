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
 * adds a variant (one empty block list in the first region). Edits need {@code catamines.set}, deleting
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
        set(bar() + 8, Icons.item(Material.EMERALD, Icons.VARIANT_ADD, player), type -> {
            if (allowed("set", mine))
                ask(Message.GUI_PROMPT_VARIANT_NAME, this::addVariant);
        });
    }

    @Override
    protected ItemStack icon(String name) {
        MineDefinition definition = definition().orElseThrow();
        Variant variant = definition.variants().get(name);
        double total = definition.variants().values().stream().mapToDouble(Variant::weight).sum();
        return Icons.item(MineMenus.icon(variant), Icons.VARIANT, player, name, MineMenus.number(variant.weight()),
                MineMenus.number(Math.round(variant.weight() / total * 1000) / 10.0), variant.steps().size());
    }

    @Override
    protected @Nullable Click click(String name) {
        return type -> {
            switch (type) {
                case LEFT, RIGHT -> new VariantMenu(plugin, player, this, mine, name).open();
                case SHIFT_LEFT -> weight(name, 1);
                case SHIFT_RIGHT -> weight(name, -1);
                case DROP, CONTROL_DROP -> {
                    if (entries().size() > 1) {
                        editMine(mine, "unset", "delete variant " + name, d -> d.withoutVariant(name));
                        return;
                    }
                    // A mine needs a variant: empty the last one instead (one empty block list in its first region)
                    if (editMine(mine, "unset", "clear variant " + name, d -> {
                        Variant last = d.variants().get(name);
                        if (last == null)
                            return d;
                        String region = last.steps().isEmpty() ? d.regions().keySet().iterator().next()
                                : last.steps().getFirst().region();
                        return d.withVariant(name, new Variant(last.weight(), List.of(new Step(region,
                                new Step.Blocks(List.of()), Step.DEFAULT_CHANCE, Triggers.NONE)), last.stepsRoll(),
                                last.triggers()));
                    }))
                        Message.GUI_LAST_VARIANT.send(player);
                }
                default -> {
                }
            }
        };
    }

    private void weight(String name, double change) {
        editMine(mine, "set", "variant " + name + " weight", d -> {
            Variant variant = d.variants().get(name);
            return variant == null ? d : d.withVariant(name, variant.withWeight(Math.max(1, variant.weight() + change)));
        });
    }

    private void addVariant(String name) {
        if (!MineReader.NAME.matcher(name).matches()) {
            Message.CREATE_INVALID_NAME.send(player);
            return;
        }
        MineDefinition definition = definition().orElse(null);
        if (definition == null)
            return;
        if (definition.variants().containsKey(name)) {
            Message.GUI_VARIANT_EXISTS.send(player, name);
            return;
        }
        String region = definition.regions().keySet().iterator().next();
        Variant variant = new Variant(Variant.DEFAULT_WEIGHT,
                List.of(new Step(region, new Step.Blocks(List.of()), Step.DEFAULT_CHANCE, Triggers.NONE)),
                RollMode.ALL, Triggers.NONE);
        editMine(mine, "set", "add variant " + name, d -> d.withVariant(name, variant));
    }
}
