package me.catalysmrl.catamines.worldedit;

import me.catalysmrl.catamines.items.ItemHooks;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.extension.input.InputParseException;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.util.concurrency.LazyReference;
import com.sk89q.worldedit.world.block.BaseBlock;
import org.enginehub.linbus.format.snbt.LinStringIO;
import org.enginehub.linbus.tree.LinCompoundTag;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Parses block input like {@code stone}, {@code oak_stairs[facing=north]} or blocks with NBT.
 * <p>
 * NBT is accepted in vanilla form ({@code player_head{profile:{name:"Notch"}}}) and FAWE form
 * ({@code player_head|{...}}). FAWE only parses the block and its states; the NBT is parsed here with
 * lin-bus, because FAWE's own NBT parser can't read typed arrays ({@code [I;1,2,3,4]}, used by head
 * profile ids) and would drop everything after a comma if given list input.
 * <p>
 * {@code player_head|Notch} is rewritten to the 1.20.5+ {@code profile} format, since FAWE still writes
 * the old {@code SkullOwner} tag that current versions ignore.
 */
public final class BaseBlockParser {

    private static final Pattern PLAYER_NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");

    private BaseBlockParser() {
    }

    /**
     * The vanilla block a block string stands for: a block of another plugin ({@code oraxen:ruby_ore}, see
     * {@link ItemHooks#blockState}) as the block state it is placed as, anything else as it is.
     *
     * @throws IllegalArgumentException if it's a plugin block that isn't there
     */
    public static String resolve(String input) {
        String state = ItemHooks.blockState(input);
        return state != null ? state : input;
    }

    /** Whether a block string is a block of another plugin, like {@code oraxen:ruby_ore}. */
    public static boolean isPluginBlock(String input) {
        return ItemHooks.hookOf(input) != null;
    }

    public static BaseBlock parse(String input) throws InputParseException, IllegalArgumentException {
        String trimmed = resolve(input).trim();
        int split = findNbtOrExtra(trimmed);

        String blockPart = trimmed;
        String snbt = null;
        if (split >= 0) {
            String rest = trimmed.substring(split);
            String extra = rest.startsWith("|") ? rest.substring(1) : rest;
            if (extra.startsWith("{")) {
                blockPart = trimmed.substring(0, split);
                snbt = extra;
            } else if (isPlayerHead(trimmed.substring(0, split)) && PLAYER_NAME.matcher(extra).matches()) {
                blockPart = trimmed.substring(0, split);
                snbt = "{profile:{name:\"" + extra + "\"}}";
            }
            // Any other "|extra" (spawner mobs, sign text, ...) is left to FAWE as is.
        }

        BaseBlock block = WorldEdit.getInstance().getBlockFactory().parseFromInput(blockPart, context());
        if (block == null)
            throw new IllegalArgumentException("Invalid block");
        if (snbt == null)
            return block;
        return block.toImmutableState().toBaseBlock(LazyReference.computed(parseNbt(snbt)));
    }

    private static LinCompoundTag parseNbt(String snbt) {
        try {
            return LinStringIO.readFromStringUsing(snbt, LinCompoundTag::readFrom);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Invalid NBT: " + e.getMessage(), e);
        }
    }

    /** Index of the first '{' or '|' outside of [block states], or -1. */
    private static int findNbtOrExtra(String input) {
        int depth = 0;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '[') {
                depth++;
            } else if (c == ']') {
                depth--;
            } else if (depth == 0 && (c == '{' || c == '|') && i > 0) {
                return i;
            }
        }
        return -1;
    }

    private static boolean isPlayerHead(String blockPart) {
        String id = blockPart.toLowerCase(Locale.ROOT);
        int states = id.indexOf('[');
        if (states >= 0)
            id = id.substring(0, states);
        return id.equals("player_head") || id.equals("player_wall_head")
                || id.equals("minecraft:player_head") || id.equals("minecraft:player_wall_head");
    }

    private static ParserContext context() {
        ParserContext ctx = new ParserContext();
        ctx.setRestricted(false);
        ctx.setPreferringWildcard(false);
        ctx.setTryLegacy(true);
        ctx.setWorld(null);
        ctx.setSession(null);
        return ctx;
    }
}
