package me.catalysmrl.catamines.worldedit;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.extension.input.InputParseException;
import com.sk89q.worldedit.registry.state.Property;
import com.sk89q.worldedit.world.block.BaseBlock;
import com.sk89q.worldedit.world.block.BlockState;
import me.catalysmrl.catamines.engine.BlockMatching;
import me.catalysmrl.catamines.model.BlockEntry;
import org.bukkit.block.Block;
import org.enginehub.linbus.tree.LinByteArrayTag;
import org.enginehub.linbus.tree.LinCompoundTag;
import org.enginehub.linbus.tree.LinIntArrayTag;
import org.enginehub.linbus.tree.LinListTag;
import org.enginehub.linbus.tree.LinLongArrayTag;
import org.enginehub.linbus.tree.LinTag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/** Recognizes broken blocks as a block entry, per its {@code match-by}. */
public final class BlockMatcher {

    private final String type;
    private final BlockEntry.MatchBy mode;
    private final Map<String, String> states;
    private final @Nullable Map<String, Object> nbt;

    private BlockMatcher(String type, BlockEntry.MatchBy mode, Map<String, String> states,
            @Nullable Map<String, Object> nbt) {
        this.type = type;
        this.mode = mode;
        this.states = states;
        this.nbt = nbt;
    }

    public static BlockMatcher of(BlockEntry entry) throws InputParseException {
        // Blocks of other plugins are vanilla block states, so they're always told apart by all their states
        String block = BaseBlockParser.resolve(entry.block());
        boolean byType = entry.matchBy() == BlockEntry.MatchBy.TYPE;
        BlockEntry.MatchBy mode = byType && BaseBlockParser.isPluginBlock(entry.block()) ? BlockEntry.MatchBy.STATES
                : entry.matchBy();
        BaseBlock parsed = BaseBlockParser.parse(block);
        Map<String, String> states = new HashMap<>();
        if (mode != BlockEntry.MatchBy.TYPE) {
            // The written states, with the values as WorldEdit understood them
            Map<String, String> all = states(parsed.toImmutableState());
            for (String name : BlockMatching.writtenStates(block).keySet()) {
                if (all.containsKey(name))
                    states.put(name, all.get(name));
            }
        }
        Map<String, Object> nbt = null;
        if (mode == BlockEntry.MatchBy.NBT && parsed.getNbt() != null && plain(parsed.getNbt())
                instanceof Map<?, ?> map && !map.isEmpty())
            nbt = cast(map);
        return new BlockMatcher(parsed.getBlockType().id(), mode, Map.copyOf(states), nbt);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> cast(Map<?, ?> map) {
        return (Map<String, Object>) map;
    }

    public String type() {
        return type;
    }

    public BlockEntry.MatchBy mode() {
        return mode;
    }

    /** How much must match: written states plus written NBT values. Higher is checked first. */
    public int specificity() {
        return states.size() + leaves(nbt);
    }

    private static int leaves(@Nullable Object value) {
        if (value instanceof Map<?, ?> map)
            return map.values().stream().mapToInt(BlockMatcher::leaves).sum();
        if (value instanceof List<?> list)
            return list.stream().mapToInt(BlockMatcher::leaves).sum();
        return value == null ? 0 : 1;
    }

    public boolean matches(Seen seen) {
        if (!type.equals(seen.type()))
            return false;
        if (!BlockMatching.statesMatch(states, seen.states()))
            return false;
        return nbt == null || BlockMatching.nbtContains(seen.nbt().get(), nbt);
    }

    /**
     * A block as it was broken: its type id ({@code minecraft:stone}), all its states, and its NBT, read only if an
     * entry needs it.
     */
    public record Seen(String type, Map<String, String> states, Supplier<@Nullable Map<String, Object>> nbt) {

        public static Seen of(Block block) {
            BlockState state = BukkitAdapter.adapt(block.getBlockData());
            Supplier<@Nullable Map<String, Object>> nbt = new Supplier<>() {
                private boolean read;
                private @Nullable Map<String, Object> value;

                @Override
                public @Nullable Map<String, Object> get() {
                    if (!read) {
                        read = true;
                        BaseBlock full = BukkitAdapter.adapt(block.getWorld())
                                .getFullBlock(BukkitAdapter.asBlockVector(block.getLocation()));
                        LinCompoundTag tag = full.getNbt();
                        value = tag != null && plain(tag) instanceof Map<?, ?> map ? cast(map) : null;
                    }
                    return value;
                }
            };
            return new Seen(state.getBlockType().id(), BlockMatcher.states(state), nbt);
        }

        /** A block that is already gone: its NBT can't be read anymore. */
        public static Seen of(org.bukkit.block.BlockState snapshot) {
            BlockState state = BukkitAdapter.adapt(snapshot.getBlockData());
            return new Seen(state.getBlockType().id(), BlockMatcher.states(state), () -> null);
        }
    }

    private static Map<String, String> states(BlockState state) {
        Map<String, String> states = new HashMap<>();
        for (Map.Entry<Property<?>, Object> entry : state.getStates().entrySet())
            states.put(entry.getKey().getName(), String.valueOf(entry.getValue()).toLowerCase(Locale.ROOT));
        return states;
    }

    /** NBT as plain values for {@link BlockMatching#nbtContains}. */
    private static @Nullable Object plain(LinTag<?> tag) {
        return switch (tag) {
            case LinCompoundTag compound -> {
                Map<String, Object> map = new LinkedHashMap<>();
                compound.value().forEach((key, value) -> map.put(key, plain(value)));
                yield map;
            }
            case LinListTag<?> list -> {
                List<Object> values = new ArrayList<>();
                for (LinTag<?> element : list.value())
                    values.add(plain(element));
                yield values;
            }
            case LinByteArrayTag bytes -> {
                List<Object> values = new ArrayList<>();
                for (byte b : bytes.value())
                    values.add(b);
                yield values;
            }
            case LinIntArrayTag ints -> {
                List<Object> values = new ArrayList<>();
                for (int i : ints.value())
                    values.add(i);
                yield values;
            }
            case LinLongArrayTag longs -> {
                List<Object> values = new ArrayList<>();
                for (long l : longs.value())
                    values.add(l);
                yield values;
            }
            default -> tag.value();
        };
    }
}
