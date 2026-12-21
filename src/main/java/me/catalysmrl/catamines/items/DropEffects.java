package me.catalysmrl.catamines.items;

import com.destroystokyo.paper.ParticleBuilder;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.model.Drops;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.DyeColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Transformation;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * Makes dropped items easy to spot ({@code glow}, {@code beam}, {@code show-name} on drops and the {@code drop}
 * action). Glow colors come from teams on the main scoreboard ({@code catamines_glow_<color>}); players that see
 * another scoreboard (some scoreboard plugins) see the glow in white. Main thread only.
 */
public final class DropEffects {

    private static final String TEAM_PREFIX = "catamines_glow_";
    /** Most beams at once; the oldest stops when there are more. */
    private static final int MAX_BEAMS = 100;
    private static final double BEAM_HEIGHT = 4;
    /** How close players must be to see a beam. */
    private static final double BEAM_VIEW_DISTANCE = 64;
    private static final double PILLAR_HEIGHT = 40;

    private final Plugin plugin;
    private final Map<Item, Color> beams = new LinkedHashMap<>();
    private final Map<Item, Team> glowing = new LinkedHashMap<>();
    private final Map<Item, BlockDisplay> pillars = new LinkedHashMap<>();
    private @Nullable BukkitTask task;

    public DropEffects(Plugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        clearTeams(); // glows of items from before a restart
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(), 5, 5);
    }

    public void stop() {
        if (task != null)
            task.cancel();
        task = null;
        beams.clear();
        glowing.clear();
        pillars.values().forEach(Entity::remove);
        pillars.clear();
        clearTeams();
    }

    /**
     * Applies {@code effects} to a dropped item.
     *
     * @param resolveText fills in the placeholders of a {@code show-name} text, escaping their values
     *                    ({@code RuleContext.resolveText})
     */
    public void apply(Item item, Drops.Effects effects, UnaryOperator<String> resolveText) {
        if (effects.isNone())
            return;
        ItemStack stack = item.getItemStack();
        TextColor own = ownColor(stack);
        if (effects.name() != null) {
            item.customName(effects.name().equals(Drops.Effects.AUTO) ? ownName(stack)
                    : Lang.get().parseSettingText(resolveText.apply(effects.name()), null));
            item.setCustomNameVisible(true);
        }
        if (effects.glow() != null) {
            TextColor color = color(effects.glow(), own);
            NamedTextColor named = color instanceof NamedTextColor n ? n : NamedTextColor.nearestTo(color);
            Team team = team(named);
            team.addEntry(item.getUniqueId().toString());
            item.setGlowing(true);
            glowing.put(item, team);
        }
        if (effects.beam() != null && effects.pillar()) {
            pillar(item, color(effects.beam(), own));
        } else if (effects.beam() != null) {
            if (beams.size() >= MAX_BEAMS)
                beams.remove(beams.keySet().iterator().next());
            beams.put(item, Color.fromRGB(color(effects.beam(), own).value()));
        }
    }

    /**
     * {@code owner}: only {@code owner} can pick the item up, for {@code time} ({@link Drops.Item#OWNER_FOREVER}
     * until it's gone). Mobs and hoppers still can, like with vanilla owners. Nothing for a null time.
     */
    public void own(Item item, UUID owner, @Nullable Duration time) {
        if (time == null)
            return;
        item.setOwner(owner);
        if (time.equals(Drops.Item.OWNER_FOREVER))
            return;
        long ticks = Math.max(1, Math.min(time.toMillis() / 50, Integer.MAX_VALUE));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (item.isValid() && owner.equals(item.getOwner()))
                item.setOwner(null);
        }, ticks);
    }

    /**
     * {@code beam-style: pillar}: a thin, tall, full-bright block of stained glass (the nearest of the 16 colors)
     * riding on the item, so it looks like a beacon beam and follows the item.
     */
    private void pillar(Item item, TextColor color) {
        if (pillars.size() >= MAX_BEAMS)
            removePillar(pillars.keySet().iterator().next());
        Material glass = glass(color);
        float width = 0.2f;
        BlockDisplay display = item.getWorld().spawn(item.getLocation(),
                BlockDisplay.class, d -> {
                    d.setPersistent(false);
                    d.setBlock(glass.createBlockData());
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.setViewRange(4); // about 4 x 64 blocks
                    d.setTransformation(new Transformation(
                            new Vector3f(-width / 2, 0.25f, -width / 2), new Quaternionf(),
                            new Vector3f(width, (float) PILLAR_HEIGHT, width), new Quaternionf()));
                });
        item.addPassenger(display);
        pillars.put(item, display);
    }

    private void removePillar(Item item) {
        BlockDisplay display = pillars.remove(item);
        if (display != null)
            display.remove();
    }

    /** The stained glass closest to {@code color}. */
    private static Material glass(TextColor color) {
        DyeColor best = DyeColor.WHITE;
        double bestDistance = Double.MAX_VALUE;
        for (DyeColor dye : DyeColor.values()) {
            Color c = dye.getColor();
            double dr = c.getRed() - color.red(), dg = c.getGreen() - color.green(), db = c.getBlue() - color.blue();
            double distance = 0.3 * dr * dr + 0.59 * dg * dg + 0.11 * db * db;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = dye;
            }
        }
        return Material.valueOf(best.name() + "_STAINED_GLASS");
    }

    /** {@code true}: {@code own}; a name like {@code gold}; or {@code #rrggbb}. */
    private static TextColor color(String value, TextColor own) {
        if (value.equals(Drops.Effects.AUTO))
            return own;
        if (value.startsWith("#")) {
            TextColor hex = TextColor.fromHexString(value);
            return hex != null ? hex : NamedTextColor.WHITE;
        }
        NamedTextColor named = NamedTextColor.NAMES.value(value.toLowerCase(Locale.ROOT));
        return named != null ? named : NamedTextColor.WHITE;
    }

    /** The color of the item's custom name, or white. */
    private static TextColor ownColor(ItemStack stack) {
        ItemMeta meta = stack.getItemMeta();
        Component name = meta != null && meta.hasDisplayName() ? meta.displayName() : null;
        TextColor color = name == null ? null : name.color();
        if (color == null && name != null)
            color = name.children().stream().map(Component::color).filter(Objects::nonNull).findFirst()
                    .orElse(null);
        return color != null ? color : NamedTextColor.WHITE;
    }

    private static Component ownName(ItemStack stack) {
        ItemMeta meta = stack.getItemMeta();
        return meta != null && meta.hasDisplayName() ? meta.displayName() : Component.translatable(stack);
    }

    private static Team team(NamedTextColor color) {
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        String name = TEAM_PREFIX + NamedTextColor.NAMES.key(color);
        Team team = board.getTeam(name);
        if (team == null) {
            team = board.registerNewTeam(name);
            team.color(color);
        }
        return team;
    }

    private static void clearTeams() {
        for (Team team : Bukkit.getScoreboardManager().getMainScoreboard().getTeams()) {
            if (team.getName().startsWith(TEAM_PREFIX))
                team.getEntries().forEach(team::removeEntry);
        }
    }

    private void tick() {
        for (Iterator<Map.Entry<Item, BlockDisplay>> it = pillars.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Item, BlockDisplay> entry = it.next();
            if (!entry.getKey().isValid() || !entry.getValue().isValid()) {
                entry.getValue().remove();
                it.remove();
            }
        }
        for (Iterator<Map.Entry<Item, Team>> it = glowing.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Item, Team> entry = it.next();
            if (!entry.getKey().isValid()) {
                entry.getValue().removeEntry(entry.getKey().getUniqueId().toString());
                it.remove();
            }
        }
        for (Iterator<Map.Entry<Item, Color>> it = beams.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Item, Color> entry = it.next();
            Item item = entry.getKey();
            if (!item.isValid()) {
                it.remove();
                continue;
            }
            Location base = item.getLocation();
            // Who sees it, looked up once for the whole beam (not for each of its particles)
            List<Player> receivers = new ArrayList<>();
            for (Player player : base.getWorld().getPlayers()) {
                if (player.getLocation().distanceSquared(base) <= BEAM_VIEW_DISTANCE * BEAM_VIEW_DISTANCE)
                    receivers.add(player);
            }
            if (receivers.isEmpty())
                continue;
            Particle.DustOptions dust = new Particle.DustOptions(entry.getValue(), 1.2f);
            for (double y = 0.4; y <= BEAM_HEIGHT; y += 0.35) {
                new ParticleBuilder(Particle.DUST).location(base.clone().add(0, y, 0)).data(dust).count(1)
                        .offset(0, 0, 0).extra(0).receivers(receivers).spawn();
            }
        }
    }
}
