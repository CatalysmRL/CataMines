package me.catalysmrl.catamines.worldedit;

import org.enginehub.linbus.tree.LinCompoundTag;
import org.enginehub.linbus.tree.LinListTag;
import org.enginehub.linbus.tree.LinNumberTag;
import org.enginehub.linbus.tree.LinStringTag;
import org.enginehub.linbus.tree.LinTag;
import org.enginehub.linbus.tree.LinTagType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Block strings ({@code block[states]{nbt}}, as stored in mine files) built from an item or a block in the world.
 * Only lin-bus, so it's unit tested.
 */
public final class BlockStrings {

    /** Keys a block in the world has in its NBT that only say where it is, not what it is. */
    private static final Set<String> POSITION_KEYS = Set.of("x", "y", "z", "id", "keepPacked");

    private BlockStrings() {
    }

    /** {@code oak_stairs[facing=north]{...}}; states and NBT are left out when empty. */
    public static String of(String id, Map<String, String> states, @Nullable LinCompoundTag nbt) {
        StringBuilder sb = new StringBuilder(minimal(id));
        if (!states.isEmpty()) {
            sb.append('[');
            states.forEach((key, value) -> sb.append(key).append('=').append(value).append(','));
            sb.setCharAt(sb.length() - 1, ']');
        }
        LinCompoundTag pruned = nbt == null ? null : prune(nbt);
        if (pruned != null)
            sb.append(Snbt.write(pruned));
        return sb.toString();
    }

    /**
     * The block an item places, with what the item carries that the game turns into block data when it's placed
     * (1.20.5+ item components): {@code profile} (a head's skin), {@code container} (a chest's items),
     * {@code block_entity_data} (a creative copy) and {@code block_state}.
     *
     * @param item    the item's NBT ({@code id}, {@code count}, {@code components})
     * @param blockId the block the item places, like {@code player_head}
     */
    public static String fromItem(LinCompoundTag item, String blockId) {
        LinCompoundTag components = item.findTag("components", LinTagType.compoundTag());
        if (components == null)
            return minimal(blockId);
        Map<String, String> states = new LinkedHashMap<>();
        LinCompoundTag.Builder nbt = LinCompoundTag.builder();

        LinCompoundTag blockState = components.findTag("minecraft:block_state", LinTagType.compoundTag());
        if (blockState != null) {
            blockState.value().forEach((key, value) -> {
                if (value instanceof LinStringTag string)
                    states.put(key, string.value());
            });
        }
        LinCompoundTag entityData = components.findTag("minecraft:block_entity_data", LinTagType.compoundTag());
        if (entityData != null) {
            entityData.value().forEach((key, value) -> {
                if (!POSITION_KEYS.contains(key))
                    nbt.put(key, value);
            });
        }
        LinTag<?> profile = components.value().get("minecraft:profile");
        if (profile != null)
            nbt.put("profile", profile);
        if (components.value().get("minecraft:container") instanceof LinListTag<?> container) {
            LinListTag.Builder<LinCompoundTag> items = LinListTag.builder(LinTagType.compoundTag());
            for (LinTag<?> entry : container.value()) {
                if (!(entry instanceof LinCompoundTag slot)
                        || !(slot.value().get("slot") instanceof LinNumberTag<?> number)
                        || !(slot.value().get("item") instanceof LinCompoundTag stack))
                    continue;
                // Item stacks in a block keep their own form, plus Slot
                items.add(stack.toBuilder().putByte("Slot", number.value().byteValue()).build());
            }
            nbt.put("Items", items.build());
        }
        return of(blockId, states, nbt.build());
    }

    /**
     * A block in the world as WorldEdit reads it.
     *
     * @param states only the states that differ from the block's default, so {@code redstone_ore} stays plain
     * @param nbt    its block entity data, if any (the position is left out)
     */
    public static String fromWorld(String id, Map<String, String> states, @Nullable LinCompoundTag nbt) {
        if (nbt == null)
            return of(id, states, null);
        LinCompoundTag.Builder kept = LinCompoundTag.builder();
        nbt.value().forEach((key, value) -> {
            if (!POSITION_KEYS.contains(key))
                kept.put(key, value);
        });
        return of(id, states, kept.build());
    }

    /**
     * Leaves out empty lists and compounds, deep down too (null if nothing is left): an empty one means the same as
     * none, and SNBT readers (lin-bus too) can't read {@code []} or {@code {}} back.
     */
    private static @Nullable LinCompoundTag prune(LinCompoundTag compound) {
        LinCompoundTag.Builder kept = LinCompoundTag.builder();
        boolean any = false;
        for (Map.Entry<String, LinTag<?>> entry : compound.value().entrySet()) {
            LinTag<?> value = prune(entry.getValue());
            if (value != null) {
                kept.put(entry.getKey(), value);
                any = true;
            }
        }
        return any ? kept.build() : null;
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static @Nullable LinTag<?> prune(LinTag<?> tag) {
        if (tag instanceof LinCompoundTag compound)
            return prune(compound);
        if (tag instanceof LinListTag<?> list) {
            List<LinTag<?>> kept = new ArrayList<>();
            for (LinTag<?> element : list.value()) {
                LinTag<?> value = prune(element);
                if (value != null)
                    kept.add(value);
            }
            return kept.isEmpty() ? null : LinListTag.of((LinTagType) list.elementType(), (List) kept);
        }
        return tag;
    }

    /** The block type of a block string: {@code oak_stairs} for {@code minecraft:oak_stairs[facing=north]{...}}. */
    public static String typeOf(String block) {
        return minimal(block.split("[\\[{|]", 2)[0].trim().toLowerCase(Locale.ROOT));
    }

    private static String minimal(String id) {
        return id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
    }
}
