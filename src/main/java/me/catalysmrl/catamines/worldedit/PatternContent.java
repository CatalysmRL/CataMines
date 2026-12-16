package me.catalysmrl.catamines.worldedit;

import com.sk89q.worldedit.world.block.BlockCategory;
import com.sk89q.worldedit.world.block.BlockType;
import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.model.yaml.PercentPattern;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * What a typed pattern becomes in a step: a block list when a block list places the same thing, so its blocks can
 * get drops, rules, hits and XP; otherwise the pattern.
 * <ul>
 *   <li>{@code 65%stone,35%andesite}: those blocks with those weights</li>
 *   <li>{@code ##oak_logs}: every block of the tag, weight 1 each (WorldEdit picks them evenly too)</li>
 * </ul>
 */
public final class PatternContent {

    /** {@code ##name} or {@code ##namespace:name}; not {@code ##*name} (random states). */
    private static final Pattern TAG = Pattern.compile("##([a-z0-9_.-]+:)?[a-z0-9_./-]+");

    private PatternContent() {
    }

    public static Step.Content of(String pattern) {
        return blocks(pattern).<Step.Content>map(Step.Blocks::new).orElse(new Step.Pattern(pattern));
    }

    /** The block list that places the same as the pattern, if there is one. */
    public static Optional<List<BlockEntry>> blocks(String pattern) {
        return PercentPattern.toBlocks(pattern).or(() -> tag(pattern.trim().toLowerCase(Locale.ROOT)));
    }

    private static Optional<List<BlockEntry>> tag(String pattern) {
        if (!TAG.matcher(pattern).matches())
            return Optional.empty();
        String id = pattern.substring(2);
        BlockCategory category = BlockCategory.REGISTRY.get(id.contains(":") ? id : "minecraft:" + id);
        Set<BlockType> types = category == null ? Set.of() : category.getAll();
        if (types.isEmpty())
            return Optional.empty();
        return Optional.of(types.stream()
                .map(BlockType::id)
                .sorted(Comparator.naturalOrder())
                .map(type -> new BlockEntry(type.startsWith("minecraft:") ? type.substring(10) : type, 1,
                        Triggers.NONE))
                .toList());
    }
}
