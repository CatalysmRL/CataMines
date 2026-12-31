package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.Regenerate;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.yaml.Durations;
import me.catalysmrl.catamines.worldedit.BaseBlockParser;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.List;

/**
 * The {@code regenerate} button of the mine settings and the step menus. Left click switches the time, right click opens
 * a window with the time, what grows back and the block meanwhile, Q clears all three.
 */
final class RegenerateButton {

    /** What left click goes through. */
    private static final List<Regenerate> CYCLE = List.of(Regenerate.NONE, Regenerate.INSTANT,
            new Regenerate(Duration.ofSeconds(5)), new Regenerate(Duration.ofSeconds(30)),
            new Regenerate(Duration.ofMinutes(1)));

    /** The values set where the button is; null = not set here. */
    record Values(@Nullable Regenerate regenerate, Regenerate.@Nullable Block block, @Nullable String placeholder) {
    }

    /** Saves new values. */
    interface Change {
        void apply(String what, Values values);
    }

    private RegenerateButton() {
    }

    /**
     * @param own       the values set where the button is (the mine's settings or the step)
     * @param effective what applies there, all set
     * @param source    where the effective values come from
     */
    static void place(Menu menu, CataMines plugin, Player player, int slot, String permission, String mine,
            Values own, Values effective, Component source, Change change) {
        Regenerate regenerate = effective.regenerate();
        String placeholder = Regenerate.placeholder(effective.placeholder());
        menu.set(slot, Icons.glow(Icons.item(regenerate.on() ? Material.MOSS_BLOCK : Material.COBBLESTONE,
                Icons.REGENERATE, player, text(player, regenerate), (effective.block() == Regenerate.Block.SAME
                        ? Message.GUI_REGENERATE_SAME : Message.GUI_REGENERATE_ROLL).component(player),
                placeholder == null ? Message.GUI_REGENERATE_NO_PLACEHOLDER.component(player)
                        : Component.text(placeholder), source), regenerate.on()), type -> {
            if (type == ClickType.DROP || type == ClickType.CONTROL_DROP) {
                change.apply("regenerate default", new Values(null, null, null));
            } else if (type.isRightClick()) {
                if (menu.allowed(permission, mine))
                    form(menu, player, own, effective, change);
            } else {
                int at = CYCLE.indexOf(regenerate);
                Regenerate next = CYCLE.get(at < 0 ? 0 : (at + 1) % CYCLE.size());
                change.apply("regenerate " + next.text(), new Values(next, own.block(), own.placeholder()));
            }
        });
    }

    private static void form(Menu menu, Player player, Values own, Values effective, Change change) {
        Regenerate now = effective.regenerate();
        String when = !now.on() ? "none" : now.after().isZero() ? "instant" : "after";
        String placeholder = Regenerate.placeholder(effective.placeholder());
        boolean same = effective.block() == Regenerate.Block.SAME;
        menu.form(List.of(
                new Field.Choice("when", Message.GUI_WINDOW_REGENERATE_WHEN, when, List.of(
                        new Field.Option("none", Message.GUI_WINDOW_REGENERATE_OFF.component(player)),
                        new Field.Option("instant", Message.GUI_REGENERATE_INSTANT.component(player)),
                        new Field.Option("after", Message.GUI_WINDOW_REGENERATE_AFTER.component(player)))),
                Field.time("time", Message.GUI_WINDOW_REGENERATE_TIME, false,
                        when.equals("after") ? Durations.format(now.after()) : "5s"),
                new Field.Choice("block", Message.GUI_WINDOW_REGENERATE_BLOCK, same ? "same" : "roll", List.of(
                        new Field.Option("roll", Message.GUI_REGENERATE_ROLL.component(player)),
                        new Field.Option("same", Message.GUI_REGENERATE_SAME.component(player)))),
                new Field.Text("placeholder", Message.GUI_WINDOW_REGENERATE_PLACEHOLDER,
                        placeholder == null ? "" : placeholder)), answers -> {
                    Regenerate regenerate = own.regenerate();
                    if (answers.changed("when") || answers.changed("time")) {
                        // Changing the time alone also means to use it
                        String picked = answers.changed("when") ? answers.get("when") : "after";
                        regenerate = Regenerate.parse(picked.equals("after") ? answers.get("time") : picked);
                        if (regenerate == null)
                            throw new Prompts.Refused(Message.GUI_INVALID_TIME, answers.get("time"));
                    }
                    Regenerate.Block block = !answers.changed("block") ? own.block()
                            : answers.get("block").equals("same") ? Regenerate.Block.SAME : Regenerate.Block.ROLL;
                    String meanwhile = own.placeholder();
                    if (answers.changed("placeholder")) {
                        meanwhile = answers.get("placeholder").isEmpty() ? Regenerate.NO_PLACEHOLDER
                                : answers.get("placeholder");
                        if (!meanwhile.equalsIgnoreCase(Regenerate.NO_PLACEHOLDER) && !valid(meanwhile))
                            throw new Prompts.Refused(Message.SET_INVALID_BLOCKSTATE, meanwhile);
                    }
                    Values values = new Values(regenerate, block, meanwhile);
                    if (!values.equals(own))
                        change.apply("regenerate", values);
                });
    }

    /** The button in the mine settings. Editing needs {@code catamines.settings}. */
    static void forMine(Menu menu, CataMines plugin, Player player, int slot, String mine, MineSettings own,
            MineSettings effective, Component source, Change change) {
        place(menu, plugin, player, slot, "settings", mine,
                new Values(own.regenerate(), own.regenerateBlock(), own.regeneratePlaceholder()),
                new Values(or(effective.regenerate(), Regenerate.NONE),
                        or(effective.regenerateBlock(), Regenerate.Block.ROLL),
                        or(effective.regeneratePlaceholder(), Regenerate.NO_PLACEHOLDER)), source, change);
    }

    /** The button for a step: its own values, else the mine's settings. Editing needs {@code catamines.set}. */
    static void forStep(Menu menu, CataMines plugin, Player player, int slot, String mine, Step step,
            StepEdits edits) {
        MineSettings settings = plugin.getMineRegistry().get(mine)
                .map(m -> plugin.getResetter().effective(m).settings()).orElse(MineSettings.BUILT_IN);
        Values effective = new Values(
                or(step.regenerate(), or(settings.regenerate(), Regenerate.NONE)),
                or(step.regenerateBlock(), or(settings.regenerateBlock(), Regenerate.Block.ROLL)),
                or(step.regeneratePlaceholder(), or(settings.regeneratePlaceholder(), Regenerate.NO_PLACEHOLDER)));
        boolean own = step.regenerate() != null || step.regenerateBlock() != null
                || step.regeneratePlaceholder() != null;
        place(menu, plugin, player, slot, "set", mine,
                new Values(step.regenerate(), step.regenerateBlock(), step.regeneratePlaceholder()), effective,
                (own ? Message.GUI_SOURCE_STEP : Message.GUI_SOURCE_MINE_SETTINGS).component(player),
                (what, values) -> edits.edit(menu, what,
                        s -> s.withRegenerate(values.regenerate(), values.block(), values.placeholder())));
    }

    /** Whether WorldEdit can read the block (no NBT: placeholders are plain blocks). */
    private static boolean valid(String block) {
        if (block.contains("{") || block.contains("|"))
            return false;
        try {
            return !BaseBlockParser.parse(block).getBlockType().getMaterial().isAir();
        } catch (Exception e) {
            return false;
        }
    }

    private static <T> T or(@Nullable T value, T fallback) {
        return value != null ? value : fallback;
    }

    private static Component text(Player player, Regenerate regenerate) {
        if (!regenerate.on())
            return Message.GUI_REGENERATE_NONE.component(player);
        if (regenerate.after().isZero())
            return Message.GUI_REGENERATE_INSTANT.component(player);
        return Message.GUI_REGENERATE_AFTER.component(player, Durations.format(regenerate.after()));
    }
}
