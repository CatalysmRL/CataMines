package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Message;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.function.Consumer;

/** What a new step fills its region with: a block list, a WorldEdit pattern, or (schematic regions) the schematic. */
public final class StepTypeMenu extends Menu {

    public enum Kind {
        BLOCKS, PATTERN, SCHEMATIC
    }

    private final String region;
    private final boolean schematic;
    private final Consumer<Kind> onPick;

    /** @param schematic whether the region is a schematic (then pasting it is offered too) */
    public StepTypeMenu(CataMines plugin, Player player, Menu parent, String region, boolean schematic,
            Consumer<Kind> onPick) {
        super(plugin, player, parent);
        this.region = region;
        this.schematic = schematic;
        this.onPick = onPick;
    }

    @Override
    protected Component title() {
        return Message.GUI_TITLE_STEP_TYPE.component(player, region);
    }

    @Override
    protected int rows() {
        return 4;
    }

    @Override
    protected void draw() {
        int first = schematic ? 11 : 12;
        set(first, Icons.item(Material.STONE, Icons.STEP_TYPE_BLOCKS, player), type -> onPick.accept(Kind.BLOCKS));
        set(first + 2, Icons.item(Material.PAPER, Icons.STEP_TYPE_PATTERN, player),
                type -> onPick.accept(Kind.PATTERN));
        if (schematic)
            set(15, Icons.item(Material.STRUCTURE_BLOCK, Icons.STEP_TYPE_SCHEMATIC, player),
                    type -> onPick.accept(Kind.SCHEMATIC));
    }
}
