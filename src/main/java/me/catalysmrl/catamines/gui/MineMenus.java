package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Variant;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.Locale;
import java.util.OptionalLong;

/** Shared helpers for the mine menus. */
final class MineMenus {

    private MineMenus() {
    }

    /** The mine's main block as an icon: the first block of its first variant, else stone. */
    static Material icon(MineDefinition mine) {
        for (Variant variant : mine.variants().values()) {
            for (Step step : variant.steps()) {
                if (step.content() instanceof Step.Blocks blocks && !blocks.entries().isEmpty())
                    return material(blocks.entries().getFirst());
            }
        }
        return Material.STONE;
    }

    private static Material material(BlockEntry entry) {
        String id = entry.block().split("[\\[{|]", 2)[0].trim().toLowerCase(Locale.ROOT);
        Material material = Material.matchMaterial(id);
        return material != null && material.isItem() && !material.isAir() ? material : Material.STONE;
    }

    static Component displayName(Mine mine, Player viewer) {
        return Lang.get().parse(mine.definition().displayName(), viewer);
    }

    /** Time until the next timer reset as a clock, or "-". */
    static String nextReset(CataMines plugin, Mine mine) {
        if (mine.isResetting())
            return "...";
        OptionalLong seconds = plugin.getResetScheduler().secondsUntilReset(mine, System.currentTimeMillis());
        return seconds.isEmpty() ? "-" : Lang.get().time(seconds.getAsLong(), "clock", null);
    }

    /** 5 → "5", 2.5 → "2.5". */
    static String number(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value)
                : java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }
}
