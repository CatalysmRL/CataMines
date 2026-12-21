package me.catalysmrl.catamines.rules;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.Region;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.model.yaml.Ticks;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Targeters for places ({@code @origin}, {@code @mineCenter}, {@code @randomInMine}, {@code @randomNear},
 * {@code @ring}) and effect actions ({@code particle}, {@code potion}, {@code teleport}, {@code launch},
 * {@code lightning}).
 */
final class EffectComponents {

    private static final String[] AMOUNT = { "amount", "a" };
    private static final String[] RADIUS = { "r", "radius" };
    /** Most places a location targeter makes at once. */
    private static final int MAX_PLACES = 200;

    private EffectComponents() {
    }

    static void register(RuleRegistry registry) {
        registerTargeters(registry);
        registerActions(registry);
    }

    // ---- Targeters ----

    private static void registerTargeters(RuleRegistry registry) {
        registry.registerTargeter(new RuleComponents.Targeter() {
            @Override
            public List<RuleContext.Target> targets(RuleContext ctx, Args args) {
                return List.of(place(origin(ctx)));
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of());
            }
        }, "origin", "block");

        registry.registerTargeter(new RuleComponents.Targeter() {
            @Override
            public List<RuleContext.Target> targets(RuleContext ctx, Args args) {
                return List.of(place(RuleDispatcher.center(ctx.compiled(), ctx.mine().currentPlan())));
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of());
            }
        }, "minecenter", "center");

        registry.registerTargeter(new RuleComponents.Targeter() {
            @Override
            public List<RuleContext.Target> targets(RuleContext ctx, Args args) {
                int amount = amount(ctx, args);
                boolean air = "true".equalsIgnoreCase(args.raw("air"));
                List<RuleContext.Target> targets = new ArrayList<>();
                for (int i = 0; i < amount; i++) {
                    Location spot = randomInMine(ctx.compiled(), air);
                    if (spot != null)
                        targets.add(place(spot));
                }
                return targets;
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("amount", "a", "air"));
                args.requireNumber(1, MAX_PLACES, AMOUNT);
                requireBoolean(args, "air");
            }
        }, "randominmine", "rim");

        registry.registerTargeter(new RuleComponents.Targeter() {
            @Override
            public List<RuleContext.Target> targets(RuleContext ctx, Args args) {
                int amount = amount(ctx, args);
                double radius = args.number(ctx, null, 5, RADIUS);
                Location origin = origin(ctx);
                ThreadLocalRandom random = ThreadLocalRandom.current();
                List<RuleContext.Target> targets = new ArrayList<>();
                for (int i = 0; i < amount; i++) {
                    // Evenly spread in the sphere: random direction, distance weighted by volume
                    Vector direction = new Vector(random.nextGaussian(), random.nextGaussian(), random.nextGaussian());
                    if (direction.lengthSquared() == 0)
                        direction = new Vector(0, 1, 0);
                    double distance = radius * Math.cbrt(random.nextDouble());
                    targets.add(place(origin.clone().add(direction.normalize().multiply(distance))));
                }
                return targets;
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("amount", "a", "r", "radius"));
                args.requireNumber(1, MAX_PLACES, AMOUNT);
                args.requireNumber(0, 100, RADIUS);
            }
        }, "randomnear", "rnear");

        registry.registerTargeter(new RuleComponents.Targeter() {
            @Override
            public List<RuleContext.Target> targets(RuleContext ctx, Args args) {
                int amount = args.has(AMOUNT) ? amount(ctx, args) : 12;
                double radius = args.number(ctx, null, 3, RADIUS);
                Location origin = origin(ctx);
                List<RuleContext.Target> targets = new ArrayList<>();
                for (int i = 0; i < amount; i++) {
                    double angle = 2 * Math.PI * i / amount;
                    targets.add(place(origin.clone().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius)));
                }
                return targets;
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("amount", "a", "r", "radius"));
                args.requireNumber(1, MAX_PLACES, AMOUNT);
                args.requireNumber(0, 100, RADIUS);
            }
        }, "ring");
    }

    private static RuleContext.Target place(Location location) {
        return new RuleContext.Target(null, location);
    }

    private static int amount(RuleContext ctx, Args args) {
        return (int) Math.max(1, Math.min(MAX_PLACES, Math.round(args.number(ctx, null, 1, AMOUNT))));
    }

    /**
     * Where the event happened: the middle of the block for block events, the player for enter/leave, the mine's
     * middle for the rest.
     */
    static Location origin(RuleContext ctx) {
        return switch (ctx.trigger()) {
            case RuleDispatcher.BREAK, RuleDispatcher.PLACE, RuleDispatcher.REMAINING ->
                    ctx.location().toBlockLocation().add(0.5, 0.5, 0.5);
            default -> ctx.location().clone();
        };
    }

    /** The middle of a random block in the mine (an air block with {@code air}); null if none was found. */
    private static @Nullable Location randomInMine(CompiledMine compiled, boolean air) {
        List<CompiledMine.CompiledRegion> regions = List.copyOf(compiled.regions().values());
        long total = 0;
        for (CompiledMine.CompiledRegion region : regions)
            total += Math.max(1, region.region().getVolume());
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int attempt = 0; attempt < 20; attempt++) {
            // A region by its size, then a block in its bounding box that's really inside (cylinders, polygons)
            long pick = random.nextLong(total);
            CompiledMine.CompiledRegion chosen = regions.getLast();
            for (CompiledMine.CompiledRegion region : regions) {
                pick -= Math.max(1, region.region().getVolume());
                if (pick < 0) {
                    chosen = region;
                    break;
                }
            }
            Region region = chosen.region();
            BlockVector3 min = region.getMinimumPoint();
            BlockVector3 max = region.getMaximumPoint();
            BlockVector3 point = BlockVector3.at(random.nextInt(min.x(), max.x() + 1),
                    random.nextInt(min.y(), max.y() + 1), random.nextInt(min.z(), max.z() + 1));
            if (!region.contains(point))
                continue;
            World world = BukkitAdapter.adapt(chosen.world());
            if (air && !world.getBlockAt(point.x(), point.y(), point.z()).getType().isAir())
                continue;
            return new Location(world, point.x() + 0.5, point.y() + 0.5, point.z() + 0.5);
        }
        return null;
    }

    // ---- Actions ----

    private static void registerActions(RuleRegistry registry) {
        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                Particle particle = particle(args.text(ctx, target, "p", "particle"));
                if (particle == null)
                    return;
                Location at = target.player() != null ? target.player().getLocation().add(0, 1, 0)
                        : target.location();
                int amount = (int) Math.max(1, Math.min(1000, args.number(ctx, target, 10, AMOUNT)));
                double spread = args.number(ctx, target, 0.3, "spread", "s");
                double speed = args.number(ctx, target, 0, "speed");
                at.getWorld().spawnParticle(particle, at, amount, spread, spread, spread, speed,
                        data(particle, ctx, target, args));
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("p", "particle", "amount", "a", "spread", "s", "speed", "color", "to",
                        "size", "block", "item"));
                args.require("p", "particle");
                args.requireNumber(1, 1000, AMOUNT);
                args.requireNumber(0, 100, "spread", "s");
                args.requireNumber(0, 100, "speed");
                args.requireNumber(0.01, 10, "size");
                String name = args.raw("p", "particle");
                if (placeholder(name))
                    return;
                Particle particle = particle(name);
                if (particle == null)
                    throw new IllegalArgumentException("'" + name + "' isn't a particle, like flame or happy_villager");
                Class<?> type = particle.getDataType();
                if (type != Void.class && type != Particle.DustOptions.class && type != Particle.DustTransition.class
                        && type != BlockData.class && type != ItemStack.class && type != Color.class
                        && type != Float.class && type != Integer.class)
                    throw new IllegalArgumentException("the particle '" + name + "' isn't supported");
                for (String key : new String[] { "color", "to" }) {
                    String color = args.raw(key);
                    if (color != null && !placeholder(color) && color(color) == null)
                        throw new IllegalArgumentException("'" + color + "' isn't a color like #ff8800");
                }
                String block = args.raw("block");
                if (block != null && !placeholder(block))
                    Bukkit.createBlockData(block); // throws IllegalArgumentException with the reason
            }
        }, "particle");

        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                Player player = target.player();
                PotionEffectType type = potion(args.text(ctx, target, "effect", "e", "type"));
                if (player == null || type == null)
                    return;
                if ("true".equalsIgnoreCase(args.raw("remove"))) {
                    player.removePotionEffect(type);
                    return;
                }
                long ticks = args.has("duration", "d")
                        ? Ticks.parse(args.text(ctx, target, "duration", "d")).orElse(200) : 200;
                int level = (int) Math.max(1, Math.min(255, args.number(ctx, target, 1, "level", "l")));
                boolean particles = !"false".equalsIgnoreCase(args.raw("particles"));
                player.addPotionEffect(new PotionEffect(type, (int) Math.min(Integer.MAX_VALUE, ticks), level - 1,
                        false, particles, true));
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("effect", "e", "type", "duration", "d", "level", "l", "particles", "remove"));
                args.require("effect", "e", "type");
                args.requireNumber(1, 255, "level", "l");
                requireBoolean(args, "particles");
                requireBoolean(args, "remove");
                String name = args.raw("effect", "e", "type");
                if (!placeholder(name) && potion(name) == null)
                    throw new IllegalArgumentException("'" + name + "' isn't a potion effect, like speed or haste");
                String duration = args.raw("duration", "d");
                if (duration != null && !placeholder(duration) && Ticks.parse(duration).orElse(0) <= 0)
                    throw new IllegalArgumentException("'duration' must be a time, like 200 (ticks), 10s, 1m or 1h");
            }
        }, "potion");

        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                Player player = target.player();
                if (player == null)
                    return;
                Location to = destination(ctx, player, args);
                if (to != null)
                    player.teleport(to);
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("to", "x", "y", "z", "world", "w", "yaw", "pitch"));
                String to = args.raw("to");
                boolean coordinates = args.has("x") || args.has("y") || args.has("z");
                if (to == null && !coordinates)
                    throw new IllegalArgumentException("needs 'to' (origin, center or out) or coordinates x, y, z");
                if (to != null && coordinates)
                    throw new IllegalArgumentException("use either 'to' or coordinates");
                if (to != null && !placeholder(to)
                        && !List.of("origin", "center", "out").contains(to.toLowerCase(Locale.ROOT)))
                    throw new IllegalArgumentException("'to' must be origin, center or out");
                for (String axis : new String[] { "x", "y", "z", "yaw", "pitch" }) {
                    String value = args.raw(axis);
                    if (value != null && !placeholder(value) && coordinate(value, 0) == null)
                        throw new IllegalArgumentException("'" + axis + "' must be a number, or ~ / ~5 for the "
                                + "player's own position");
                }
                String world = args.raw("world", "w");
                if (world != null && !placeholder(world) && Bukkit.getWorld(world) == null)
                    throw new IllegalArgumentException("there's no world '" + world + "'");
            }
        }, "teleport", "tp");

        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                Player player = target.player();
                if (player == null)
                    return;
                Vector push = new Vector(args.number(ctx, target, 0, "x"), args.number(ctx, target, 0, "y"),
                        args.number(ctx, target, 0, "z"));
                double forward = args.number(ctx, target, 0, "forward", "f");
                if (forward != 0)
                    push.add(player.getLocation().getDirection().multiply(forward));
                double away = args.number(ctx, target, 0, "away");
                if (away != 0) {
                    Vector from = player.getLocation().toVector().subtract(origin(ctx).toVector()).setY(0);
                    if (from.lengthSquared() > 1e-6)
                        push.add(from.normalize().multiply(away));
                }
                player.setVelocity(player.getVelocity().add(push));
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("x", "y", "z", "forward", "f", "away"));
                for (String[] names : new String[][] { { "x" }, { "y" }, { "z" }, { "forward", "f" }, { "away" } })
                    args.requireNumber(-10, 10, names);
                if (!args.has("x") && !args.has("y") && !args.has("z") && !args.has("forward", "f")
                        && !args.has("away"))
                    throw new IllegalArgumentException("needs a direction: x, y, z, forward or away");
            }
        }, "launch", "velocity");

        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                Location at = target.location();
                if ("true".equalsIgnoreCase(args.raw("damage")))
                    at.getWorld().strikeLightning(at);
                else
                    at.getWorld().strikeLightningEffect(at);
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("damage"));
                requireBoolean(args, "damage");
            }
        }, "lightning");
    }

    /** Where {@code teleport} sends the player; null if nowhere (like {@code to=out} outside the mine). */
    private static @Nullable Location destination(RuleContext ctx, Player player, Args args) {
        Location here = player.getLocation();
        String to = args.text(ctx, null, "to");
        if (to != null) {
            return switch (to.toLowerCase(Locale.ROOT)) {
                case "origin" -> withLook(origin(ctx), here);
                case "center" -> withLook(RuleDispatcher.center(ctx.compiled(), ctx.mine().currentPlan()), here);
                case "out" -> out(ctx.compiled(), here);
                default -> null;
            };
        }
        String worldName = args.text(ctx, null, "world", "w");
        World world = worldName == null ? here.getWorld() : Bukkit.getWorld(worldName);
        if (world == null)
            return null;
        Double x = coordinate(args.text(ctx, null, "x"), here.getX());
        Double y = coordinate(args.text(ctx, null, "y"), here.getY());
        Double z = coordinate(args.text(ctx, null, "z"), here.getZ());
        Double yaw = coordinate(args.text(ctx, null, "yaw"), here.getYaw());
        Double pitch = coordinate(args.text(ctx, null, "pitch"), here.getPitch());
        if (x == null || y == null || z == null || yaw == null || pitch == null)
            return null;
        return new Location(world, x, y, z, yaw.floatValue(), pitch.floatValue());
    }

    /** Out of the mine like after a reset: its reset location, or on top of the region the player is in. */
    private static @Nullable Location out(CompiledMine compiled, Location here) {
        Location location = compiled.resetTeleportLocation();
        if (location != null)
            return location;
        for (CompiledMine.CompiledRegion region : compiled.regions().values()) {
            if (region.contains(here)) {
                Location top = here.clone();
                top.setY(region.region().getMaximumPoint().y() + 1);
                return top;
            }
        }
        return null;
    }

    private static Location withLook(Location location, Location look) {
        location.setYaw(look.getYaw());
        location.setPitch(look.getPitch());
        return location;
    }

    /** {@code 12.5}, or relative to {@code own}: {@code ~} or {@code ~-3}; missing is {@code own}. */
    static @Nullable Double coordinate(@Nullable String value, double own) {
        if (value == null)
            return own;
        String s = value.trim();
        try {
            if (s.startsWith("~"))
                return own + (s.length() == 1 ? 0 : Double.parseDouble(s.substring(1)));
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static @Nullable Particle particle(@Nullable String name) {
        NamespacedKey key = key(name);
        return key == null ? null : Registry.PARTICLE_TYPE.get(key);
    }

    private static @Nullable PotionEffectType potion(@Nullable String name) {
        NamespacedKey key = key(name);
        return key == null ? null : Registry.EFFECT.get(key);
    }

    private static @Nullable NamespacedKey key(@Nullable String name) {
        return name == null ? null : NamespacedKey.fromString(name.trim().toLowerCase(Locale.ROOT));
    }

    /** The extra data some particles need: a color for dust, a block for block particles, ... */
    private static @Nullable Object data(Particle particle, RuleContext ctx, RuleContext.Target target, Args args) {
        Class<?> type = particle.getDataType();
        Color color = color(args.text(ctx, target, "color"));
        float size = (float) args.number(ctx, target, 1, "size");
        if (type == Particle.DustOptions.class)
            return new Particle.DustOptions(color != null ? color : Color.WHITE, size);
        if (type == Particle.DustTransition.class) {
            Color to = color(args.text(ctx, target, "to"));
            return new Particle.DustTransition(color != null ? color : Color.WHITE, to != null ? to : Color.WHITE,
                    size);
        }
        if (type == Color.class)
            return color != null ? color : Color.WHITE;
        if (type == BlockData.class) {
            String block = args.text(ctx, target, "block");
            try {
                return Bukkit.createBlockData(block != null ? block : ctx.blockType() != null ? ctx.blockType()
                        : "stone");
            } catch (IllegalArgumentException e) {
                return Bukkit.createBlockData("stone");
            }
        }
        if (type == ItemStack.class) {
            String item = args.text(ctx, target, "item");
            try {
                return CataMines.getInstance().getItemLibrary().create(item != null ? item : "stone");
            } catch (IllegalArgumentException e) {
                return new ItemStack(Material.STONE);
            }
        }
        if (type == Float.class)
            return 0f;
        if (type == Integer.class)
            return 0;
        return null;
    }

    /** {@code #ff8800} or {@code ff8800}. */
    private static @Nullable Color color(@Nullable String value) {
        if (value == null)
            return null;
        String hex = value.trim().startsWith("#") ? value.trim().substring(1) : value.trim();
        if (!hex.matches("[0-9a-fA-F]{6}"))
            return null;
        return Color.fromRGB(Integer.parseInt(hex, 16));
    }

    private static boolean placeholder(String value) {
        return value.contains("<") || value.contains("%");
    }

    private static void requireBoolean(Args args, String name) {
        String value = args.raw(name);
        if (value != null && !value.equalsIgnoreCase("true") && !value.equalsIgnoreCase("false"))
            throw new IllegalArgumentException("'" + name + "' must be true or false");
    }
}
