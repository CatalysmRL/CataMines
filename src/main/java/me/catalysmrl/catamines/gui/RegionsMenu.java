package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.RegionDefinition;
import me.catalysmrl.catamines.model.yaml.MineReader;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * A mine's regions. Adding one or moving one to a new place uses your WorldEdit selection: the menu closes and chat
 * offers [Confirm], which runs {@code /cm region add} or {@code /cm redefine} once you've selected the area (a new
 * region can also be your clipboard, [Use clipboard]). Q
 * removes a region no step uses ({@code /cm region remove}).
 */
public final class RegionsMenu extends PagedMenu<String> {

    private final String mine;

    public RegionsMenu(CataMines plugin, Player player, Menu parent, String mine) {
        super(plugin, player, parent);
        this.mine = mine;
    }

    @Override
    protected Component title() {
        return Message.GUI_TITLE_REGIONS_EDIT.component(player, mine);
    }

    private Optional<MineDefinition> definition() {
        return plugin.getMineRegistry().get(mine).map(Mine::definition);
    }

    @Override
    protected List<String> entries() {
        return definition().map(d -> List.copyOf(d.regions().keySet())).orElse(List.of());
    }

    @Override
    protected void draw() {
        if (definition().isEmpty()) {
            Bukkit.getScheduler().runTask(plugin, () -> new MineListMenu(plugin, player).open());
            return;
        }
        super.draw();
        set(bar() + ADD, Icons.item(Material.EMERALD, Icons.REGION_ADD, player),
                type -> newRegion(this, plugin, player, mine, added -> open()));
    }

    @Override
    protected ItemStack icon(String name) {
        MineDefinition definition = definition().orElseThrow();
        RegionDefinition region = definition.regions().get(name);
        List<String> users = definition.variants().entrySet().stream()
                .filter(e -> e.getValue().steps().stream().anyMatch(s -> s.region().equals(name)))
                .map(Map.Entry::getKey).toList();
        String usedBy = users.isEmpty() ? "-" : String.join(", ", users);
        if (region instanceof RegionDefinition.Schematic schematic)
            return Icons.item(Material.STRUCTURE_BLOCK, Icons.REGION_SCHEMATIC, player, name, schematic.file(),
                    region.world(), usedBy, schematic.rotate());
        if (region instanceof RegionDefinition.Ellipsoid sphere)
            return Icons.item(Material.SLIME_BALL, Icons.REGION_SPHERE, player, name, region.world(), usedBy,
                    sphere.cut() ? Message.GUI_REGION_CUT.component(player, String.valueOf(sphere.lowestY()),
                            String.valueOf(sphere.highestY())) : Message.GUI_REGION_WHOLE.component(player));
        return Icons.item(Material.MAP, Icons.REGION_EDIT, player, name, region.type(), region.world(), usedBy);
    }

    @Override
    protected @Nullable Click click(String name) {
        return type -> {
            switch (type) {
                case LEFT, RIGHT -> {
                    boolean schematic = definition().map(d -> d.regions().get(name))
                            .orElse(null) instanceof RegionDefinition.Schematic;
                    if (schematic && type == ClickType.RIGHT)
                        rotate(name);
                    else if (allowed("redefine", mine))
                        waitForSelection(schematic ? Message.GUI_SELECT_MOVE_SCHEMATIC : Message.GUI_SELECT_REDEFINE,
                                name, "redefine " + mine + ":" + name);
                }
                case SHIFT_LEFT -> {
                    player.closeInventory();
                    command("select", mine, "select " + mine + ":" + name);
                    command("show", mine, "show " + mine + ":" + name);
                }
                case SHIFT_RIGHT -> {
                    // Spheres: cut at the player's feet, or make whole again
                    if (definition().map(d -> d.regions().get(name)).orElse(null) instanceof RegionDefinition.Ellipsoid sphere) {
                        command("region", mine, "region cut " + mine + ":" + name + (sphere.cut() ? " none" : " below here"));
                        refresh();
                    }
                }
                case DROP, CONTROL_DROP -> {
                    command("region", mine, "region remove " + mine + ":" + name);
                    refresh();
                }
                default -> {
                }
            }
        };
    }

    /** Turns a schematic region by 90 degrees (rotate: 0, 90, 180, 270). */
    private void rotate(String name) {
        editMine(mine, "redefine", "rotate " + name, d -> d.regions().get(name) instanceof RegionDefinition.Schematic s
                ? d.withRegion(name, s.withRotate((s.rotate() + 90) % 360)) : d);
    }

    /**
     * Asks for the name of a new region, then for its area in chat: the WorldEdit selection ([Confirm]) or the
     * clipboard pasted where the player stands. Once the region exists, {@code added} gets its name; [Back] opens
     * {@code menu} again.
     */
    static void newRegion(Menu menu, CataMines plugin, Player player, String mine, Consumer<String> added) {
        if (!menu.allowed("region", mine))
            return;
        menu.askThen(Message.GUI_PROMPT_REGION_NAME, Input.text(null), name -> {
            if (!MineReader.NAME.matcher(name).matches()) {
                Message.CREATE_INVALID_NAME.send(player);
                menu.reopenLater();
                return;
            }
            if (plugin.getMineRegistry().get(mine).map(m -> m.definition().regions().containsKey(name))
                    .orElse(false)) {
                Message.REGION_EXISTS.send(player, mine, name);
                menu.reopenLater();
                return;
            }
            player.closeInventory();
            ClickCallback.Options options = ClickCallback.Options.builder().uses(ClickCallback.UNLIMITED_USES)
                    .lifetime(Duration.ofMinutes(10)).build();
            Runnable done = () -> {
                if (plugin.getMineRegistry().get(mine).map(m -> m.definition().regions().containsKey(name))
                        .orElse(false))
                    added.accept(name);
            };
            Component confirm = Message.GUI_BUTTON_CONFIRM.component(player).clickEvent(ClickEvent.callback(a -> {
                player.performCommand("catamines region add " + mine + " " + name);
                done.run();
            }, options));
            Component clipboard = Message.GUI_BUTTON_CLIPBOARD.component(player).clickEvent(ClickEvent.callback(
                    a -> {
                        player.performCommand("catamines region add " + mine + " " + name + " clipboard");
                        done.run();
                    }, options));
            Component back = Message.GUI_BUTTON_BACK.component(player)
                    .clickEvent(ClickEvent.callback(a -> menu.open(), options));
            Message.GUI_SELECT_NEW_REGION.send(player, name, confirm, clipboard, back);
        });
    }

    /**
     * Closes the menu and asks the player to select the area with WorldEdit; [Confirm] in chat then runs the
     * command (which reads the selection at that moment), [Back] reopens the menu.
     */
    private void waitForSelection(Message prompt, String region, String command) {
        player.closeInventory();
        Component confirm = Message.GUI_BUTTON_CONFIRM.component(player)
                .clickEvent(ClickEvent.runCommand("/catamines " + command));
        Component back = Message.GUI_BUTTON_BACK.component(player)
                .clickEvent(ClickEvent.runCommand("/catamines gui " + mine));
        prompt.send(player, region, confirm, back);
    }
}
