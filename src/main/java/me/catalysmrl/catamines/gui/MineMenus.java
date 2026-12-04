package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Lang;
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

    /** Icon of something with nothing in it yet: click to fill it. */
    static final Material EMPTY = Material.BOOK;

    /** A mine's icon: the icon of the variant that's picked most often (empty: a book). */
    static Material icon(MineDefinition mine) {
        return mine.variants().values().stream()
                .filter(variant -> icon(variant) != EMPTY)
                .max(java.util.Comparator.comparingDouble(Variant::weight))
                .map(MineMenus::icon)
                .orElse(EMPTY);
    }

    /**
     * A variant's icon: the icon of its last step that isn't empty. Later steps fill over earlier ones, so the last
     * one is usually what makes the variant special (the jackpot's diamond core over the glass).
     */
    static Material icon(Variant variant) {
        for (int i = variant.steps().size() - 1; i >= 0; i--) {
            Material material = icon(variant.steps().get(i));
            if (material != EMPTY)
                return material;
        }
        return EMPTY;
    }

    /**
     * A step's icon: its rarest block (the one worth mining, like the ores in stone), paper for a pattern, a
     * structure block for a schematic, a book when empty.
     */
    static Material icon(Step step) {
        return switch (step.content()) {
            case Step.Blocks blocks -> blocks.entries().stream()
                    .filter(entry -> material(entry.block()) != Material.STONE || isStone(entry.block()))
                    .min(java.util.Comparator.comparingDouble(me.catalysmrl.catamines.model.BlockEntry::chance))
                    .map(entry -> material(entry.block()))
                    .orElse(blocks.entries().isEmpty() ? EMPTY : Material.STONE);
            case Step.Pattern ignored -> Material.PAPER;
            case Step.Schematic ignored -> Material.STRUCTURE_BLOCK;
        };
    }

    private static boolean isStone(String block) {
        return block.split("[\\[{|]", 2)[0].trim().toLowerCase(Locale.ROOT).replace("minecraft:", "").equals("stone");
    }

    /** The item for a block string like {@code oak_log[axis=y]} or {@code player_head{...}}, else stone. */
    static Material material(String block) {
        String id = block.split("[\\[{|]", 2)[0].trim().toLowerCase(Locale.ROOT);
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

    /** A typed number above 0 ("25", "2.5", "25%"), or null. */
    static @org.jetbrains.annotations.Nullable Double parsePositive(String input) {
        try {
            double value = Double.parseDouble(input.replace("%", "").replace(',', '.').trim());
            return value > 0 && Double.isFinite(value) ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 5 → "5", 2.5 → "2.5". */
    static String number(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value)
                : java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }
}
