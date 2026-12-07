package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.IntStream;

/**
 * A list of text lines of a mine, like a rule's actions or a drop's conditions. Left click retypes a line, shift
 * click moves it up or down, Q removes it, the emerald adds one. Every change is checked first: a line with a typo
 * isn't saved, the player sees what's wrong.
 */
public final class LinesMenu extends PagedMenu<Integer> {

    /**
     * What the list is about: its title, the add button, the question for a new line.
     *
     * @param min      how many lines it needs at least (removing the last one is refused below that)
     * @param tooFew   said when removing a line would leave fewer than {@code min}
     * @param permission needed to change the lines: {@code rules} for rule lines (they can run commands), else
     *                   {@code set} ({@code unset} to remove)
     */
    public record Kind(Component title, Icons.Icon add, Message prompt, int min, @Nullable Message tooFew,
            String permission) {
    }

    private final String mine;
    private final Kind kind;
    private final String what;
    private final Function<MineDefinition, @Nullable List<String>> get;
    private final BiFunction<MineDefinition, List<String>, MineDefinition> set;

    /**
     * @param what for the undo history, like "variant rare rule 1 do"
     * @param get  the lines in a definition, or null if they're gone (the menu then goes back)
     * @param set  the definition with other lines
     */
    public LinesMenu(CataMines plugin, Player player, Menu parent, String mine, Kind kind, String what,
            Function<MineDefinition, @Nullable List<String>> get,
            BiFunction<MineDefinition, List<String>, MineDefinition> set) {
        super(plugin, player, parent);
        this.mine = mine;
        this.kind = kind;
        this.what = what;
        this.get = get;
        this.set = set;
    }

    @Override
    protected Component title() {
        return kind.title();
    }

    private @Nullable List<String> lines() {
        return plugin.getMineRegistry().get(mine).map(Mine::definition).map(get).orElse(null);
    }

    @Override
    protected List<Integer> entries() {
        List<String> lines = lines();
        return lines == null ? List.of() : IntStream.range(0, lines.size()).boxed().toList();
    }

    @Override
    protected void draw() {
        if (lines() == null) {
            Bukkit.getScheduler().runTask(plugin, () -> parent.open());
            return;
        }
        super.draw();
        set(bar() + 8, Icons.item(Material.EMERALD, kind.add(), player), type -> {
            if (allowed(kind.permission(), mine))
                ask(kind.prompt(), line -> change("add", lines -> lines.add(line.trim())));
        });
    }

    @Override
    protected ItemStack icon(Integer index) {
        return Icons.item(Material.PAPER, Icons.LINE, player, index + 1, lines().get(index));
    }

    @Override
    protected @Nullable Click click(Integer index) {
        return type -> {
            List<String> lines = lines();
            if (lines == null || index >= lines.size())
                return;
            String line = lines.get(index);
            switch (type) {
                case LEFT, RIGHT -> {
                    if (!allowed(kind.permission(), mine))
                        return;
                    ask(kind.prompt(), answer -> change("change " + (index + 1), list -> {
                        if (index < list.size())
                            list.set(index, answer.trim());
                    }));
                    // The current line, to paste into chat and edit
                    Message.GUI_LINE_CURRENT.send(player, Component.text(line)
                            .clickEvent(ClickEvent.suggestCommand(line)));
                }
                case SHIFT_LEFT -> move(index, -1);
                case SHIFT_RIGHT -> move(index, 1);
                case DROP, CONTROL_DROP -> {
                    if (lines.size() <= kind.min()) {
                        if (kind.tooFew() != null)
                            kind.tooFew().send(player);
                        return;
                    }
                    change("remove " + (index + 1), list -> {
                        if (index < list.size())
                            list.remove((int) index); // by position, not by value
                    });
                }
                default -> {
                }
            }
        };
    }

    private void move(int index, int by) {
        change("move " + (index + 1), list -> {
            int to = index + by;
            if (index < list.size() && to >= 0 && to < list.size())
                list.add(to, list.remove(index));
        });
    }

    private void change(String action, java.util.function.Consumer<List<String>> edit) {
        editMineChecked(mine, kind.permission().equals("set") && action.startsWith("remove") ? "unset"
                : kind.permission(), what + " " + action, d -> {
            List<String> current = get.apply(d);
            if (current == null)
                return d;
            List<String> copy = new ArrayList<>(current);
            edit.accept(copy);
            copy.removeIf(String::isBlank);
            return copy.equals(current) ? d : set.apply(d, List.copyOf(copy));
        });
    }
}
