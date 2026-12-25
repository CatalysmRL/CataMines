package me.catalysmrl.catamines.hologram;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.gui.HologramsMenu;
import me.catalysmrl.catamines.gui.MineMenus;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.lang.Translations;
import me.catalysmrl.catamines.model.Hologram;
import me.catalysmrl.catamines.model.HologramLine;
import me.catalysmrl.catamines.model.HologramStyle;
import me.catalysmrl.catamines.model.HologramTemplate;
import me.catalysmrl.catamines.reset.GlowingBlocks;
import me.catalysmrl.catamines.reset.MineResetter;
import me.catalysmrl.catamines.rules.RuleContext;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.logging.Level;
import java.util.regex.Pattern;

/**
 * Shows the {@code holograms:} of mines as display entities and updates their text every second (time to the next
 * reset, blocks left, ...), when a countdown second changes and when a line's frame changes. The displays aren't
 * saved with the world: they're made again when their chunk is loaded, and removed when the hologram, its mine or the
 * plugin goes away.
 * <p>
 * A hologram is a stack of pieces, bottom up from its position: text lines next to each other with the same look
 * share one text display, items and blocks have their own. An outline is the same text in the outline color, shifted
 * a pixel in 8 directions, just behind the text. Floating and spinning move every piece together: every
 * {@value #ANIMATION_TICKS} ticks they get where they should be by then, and the client glides there.
 */
public final class Holograms implements Listener {

    /** The language file's lines for holograms without their own. */
    public static final String DEFAULT_LINES = "mine.hologram";

    /** How often animated holograms get their next position (the client moves them smoothly in between). */
    static final int ANIMATION_TICKS = 5;

    /** One font pixel of a text display at size 1, in blocks. */
    private static final float PIXEL = 1 / 40f;

    /** A text row (9 pixels and 1 between rows). */
    private static final float ROW = 10 * PIXEL;

    /** How far an outline is behind its text (and the text in front of its background), per size. */
    private static final float DEPTH = 0.01f;

    private static final Pattern LINE_BREAK = Pattern.compile("<br>|<newline>|\\n", Pattern.CASE_INSENSITIVE);

    /** A text display, or an item or block display, and where it sits in the hologram. */
    private static final class Piece {
        /** The hologram's text lines this text piece shows (indexes), empty for items. */
        final List<Integer> lines = new ArrayList<>();
        final List<Display> entities = new ArrayList<>();
        /** Per entity, its offset from the piece's middle (outline copies, a block's corner), before turning. */
        final List<Vector3f> offsets = new ArrayList<>();
        HologramStyle style = HologramStyle.NONE;
        @Nullable HologramLine.Item item;
        float y;
        float scale = 1;
        int rows;
        @Nullable String text;
        /** What {@link #text} was made from: the lines with their values, and the language texts. */
        @Nullable List<String> resolved;
        @Nullable Translations translations;
    }

    private record Shown(Hologram where, HologramTemplate hologram, Map<String, ItemStack> icons, List<Piece> pieces,
            List<String> defaultLines, Interaction hitbox) {

        boolean valid() {
            return hitbox.isValid() && pieces.stream().allMatch(p -> p.entities.stream().allMatch(Display::isValid));
        }

        void remove() {
            pieces.forEach(p -> p.entities.forEach(Display::remove));
            hitbox.remove();
        }

        /** The frame each text line shows at this tick, to notice when one changes. */
        String frames(long tick) {
            StringBuilder sb = new StringBuilder();
            for (HologramLine line : hologram.lines()) {
                if (line instanceof HologramLine.Text text && text.frames().size() > 1)
                    sb.append(tick / text.frameTicksOrDefault() % text.frames().size()).append(',');
            }
            return sb.toString();
        }
    }

    private final Plugin plugin;
    private final MineRegistry registry;
    private final MineResetter resetter;
    /**
     * Per mine, what's shown now, at the index of its hologram in {@code holograms:}: null for one that isn't shown
     * (its chunk isn't loaded, or it's not for the mine's variants).
     */
    private final Map<String, List<@Nullable Shown>> shown = new HashMap<>();
    /** Per mine, the frames shown at the last update, for lines that take turns. */
    private final Map<String, String> frames = new HashMap<>();
    /** The tick each mine with a running countdown was last updated with it, see {@link #update(List)}. */
    private final Map<String, Integer> countdownUpdates = new HashMap<>();
    /** Items and blocks that couldn't be made, warned about once. */
    private final Set<String> warned = new HashSet<>();
    private @Nullable BukkitTask task;

    public Holograms(Plugin plugin, MineRegistry registry, MineResetter resetter) {
        this.plugin = plugin;
        this.registry = registry;
        this.resetter = resetter;
    }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }

    public void stop() {
        if (task != null)
            task.cancel();
        task = null;
        shown.values().forEach(Holograms::removeAll);
        shown.clear();
        frames.clear();
        countdownUpdates.clear();
    }

    private void tick() {
        long tick = Bukkit.getCurrentTick();
        if (tick % 20 == 0) {
            update();
        } else if (tick % ANIMATION_TICKS == 0) {
            // Lines that take turns show their next frame when it's time
            for (Mine mine : registry.all()) {
                List<@Nullable Shown> list = shown.get(mine.name());
                if (list != null && !Objects.equals(frames.get(mine.name()), frames(list, tick)))
                    update(mine);
            }
        }
        if (tick % ANIMATION_TICKS == 0)
            animate(tick);
    }

    private static void removeAll(List<@Nullable Shown> list) {
        for (Shown s : list)
            if (s != null)
                s.remove();
    }

    private static String frames(List<@Nullable Shown> list, long tick) {
        StringBuilder sb = new StringBuilder();
        for (Shown s : list)
            sb.append(s == null ? "" : s.frames(tick)).append(';');
        return sb.toString();
    }

    /** Brings the displays in line with the mines and refreshes their text. */
    public void update() {
        // Mines that were deleted or renamed
        for (Iterator<Map.Entry<String, List<@Nullable Shown>>> it = shown.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, List<@Nullable Shown>> entry = it.next();
            if (registry.get(entry.getKey()).isEmpty()) {
                removeAll(entry.getValue());
                frames.remove(entry.getKey());
                it.remove();
            }
        }
        countdownUpdates.keySet().removeIf(name -> registry.get(name).isEmpty());
        // Mines with a running countdown are updated with it every second already
        int tick = Bukkit.getCurrentTick();
        for (Mine mine : registry.all()) {
            Integer last = countdownUpdates.get(mine.name());
            if (last == null || tick - last > 30)
                update(mine);
        }
    }

    /** Refreshes the displays of these mines right away (their countdown just changed). */
    public void update(List<Mine> mines) {
        for (Mine mine : mines) {
            countdownUpdates.put(mine.name(), Bukkit.getCurrentTick());
            update(mine);
        }
    }

    private void update(Mine mine) {
        List<Hologram> wanted = mine.definition().holograms();
        List<@Nullable Shown> current = shown.getOrDefault(mine.name(), List.of());
        if (wanted.isEmpty() && current.isEmpty())
            return;
        CompiledMine compiled;
        try {
            compiled = resetter.compile(mine);
        } catch (CompiledMine.CompileException e) {
            compiled = null; // shown without placeholders until the mine is fixed
        }
        long tick = Bukkit.getCurrentTick();
        // The variants the mine has now and the ones the next reset fills, for holograms with show: or hide:
        List<String> nowVariants = null;
        List<String> nextVariants = null;

        List<@Nullable Shown> next = new ArrayList<>();
        for (int i = 0; i < wanted.size(); i++) {
            Hologram where = wanted.get(i);
            Shown previous = i < current.size() ? current.get(i) : null;
            if (!where.when().always()) {
                if (nowVariants == null) {
                    nowVariants = mine.currentPlan().variants();
                    nextVariants = resetter.nextPlan(mine).variants();
                }
                if (!where.when().shown(nowVariants, nextVariants)) {
                    if (previous != null)
                        previous.remove();
                    next.add(null);
                    continue;
                }
            }
            // What it shows: its own look over its preset's over the default of holograms.yml
            if (where.preset() != null && !resetter.defaults().hologramPresets().containsKey(where.preset())
                    && warned.add("preset " + where.preset()))
                plugin.getLogger().warning("Mine " + mine.name() + ": there's no hologram preset '" + where.preset()
                        + "' in holograms.yml");
            HologramTemplate hologram = resetter.defaults().effective(where);
            // item: icon, variant and next-variant show the mine's icons (redrawn when one changes, like after a reset)
            Map<String, ItemStack> icons = new HashMap<>();
            for (HologramLine line : hologram.lines())
                if (line instanceof HologramLine.Item item && item.isIcon())
                    icons.computeIfAbsent(item.iconKind(),
                            kind -> MineMenus.hologramIcon(CataMines.getInstance(), mine, kind));
            Shown old = previous;
            List<String> defaultLines = hologram.lines().isEmpty() ? defaultLines() : List.of();
            if (old != null && (!old.where().equals(where) || !old.hologram().equals(hologram)
                    || !old.icons().equals(icons) || !old.defaultLines().equals(defaultLines)
                    || !old.valid())) {
                old.remove();
                old = null;
            }
            World world = Bukkit.getWorld(where.world());
            if (world == null || !world.isChunkLoaded((int) Math.floor(where.x()) >> 4,
                    (int) Math.floor(where.z()) >> 4)) {
                if (old != null)
                    old.remove();
                next.add(null);
                continue;
            }
            Location at = new Location(world, where.x(), where.y(), where.z(), hologram.yawOrDefault(),
                    hologram.pitchOrDefault());
            if (old == null)
                old = spawn(where, hologram, icons, defaultLines, at, tick);
            RuleContext ctx = compiled == null ? null
                    : new RuleContext("hologram", mine, compiled, null, null, at, null, null, Map.of());
            for (Piece piece : old.pieces())
                showText(piece, hologram, defaultLines, ctx, tick);
            next.add(old);
        }
        removeAll(current.subList(Math.min(wanted.size(), current.size()), current.size()));
        if (next.stream().allMatch(Objects::isNull)) {
            shown.remove(mine.name());
            frames.remove(mine.name());
        } else {
            shown.put(mine.name(), next);
            showHitboxes(mine, next);
            frames.put(mine.name(), frames(next, tick));
        }
    }

    private static List<String> defaultLines() {
        Lang lang = Lang.get();
        return lang.translations().lines(lang.language(null), DEFAULT_LINES);
    }

    // ---- Making the displays ----

    private Shown spawn(Hologram where, HologramTemplate hologram, Map<String, ItemStack> icons, List<String> defaultLines,
            Location at, long tick) {
        List<Piece> pieces = layout(hologram, defaultLines);
        for (Piece piece : pieces) {
            if (piece.item == null)
                spawnText(piece, hologram, at);
            else
                spawnItem(piece, hologram, icons, at);
        }
        Shown shown = new Shown(where, hologram, icons, pieces, defaultLines, hitbox(pieces, at));
        pose(shown, tick, 0);
        return shown;
    }

    /**
     * An invisible box over the hologram that players who can change it (and only they: it's hidden from everyone
     * else, so it never gets in the way of mining) sneak + right click to open its menu.
     */
    private Interaction hitbox(List<Piece> pieces, Location at) {
        float height = 0;
        float width = 0;
        for (Piece piece : pieces) {
            height = Math.max(height, piece.y + height(piece));
            width = Math.max(width, piece.scale * 1.5f);
        }
        float h = Math.max(height, 0.5f);
        float w = Math.clamp(width, 1.5f, 5f);
        Location base = at.clone();
        base.setYaw(0);
        base.setPitch(0);
        return at.getWorld().spawn(base, Interaction.class, i -> {
            i.setPersistent(false);
            i.setVisibleByDefault(false);
            i.setInteractionHeight(h);
            i.setInteractionWidth(w);
            i.setResponsive(false);
        });
    }

    private static float height(Piece piece) {
        return piece.item != null ? piece.scale : (piece.rows * ROW + PIXEL) * piece.scale;
    }

    /** Shows the click boxes of a mine's holograms to the players who can change them, hides them from the rest. */
    private void showHitboxes(Mine mine, List<@Nullable Shown> list) {
        for (Shown s : list) {
            if (s == null)
                continue;
            for (Player player : s.hitbox().getWorld().getPlayers()) {
                if (canEdit(player, mine.name()))
                    player.showEntity(plugin, s.hitbox());
                else
                    player.hideEntity(plugin, s.hitbox());
            }
        }
    }

    private static boolean canEdit(Player player, String mine) {
        return player.hasPermission("catamines.hologram") || player.hasPermission("catamines.hologram." + mine);
    }

    /** Sneak + right click on a hologram opens its menu; without sneaking, a hint says so. */
    @EventHandler(ignoreCancelled = true)
    public void onClick(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Interaction hitbox) || event.getHand() != EquipmentSlot.HAND)
            return;
        for (Map.Entry<String, List<@Nullable Shown>> entry : shown.entrySet()) {
            List<@Nullable Shown> list = entry.getValue();
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i) == null || !list.get(i).hitbox().equals(hitbox))
                    continue;
                event.setCancelled(true);
                Player player = event.getPlayer();
                if (!canEdit(player, entry.getKey()))
                    return;
                if (player.isSneaking())
                    HologramsMenu.open(CataMines.getInstance(), player, entry.getKey(), i);
                else
                    player.sendActionBar(Message.HOLOGRAM_CLICK_HINT.component(player));
                return;
            }
        }
    }

    /** The pieces from the top line down, with their height in the stack (worked out from the bottom up). */
    private static List<Piece> layout(HologramTemplate hologram, List<String> defaultLines) {
        List<Piece> pieces = new ArrayList<>();
        if (hologram.lines().isEmpty()) {
            Piece piece = new Piece();
            piece.style = hologram.style();
            piece.rows = defaultLines.stream().mapToInt(Holograms::rows).sum();
            pieces.add(piece);
        } else {
            Piece text = null;
            for (int i = 0; i < hologram.lines().size(); i++) {
                HologramLine line = hologram.lines().get(i);
                if (line instanceof HologramLine.Text t) {
                    HologramStyle style = t.style().over(hologram.style());
                    if (text == null || !text.style.equals(style)) {
                        text = new Piece();
                        text.style = style;
                        pieces.add(text);
                    }
                    text.lines.add(i);
                    text.rows += t.frames().stream().mapToInt(Holograms::rows).max().orElse(1);
                } else {
                    Piece piece = new Piece();
                    piece.item = (HologramLine.Item) line;
                    pieces.add(piece);
                    text = null;
                }
            }
        }
        float y = 0;
        for (int i = pieces.size() - 1; i >= 0; i--) {
            Piece piece = pieces.get(i);
            piece.y = y;
            float height;
            if (piece.item != null) {
                piece.scale = (float) piece.item.size();
                height = piece.scale;
            } else {
                piece.scale = (float) piece.style.sizeOrDefault();
                height = (piece.rows * ROW + PIXEL) * piece.scale;
            }
            y += height + (float) hologram.spacingOrDefault();
        }
        return pieces;
    }

    /** Rows of a text: its line breaks + 1. */
    private static int rows(String text) {
        return (int) LINE_BREAK.matcher(text).results().count() + 1;
    }

    private void spawnText(Piece piece, HologramTemplate hologram, Location at) {
        HologramStyle style = piece.style;
        String outline = style.outlineColor();
        if (outline != null) {
            // Copies in the outline color, a little behind the text (and in front of its background)
            float w = style.outlineWidthOrDefault() * PIXEL * piece.scale;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (dx == 0 && dy == 0)
                        continue;
                    piece.entities.add(text(at, hologram, style, true));
                    piece.offsets.add(new Vector3f(dx * w, dy * w, DEPTH * piece.scale));
                }
            }
        }
        piece.entities.add(text(at, hologram, style, false));
        piece.offsets.add(new Vector3f(0, 0, outline == null ? 0 : 2 * DEPTH * piece.scale));
    }

    private TextDisplay text(Location at, HologramTemplate hologram, HologramStyle style, boolean outline) {
        return at.getWorld().spawn(at, TextDisplay.class, d -> {
            common(d, hologram, style.brightness());
            d.setBillboard(billboard(hologram.facingOrDefault()));
            d.setAlignment(switch (style.alignOrDefault()) {
                case "left" -> TextDisplay.TextAlignment.LEFT;
                case "right" -> TextDisplay.TextAlignment.RIGHT;
                default -> TextDisplay.TextAlignment.CENTER;
            });
            d.setLineWidth(style.lineWidthOrDefault());
            d.setSeeThrough(style.seeThroughOrDefault());
            int opacity = style.opacityOrDefault();
            d.setTextOpacity(opacity >= 100 ? (byte) -1 : (byte) Math.round(opacity * 2.55));
            if (outline) {
                d.setShadowed(false);
                d.setBackgroundColor(Color.fromARGB(0));
            } else {
                d.setShadowed(style.shadowOrDefault());
                Integer argb = HologramStyle.argb(style.backgroundOrDefault());
                if (argb != null)
                    d.setBackgroundColor(Color.fromARGB(argb));
            }
        });
    }

    private void spawnItem(Piece piece, HologramTemplate hologram, Map<String, ItemStack> icons, Location at) {
        HologramLine.Item item = Objects.requireNonNull(piece.item);
        boolean turns = item.spinTicks() != null || hologram.spin() != null;
        Display display;
        if (item.block()) {
            BlockData data = blockData(item.id());
            display = at.getWorld().spawn(at, BlockDisplay.class, d -> {
                common(d, hologram, item.brightness());
                d.setBlock(data);
            });
            // A block display's corner is where it is: its middle goes in the middle
            piece.offsets.add(new Vector3f(-piece.scale / 2, 0, -piece.scale / 2));
        } else {
            ItemStack icon = item.isIcon() ? icons.get(item.iconKind()) : null;
            ItemStack stack = icon != null ? icon.clone() : itemStack(item.id());
            display = at.getWorld().spawn(at, ItemDisplay.class, d -> {
                common(d, hologram, item.brightness());
                d.setItemStack(stack);
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                // Flat items turn to the player like the text unless they spin
                d.setBillboard(turns || hologram.facingOrDefault() == HologramTemplate.Facing.FIXED ? Display.Billboard.FIXED
                        : hologram.facingOrDefault() == HologramTemplate.Facing.HORIZONTAL ? Display.Billboard.HORIZONTAL
                        : Display.Billboard.VERTICAL);
            });
            // An item display's middle is where it is
            piece.offsets.add(new Vector3f(0, piece.scale / 2, 0));
        }
        if (item.glow() != null) {
            Color color = GlowingBlocks.color(item.glow());
            display.setGlowing(true);
            if (color != null)
                display.setGlowColorOverride(color);
        }
        piece.entities.add(display);
    }

    private static void common(Display d, HologramTemplate hologram, @Nullable Integer brightness) {
        d.setPersistent(false);
        if (hologram.viewRange() != null)
            d.setViewRange((float) (hologram.viewRange() / 64));
        if (brightness != null)
            d.setBrightness(new Display.Brightness(brightness, brightness));
    }

    private static Display.Billboard billboard(HologramTemplate.Facing facing) {
        return switch (facing) {
            case PLAYER -> Display.Billboard.CENTER;
            case VERTICAL -> Display.Billboard.VERTICAL;
            case HORIZONTAL -> Display.Billboard.HORIZONTAL;
            case FIXED -> Display.Billboard.FIXED;
        };
    }

    private BlockData blockData(String id) {
        try {
            return Bukkit.createBlockData(id.trim().toLowerCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            if (warned.add("block " + id))
                plugin.getLogger().warning("Hologram block '" + id + "' isn't a block, showing a barrier");
            return Material.BARRIER.createBlockData();
        }
    }

    private ItemStack itemStack(String id) {
        try {
            return CataMines.getInstance().getItemLibrary().create(id);
        } catch (RuntimeException e) {
            if (warned.add("item " + id))
                plugin.getLogger().log(Level.WARNING, "Hologram item '" + id + "' can't be made, showing a barrier: "
                        + e.getMessage());
            return new ItemStack(Material.BARRIER);
        }
    }

    // ---- Text ----

    private static void showText(Piece piece, HologramTemplate hologram, List<String> defaultLines,
            @Nullable RuleContext ctx, long tick) {
        if (piece.item != null)
            return;
        List<String> lines = new ArrayList<>();
        if (hologram.lines().isEmpty()) {
            lines.addAll(defaultLines);
        } else {
            for (int index : piece.lines)
                lines.add(((HologramLine.Text) hologram.lines().get(index)).frame(tick));
        }
        if (ctx != null)
            lines.replaceAll(line -> ctx.resolveText(line, null));
        Lang lang = Lang.get();
        if (lines.equals(piece.resolved) && lang.translations() == piece.translations)
            return;
        piece.resolved = lines;
        piece.translations = lang.translations();
        List<Component> parsed = new ArrayList<>();
        for (String line : lines)
            parsed.add(lang.parseSettingText(line, null));
        Component text = Component.join(JoinConfiguration.newlines(), parsed);
        String key = GsonComponentSerializer.gson().serialize(text);
        if (key.equals(piece.text))
            return;
        piece.text = key;
        String outline = piece.style.outlineColor();
        Component copy = outline == null ? null : recolor(text, color(outline));
        int last = piece.entities.size() - 1;
        for (int i = 0; i <= last; i++)
            ((TextDisplay) piece.entities.get(i)).text(i == last || copy == null ? text : copy);
    }

    private static TextColor color(String value) {
        Color color = GlowingBlocks.color(value);
        return TextColor.color(color == null ? 0 : color.asRGB());
    }

    /** The same text (letters, fonts, bold, ...) all in one color, for an outline. */
    static Component recolor(Component component, TextColor color) {
        List<Component> children = new ArrayList<>(component.children().size());
        for (Component child : component.children())
            children.add(recolor(child, color));
        return component.color(color).children(children);
    }

    // ---- Floating and spinning ----

    private void animate(long tick) {
        for (List<@Nullable Shown> list : shown.values()) {
            for (Shown s : list) {
                if (s != null && s.hologram().animated())
                    pose(s, tick + ANIMATION_TICKS, ANIMATION_TICKS);
            }
        }
    }

    /** Puts every piece where it is at {@code tick}, gliding there over {@code ticks}. */
    private static void pose(Shown shown, long tick, int ticks) {
        HologramTemplate hologram = shown.hologram();
        float lift = hologram.floatOrDefault() == 0 ? 0 : (float) (hologram.floatOrDefault() / 2
                * Math.sin(2 * Math.PI * (tick % hologram.floatTicksOrDefault()) / hologram.floatTicksOrDefault()));
        float turn = angle(hologram.spin(), tick);
        for (Piece piece : shown.pieces()) {
            float own = piece.item == null ? 0 : angle(piece.item.spinTicks(), tick);
            Quaternionf rotation = new Quaternionf().rotateY(turn + own);
            for (int i = 0; i < piece.entities.size(); i++) {
                Vector3f translation = rotation.transform(new Vector3f(piece.offsets.get(i)))
                        .add(0, piece.y + lift, 0);
                Display d = piece.entities.get(i);
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(ticks);
                d.setTransformation(new Transformation(translation, rotation,
                        new Vector3f(piece.scale, piece.scale, piece.scale), new Quaternionf()));
            }
        }
    }

    /** The angle (radians) of a turn that takes {@code ticks}, at {@code tick}; 0 without one. */
    private static float angle(@Nullable Integer ticks, long tick) {
        return ticks == null ? 0 : (float) (2 * Math.PI * (tick % ticks) / ticks);
    }
}
