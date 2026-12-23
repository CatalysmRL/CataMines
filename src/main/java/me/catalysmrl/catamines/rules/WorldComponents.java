package me.catalysmrl.catamines.rules;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.api.ResetCause;
import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.model.yaml.Ticks;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.reset.GlowingBlocks;
import me.catalysmrl.catamines.rules.mythic.MythicMobs;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Keyed;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Components about the world and the mine: {@code setblock}, {@code reset}, {@code firework}, {@code summon},
 * {@code explosion}; conditions on the place, the time, the mine and the block; targeters for more players and
 * shapes of places.
 */
public final class WorldComponents {

    private static final String[] AMOUNT = { "amount", "a" };

    private static final String[] RADIUS = { "r", "radius" };
    /** Highest MythicMobs mob level {@code summon} takes. */
    private static final int MAX_LEVEL = 10_000;
    private static final String[] REGION = { "region", "r" };
    private static final int MAX_PLACES = 200;
    /** {@code @blocksNear}: how far it looks (a ball of radius 16 is about 17,000 blocks). */
    private static final int MAX_BLOCKS_RADIUS = 16;

    /** Blocks {@code setblock} changed for a while, with what to put back. Main thread only. */
    private static final Map<Block, Temporary> TEMPORARY = new LinkedHashMap<>();

    /** What {@code setblock} placed, and what goes back once its time is up. */
    private record Temporary(BlockData placed, BlockData back) {
    }
    /** Mines a {@code reset} action asked for this tick, so many targets reset it once. */
    private static final Set<String> RESETTING = new HashSet<>();
    private static @Nullable NamespacedKey fireworkKey;

    private WorldComponents() {
    }

    static void register(RuleRegistry registry) {
        registerActions(registry);
        registerConditions(registry);
        registerTargeters(registry);
        AreaBreaking.register(registry);
    }

    /** A block {@code setblock} put into the mine glows if it should (its entry or block-settings say so). */
    private static void glowPlaced(RuleContext ctx, Block block) {
        GlowingBlocks glowing = CataMines.getInstance().getGlowingBlocks();
        if (glowing != null && ctx.compiled().contains(block.getLocation()))
            glowing.placed(ctx.mine().name(), block);
    }

    /** Puts back the blocks {@code setblock} changed for a while. Called when the plugin stops. */
    public static void restoreBlocks() {
        TEMPORARY.forEach((block, temporary) -> {
            if (block.getBlockData().equals(temporary.placed()))
                block.setBlockData(temporary.back());
        });
        TEMPORARY.clear();
    }

    // ---- Actions ----

    private static void registerActions(RuleRegistry registry) {
        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                Block block = where(ctx, target, args).getBlock();
                BlockData data = blockData(args.text(ctx, target, "block", "b"));
                String thenText = args.text(ctx, target, "then");
                BlockData then = thenText == null ? null
                        : thenText.trim().equalsIgnoreCase("original") ? original(ctx, block) : blockData(thenText);
                long duration = args.has("duration", "d")
                        ? Ticks.parse(args.text(ctx, target, "duration", "d")).orElse(0) : 0;
                if (data == null || (thenText != null && then == null))
                    return;
                Runnable place = () -> {
                    BlockData before = TEMPORARY.containsKey(block) ? TEMPORARY.get(block).back() : block.getBlockData();
                    block.setBlockData(data);
                    glowPlaced(ctx, block);
                    if (duration <= 0)
                        return;
                    BlockData back = then != null ? then : before;
                    Temporary temporary = new Temporary(data, back);
                    TEMPORARY.put(block, temporary);
                    Bukkit.getScheduler().runTaskLater(CataMines.getInstance(), () -> {
                        // Only if nothing else changed it since (a reset, a player, another setblock)
                        if (TEMPORARY.get(block) != temporary)
                            return; // a later setblock on the same block puts it back
                        TEMPORARY.remove(block);
                        if (block.getBlockData().equals(data)) {
                            block.setBlockData(back);
                            glowPlaced(ctx, block);
                        }
                    }, duration);
                };
                // The block being broken is replaced by air after the rules: change it once it's gone
                if (ctx.event() instanceof BlockBreakEvent event && event.getBlock().equals(block))
                    Bukkit.getScheduler().runTask(CataMines.getInstance(), place);
                else
                    place.run();
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("block", "b", "duration", "d", "then", "at"));
                args.require("block", "b");
                requireBlock(args.raw("block", "b"));
                String then = args.raw("then");
                if (then == null || !then.trim().equalsIgnoreCase("original"))
                    requireBlock(then);
                PlayerComponents.requireTime(args, "duration", "d");
                if (args.has("then") && !args.has("duration", "d"))
                    throw new IllegalArgumentException("'then' needs a 'duration'");
                requireAt(args);
            }
        }, "setblock");

        // A glowing outline on the block, seen through walls: until it's broken or the mine resets, or for a while.
        // for=trigger: only the player who caused it sees it; for=mine / everyone: instead of the mine's glow-in-mine
        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                GlowingBlocks glowing = CataMines.getInstance().getGlowingBlocks();
                if (glowing == null)
                    return;
                String colorText = args.text(ctx, target, "color", "c");
                Color color = colorText == null ? Color.WHITE
                        : GlowingBlocks.color(colorText.trim());
                if (color == null)
                    return;
                long ticks = args.has("duration", "d")
                        ? Ticks.parse(args.text(ctx, target, "duration", "d")).orElse(0) : Long.MAX_VALUE;
                if (ticks <= 0)
                    return;
                String viewers = args.raw("for");
                Player only = null;
                if ("trigger".equalsIgnoreCase(viewers)) {
                    only = ctx.player();
                    if (only == null)
                        return; // nobody to show it to
                }
                Double range = args.has("range") ? args.number(ctx, target, 0, "range") : null;
                glowing.glow(ctx.mine(), ctx.compiled(), where(ctx, target, args).getBlock(), color, ticks, only,
                        range == null || range <= 0 ? null : Math.min(range, 256),
                        viewers == null || only != null ? null : viewers.equalsIgnoreCase("mine"));
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("color", "c", "duration", "d", "for", "range", "at"));
                String color = args.raw("color", "c");
                if (color != null && !color.contains("<")
                        && GlowingBlocks.color(color.trim()) == null)
                    throw new IllegalArgumentException("'color' must be a color like gold or aqua, or #rrggbb");
                PlayerComponents.requireTime(args, "duration", "d");
                String only = args.raw("for");
                if (only != null
                        && !Set.of("trigger", "everyone", "mine").contains(only.toLowerCase(Locale.ROOT)))
                    throw new IllegalArgumentException("'for' must be everyone, mine (players in the mine) or trigger "
                            + "(only the player who caused it)");
                args.requireNumber(1, 256, "range");
                requireAt(args);
            }
        }, "glow");

        registry.registerAction(new RuleComponents.Action() {
            private boolean warned;

            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                String name = args.text(ctx, target, "mine", "m");
                Mine mine = name == null ? ctx.mine()
                        : CataMines.getInstance().getMineRegistry().get(name.trim()).orElse(null);
                if (mine == null)
                    return;
                if (mine == ctx.mine() && ctx.trigger().equals(RuleDispatcher.RESET)) {
                    if (!warned) {
                        warned = true;
                        CataMines.getInstance().getLogger().warning("reset: an on-reset rule of " + mine.name()
                                + " tried to reset the mine again; skipped so it doesn't reset forever");
                    }
                    return;
                }
                String variant = args.text(ctx, target, "variant", "v");
                String forced = variant == null || variant.isBlank() ? null : variant.trim();
                if (!RESETTING.add(mine.name()))
                    return;
                // Next tick: never while a break or the trigger is still being handled
                Bukkit.getScheduler().runTask(CataMines.getInstance(), () -> {
                    RESETTING.remove(mine.name());
                    CataMines.getInstance().getResetter().reset(mine, ResetCause.RULE, forced).exceptionally(e -> null);
                });
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("mine", "m", "variant", "v"));
                String mine = args.raw("mine", "m");
                if (mine != null && !PlayerComponents.placeholder(mine) && !mine.trim().matches("[A-Za-z0-9_-]+"))
                    throw new IllegalArgumentException("'" + mine + "' isn't a mine name");
            }
        }, "reset", "resetmine");

        registry.registerAction(new RuleComponents.Action() {
            /** Mines and variants already warned about, so a rule on every break doesn't fill the log. */
            private final Set<String> warned = new HashSet<>();

            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                String name = args.text(ctx, target, "mine", "m");
                Mine mine = name == null ? ctx.mine()
                        : CataMines.getInstance().getMineRegistry().get(name.trim()).orElse(null);
                String variant = args.text(ctx, target, "variant", "v").trim();
                if (mine == null)
                    return;
                if (!mine.definition().variants().containsKey(variant)) {
                    if (warned.size() < 100 && warned.add(mine.name() + ":" + variant))
                        CataMines.getInstance().getLogger().warning("nextvariant: mine " + mine.name()
                                + " has no variant '" + variant + "'");
                    return;
                }
                if (mine.state().forceNextVariant(mine.definition(), variant, ThreadLocalRandom.current()))
                    CataMines.getInstance().getMineRegistry().saveState(mine);
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("mine", "m", "variant", "v"));
                args.require("variant", "v");
                String mine = args.raw("mine", "m");
                if (mine != null && !PlayerComponents.placeholder(mine) && !mine.trim().matches("[A-Za-z0-9_-]+"))
                    throw new IllegalArgumentException("'" + mine + "' isn't a mine name");
            }
        }, "nextvariant", "setnextvariant");

        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                Location at = target.player() != null ? target.player().getLocation() : target.location();
                FireworkEffect effect = FireworkEffect.builder()
                        .with(fireworkType(args.text(ctx, target, "type", "t")))
                        .withColor(colors(args.text(ctx, target, "colors", "color", "c"), Color.WHITE))
                        .withFade(colors(args.text(ctx, target, "fade"), null))
                        .flicker(PlayerComponents.isTrue(args.raw("flicker")))
                        .trail(PlayerComponents.isTrue(args.raw("trail")))
                        .build();
                int power = (int) Math.clamp(args.number(ctx, target, 0, "power", "p"), 0, 3);
                boolean harmless = !PlayerComponents.isTrue(args.raw("damage"));
                Firework firework = at.getWorld().spawn(at, Firework.class, f -> {
                    FireworkMeta meta = f.getFireworkMeta();
                    meta.addEffect(effect);
                    meta.setPower(power);
                    f.setFireworkMeta(meta);
                    if (harmless)
                        f.getPersistentDataContainer().set(fireworkKey(), PersistentDataType.BYTE, (byte) 1);
                });
                if (power == 0) // burst right there
                    Bukkit.getScheduler().runTask(CataMines.getInstance(), firework::detonate);
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("type", "t", "colors", "color", "c", "fade", "flicker", "trail", "power", "p",
                        "damage"));
                String type = args.raw("type", "t");
                if (type != null && !PlayerComponents.placeholder(type) && Arrays.stream(FireworkEffect.Type.values())
                        .noneMatch(t -> t.name().equalsIgnoreCase(type)))
                    throw new IllegalArgumentException("'type' must be ball, ball_large, star, burst or creeper");
                for (String key : new String[] { "colors", "color", "c", "fade" }) {
                    String value = args.raw(key);
                    if (value != null)
                        PlayerComponents.eachOf(value, c -> color(c) != null, "isn't a color like #ff8800");
                }
                args.requireNumber(0, 3, "power", "p");
                PlayerComponents.requireBoolean(args, "flicker");
                PlayerComponents.requireBoolean(args, "trail");
                PlayerComponents.requireBoolean(args, "damage");
            }
        }, "firework");

        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                String mob = args.text(ctx, target, "mob", "type", "t");
                String mythic = MythicMobs.mobName(mob);
                EntityType type = mythic != null ? null : entityType(mob);
                if (mythic == null && (type == null || !type.isSpawnable()))
                    return;
                Location at = where(ctx, target, args);
                int amount = (int) Math.clamp(args.number(ctx, target, 1, AMOUNT), 1, 50);
                int level = (int) Math.clamp(args.number(ctx, target, 1, "level", "l"), 1, MAX_LEVEL);
                String name = args.raw("name", "n") == null ? null : args.message(ctx, target, "name", "n");
                String id = args.text(ctx, target, "id");
                String despawn = args.text(ctx, target, "despawn");
                long ticks = despawn == null || MineMobs.isReset(despawn) ? 0 : Ticks.parse(despawn).orElse(0);
                if (despawn != null && !MineMobs.isReset(despawn) && ticks <= 0)
                    despawn = null;
                for (int i = 0; i < amount; i++) {
                    Entity entity = mythic != null ? MythicMobs.spawn(mythic, at, level)
                            : at.getWorld().spawnEntity(at, type);
                    if (entity == null)
                        return; // MythicMobs is gone or no longer has that mob
                    if (name != null) {
                        entity.customName(Lang.get().parseResolved(name, target.player()));
                        entity.setCustomNameVisible(true);
                    }
                    CataMines.getInstance().getMineMobs().summoned(entity, ctx.mine(), id, despawn, ticks);
                }
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("mob", "type", "t", "amount", "a", "name", "n", "at", "level", "l", "id",
                        "despawn"));
                String id = args.raw("id");
                if (id != null && !PlayerComponents.placeholder(id) && !id.matches("[A-Za-z0-9_-]+"))
                    throw new IllegalArgumentException("'id' may only use letters, numbers, _ and -, got '" + id + "'");
                String despawn = args.raw("despawn");
                if (despawn != null && !PlayerComponents.placeholder(despawn) && !MineMobs.isReset(despawn)
                        && Ticks.parse(despawn).orElse(0) <= 0)
                    throw new IllegalArgumentException("'despawn' must be reset or a time, like 30s or 5m");
                args.require("mob", "type", "t");
                args.requireNumber(1, 50, AMOUNT);
                args.requireNumber(1, MAX_LEVEL, "level", "l");
                requireAt(args);
                String mob = args.raw("mob", "type", "t");
                String mythic = MythicMobs.mobName(mob);
                if (mythic == null && args.has("level", "l"))
                    throw new IllegalArgumentException("'level' only works for MythicMobs mobs, like mob=mythic:Name");
                if (PlayerComponents.placeholder(mob))
                    return;
                if (mythic != null) {
                    MythicMobs.requireMob(mythic);
                    return;
                }
                EntityType type = entityType(mob);
                if (type == null || !type.isSpawnable())
                    throw new IllegalArgumentException("'" + mob + "' isn't a mob that can be spawned, like zombie");
            }
        }, "summon", "spawn");

        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                String skill = args.text(ctx, target, "skill", "s");
                // MythicMobs skills need an entity to cast them: the target player, or the player who caused it
                Player caster = target.player() != null ? target.player() : ctx.player();
                if (skill == null || caster == null)
                    return;
                Location at = where(ctx, target, args);
                float power = (float) Math.clamp(args.number(ctx, target, 1, "power", "p"), 0, 1000);
                List<Entity> entities = target.player() != null ? List.of(target.player()) : List.of();
                MythicMobs.cast(caster, skill, ctx.player(), at, entities, List.of(at), power);
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("skill", "s", "power", "p", "at"));
                args.require("skill", "s");
                args.requireNumber(0, 1000, "power", "p");
                requireAt(args);
                String skill = args.raw("skill", "s");
                if (PlayerComponents.placeholder(skill))
                    MythicMobs.requireEnabled();
                else
                    MythicMobs.requireSkill(skill);
            }
        }, "mythicskill", "mmskill");


        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                Location at = target.player() != null ? EffectComponents.origin(ctx) : target.location();
                float power = (float) Math.clamp(args.number(ctx, target, 2, "power", "p"), 0.5, 8);
                if (PlayerComponents.isTrue(args.raw("damage"))) {
                    // Hurts and knocks back, but never breaks blocks or sets fire
                    at.getWorld().createExplosion(at, power, false, false);
                    return;
                }
                at.getWorld().spawnParticle(power >= 4 ? Particle.EXPLOSION_EMITTER : Particle.EXPLOSION, at, 1);
                at.getWorld().playSound(at, "entity.generic.explode", 4, 0.8f + (float) Math.random() * 0.3f);
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("power", "p", "damage"));
                args.requireNumber(0.5, 8, "power", "p");
                PlayerComponents.requireBoolean(args, "damage");
            }
        }, "explosion", "explode");
    }

    /** Where an action for places happens: at the place, or for players at the origin ({@code at=player}: them). */
    static Location where(RuleContext ctx, RuleContext.Target target, Args args) {
        if (target.player() == null)
            return target.location();
        return "player".equalsIgnoreCase(args.raw("at")) ? target.player().getLocation()
                : EffectComponents.origin(ctx);
    }

    /**
     * {@code then=original}: the block that was broken (with its states), or what is there now for other triggers.
     * After a delay the break is over: then the broken block's type.
     */
    private static @Nullable BlockData original(RuleContext ctx, Block block) {
        if (ctx.event() instanceof BlockBreakEvent event && event.getBlock().equals(block))
            return block.getBlockData();
        Location broken = ctx.location();
        if (ctx.blockType() != null && broken.getBlock().equals(block))
            return blockData(ctx.blockType());
        return block.getBlockData();
    }

    static void requireAt(Args args) {
        String at = args.raw("at");
        if (at != null && !at.equalsIgnoreCase("origin") && !at.equalsIgnoreCase("player"))
            throw new IllegalArgumentException("'at' must be origin or player, not '" + at + "'");
    }

    private static @Nullable BlockData blockData(@Nullable String block) {
        if (block == null)
            return null;
        try {
            BlockData data = Bukkit.createBlockData(block.trim().toLowerCase(Locale.ROOT));
            return data.getMaterial().isBlock() ? data : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static void requireBlock(@Nullable String block) {
        if (block != null && !PlayerComponents.placeholder(block) && blockData(block) == null)
            throw new IllegalArgumentException("'" + block + "' isn't a block, like bedrock or oak_log[axis=y]");
    }

    private static @Nullable EntityType entityType(@Nullable String name) {
        NamespacedKey key = name == null ? null : NamespacedKey.fromString(name.trim().toLowerCase(Locale.ROOT));
        return key == null ? null : Registry.ENTITY_TYPE.get(key);
    }

    private static FireworkEffect.Type fireworkType(@Nullable String name) {
        if (name != null)
            for (FireworkEffect.Type type : FireworkEffect.Type.values())
                if (type.name().equalsIgnoreCase(name.trim()))
                    return type;
        return FireworkEffect.Type.BALL;
    }

    /** Comma-separated colors; {@code fallback} (if any) when there are none. */
    private static List<Color> colors(@Nullable String value, @Nullable Color fallback) {
        List<Color> colors = new ArrayList<>();
        if (value != null)
            for (String part : value.split(",")) {
                Color color = color(part);
                if (color != null)
                    colors.add(color);
            }
        if (colors.isEmpty() && fallback != null)
            colors.add(fallback);
        return colors;
    }

    /** {@code #ff8800} or {@code ff8800}. */
    private static @Nullable Color color(String value) {
        String hex = value.trim().startsWith("#") ? value.trim().substring(1) : value.trim();
        return hex.matches("[0-9a-fA-F]{6}") ? Color.fromRGB(Integer.parseInt(hex, 16)) : null;
    }

    private static NamespacedKey fireworkKey() {
        if (fireworkKey == null) {
            fireworkKey = new NamespacedKey(CataMines.getInstance(), "harmless_firework");
            Bukkit.getPluginManager().registerEvents(new Listener() {
                @EventHandler(ignoreCancelled = true)
                public void onDamage(EntityDamageByEntityEvent event) {
                    if (event.getDamager() instanceof Firework firework && firework.getPersistentDataContainer()
                            .has(fireworkKey, PersistentDataType.BYTE))
                        event.setCancelled(true);
                }
            }, CataMines.getInstance());
        }
        return fireworkKey;
    }

    // ---- Conditions ----

    private static void registerConditions(RuleRegistry registry) {
        // on-kill: the killed mob. on-death: the mob that killed the player
        registry.registerCondition(new RuleComponents.Condition() {
            @Override
            public boolean test(RuleContext ctx, RuleContext.@Nullable Target target, Args args) {
                Map<String, String> about = ctx.extra();
                if (!about.containsKey("mob.type"))
                    return false;
                if (args.has("type", "t", "mob") && !PlayerComponents.anyOf(args.text(ctx, target, "type", "t", "mob"),
                        name -> {
                            String mythic = MythicMobs.mobName(name);
                            if (mythic != null)
                                return mythic.equalsIgnoreCase(about.get("mob.mythic"));
                            EntityType type = entityType(name);
                            return type != null && type.getKey().getKey().equals(about.get("mob.type"));
                        }))
                    return false;
                if (args.has("id") && !PlayerComponents.anyOf(args.text(ctx, target, "id"),
                        id -> !id.isEmpty() && id.equalsIgnoreCase(about.get("mob.id"))))
                    return false;
                return !args.has("summoned") || args.raw("summoned").equalsIgnoreCase(about.get("mob.summoned"));
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("type", "t", "mob", "id", "summoned"));
                PlayerComponents.requireBoolean(args, "summoned");
                String types = args.raw("type", "t", "mob");
                if (types != null)
                    PlayerComponents.eachOf(types, name -> MythicMobs.mobName(name) != null || entityType(name) != null,
                            "isn't a mob like zombie");
            }
        }, "mob");

        registry.registerCondition(new RuleComponents.Condition() {
            @Override
            public boolean test(RuleContext ctx, RuleContext.@Nullable Target target, Args args) {
                return ctx.trigger().equals(RuleDispatcher.DEATH) && ctx.extra().containsKey(RuleDispatcher.KILLER);
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of());
            }
        }, "pvp");

        // Blocks of these types of the mine around the target (or the trigger player)
        registry.registerCondition(new RuleComponents.Condition() {
            @Override
            public boolean test(RuleContext ctx, RuleContext.@Nullable Target target, Args args) {
                Location origin = target != null ? target.location()
                        : ctx.player() != null ? ctx.player().getLocation() : null;
                if (origin == null)
                    return false;
                List<Predicate<Material>> types = blockTypes(ctx, args);
                if (types.isEmpty())
                    return false;
                int radius = (int) Math.clamp(args.number(ctx, target, 3, RADIUS), 1, MAX_BLOCKS_RADIUS);
                int wanted = (int) Math.max(1, args.number(ctx, target, 1, AMOUNT));
                World world = origin.getWorld();
                int ox = origin.getBlockX(), oy = origin.getBlockY(), oz = origin.getBlockZ();
                int found = 0;
                for (int x = ox - radius; x <= ox + radius; x++) {
                    for (int y = oy - radius; y <= oy + radius; y++) {
                        for (int z = oz - radius; z <= oz + radius; z++) {
                            int dx = x - ox, dy = y - oy, dz = z - oz;
                            if (dx * dx + dy * dy + dz * dz > radius * radius
                                    || !world.isChunkLoaded(x >> 4, z >> 4))
                                continue;
                            Material type = world.getType(x, y, z);
                            if (type.isAir() || types.stream().noneMatch(t -> t.test(type)))
                                continue;
                            if (ctx.compiled().contains(new Location(world, x + 0.5, y + 0.5, z + 0.5))
                                    && ++found >= wanted)
                                return true;
                        }
                    }
                }
                return false;
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("b", "block", "r", "radius", "amount", "a"));
                args.require("b", "block");
                requireBlockTypes(args);
                args.requireNumber(1, MAX_BLOCKS_RADIUS, RADIUS);
                args.requireNumber(1, 10000, AMOUNT);
            }
        }, "nearblock", "nearblocks");

        registry.registerCondition(placeCondition((ctx, args, at) -> PlayerComponents.anyOf(
                args.text(ctx, null, "w", "world"), name -> name.equals(at.getWorld().getName())), args -> {
            args.allowOnly(Set.of("w", "world"));
            args.require("w", "world");
        }), "world");

        registry.registerCondition(placeCondition((ctx, args, at) -> at.getY() >= args.number(ctx, null,
                Double.NEGATIVE_INFINITY, "min") && at.getY() <= args.number(ctx, null, Double.POSITIVE_INFINITY, "max"),
                args -> {
                    args.allowOnly(Set.of("min", "max"));
                    PlayerComponents.requireMinOrMax(args, -10000, 10000);
                }), "y", "height");

        registry.registerCondition(placeCondition((ctx, args, at) -> {
            // The cast matters: Biome was an enum before 1.21.3, calling getKey() on it directly fails there
            NamespacedKey biome = ((Keyed) at.getBlock().getBiome()).getKey();
            return PlayerComponents.anyOf(args.text(ctx, null, "b", "biome"), name -> {
                NamespacedKey wanted = NamespacedKey.fromString(name.toLowerCase(Locale.ROOT));
                return biome.equals(wanted);
            });
        }, args -> {
            args.allowOnly(Set.of("b", "biome"));
            args.require("b", "biome");
            PlayerComponents.eachOf(args.raw("b", "biome"),
                    name -> NamespacedKey.fromString(name.toLowerCase(Locale.ROOT)) != null, "isn't a biome id");
        }), "biome");

        registry.registerCondition(placeCondition((ctx, args, at) -> {
            long time = at.getWorld().getTime() % 24000;
            boolean day = time < 12300 || time > 23850;
            return PlayerComponents.anyOf(args.text(ctx, null, "t", "time"), t -> t.equalsIgnoreCase(day ? "day" : "night"));
        }, args -> {
            args.allowOnly(Set.of("t", "time"));
            args.require("t", "time");
            PlayerComponents.eachOf(args.raw("t", "time"), t -> t.equalsIgnoreCase("day") || t.equalsIgnoreCase("night"),
                    "must be day or night");
        }), "daytime");

        registry.registerCondition(placeCondition((ctx, args, at) -> {
            World world = at.getWorld();
            String weather = world.isThundering() ? "thunder" : world.hasStorm() ? "rain" : "clear";
            // Thunder is rain too
            return PlayerComponents.anyOf(args.text(ctx, null, "w", "weather"), w -> w.equalsIgnoreCase(weather)
                    || (w.equalsIgnoreCase("rain") && weather.equals("thunder")));
        }, args -> {
            args.allowOnly(Set.of("w", "weather"));
            args.require("w", "weather");
            PlayerComponents.eachOf(args.raw("w", "weather"), w -> Set.of("clear", "rain", "thunder")
                    .contains(w.toLowerCase(Locale.ROOT)), "must be clear, rain or thunder");
        }), "weather");

        registry.registerCondition(new RuleComponents.Condition() {
            @Override
            public boolean test(RuleContext ctx, RuleContext.@Nullable Target target, Args args) {
                long left = ctx.mine().state().remainingBlocks();
                double percent = ctx.mine().state().remainingPercent();
                return blocksAtLeast(args.text(ctx, target, "min"), left, percent)
                        && blocksAtMost(args.text(ctx, target, "max"), left, percent);
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("min", "max"));
                if (!args.has("min") && !args.has("max"))
                    throw new IllegalArgumentException("needs 'min', 'max' or both");
                for (String key : new String[] { "min", "max" }) {
                    String value = args.raw(key);
                    if (value != null && !PlayerComponents.placeholder(value) && blocks(value) == null)
                        throw new IllegalArgumentException("'" + key + "' must be a number of blocks like 100 or a "
                                + "percent like 50%");
                }
            }
        }, "blocksleft", "remaining");

        registry.registerCondition(new RuleComponents.Condition() {
            @Override
            public boolean test(RuleContext ctx, RuleContext.@Nullable Target target, Args args) {
                // The block's variant, else every variant of the last reset
                Set<String> variants = ctx.variant() != null ? Set.of(ctx.variant())
                        : ctx.mine().currentPlan().steps().stream().map(ResetPlan.StepRef::variant).collect(Collectors.toSet());
                return PlayerComponents.anyOf(args.text(ctx, target, "v", "variant"),
                        name -> variants.stream().anyMatch(name::equalsIgnoreCase));
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("v", "variant"));
                args.require("v", "variant");
            }
        }, "variant");

        registry.registerCondition(new RuleComponents.Condition() {
            @Override
            public boolean test(RuleContext ctx, RuleContext.@Nullable Target target, Args args) {
                // The variant the next reset will fill (rolled ahead)
                List<String> next = CataMines.getInstance().getResetter().nextPlan(ctx.mine()).variants();
                return PlayerComponents.anyOf(args.text(ctx, target, "v", "variant"),
                        name -> next.stream().anyMatch(name::equalsIgnoreCase));
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("v", "variant"));
                args.require("v", "variant");
            }
        }, "nextvariant");

        registry.registerCondition(new RuleComponents.Condition() {
            @Override
            public boolean test(RuleContext ctx, RuleContext.@Nullable Target target, Args args) {
                Location at = ctx.eventBlock() != null ? ctx.eventBlock().getLocation() : place(ctx, target);
                return PlayerComponents.anyOf(args.text(ctx, target, REGION), name -> {
                    CompiledMine.CompiledRegion region = ctx.compiled().regions().get(name);
                    return region != null && region.contains(at);
                });
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of(REGION));
                args.require(REGION);
            }
        }, "inregion");

        registry.registerCondition(new RuleComponents.Condition() {
            @Override
            public boolean test(RuleContext ctx, RuleContext.@Nullable Target target, Args args) {
                Material type = ctx.blockType() == null ? null : Material.matchMaterial(ctx.blockType());
                return type != null && PlayerComponents.anyOf(args.text(ctx, target, "b", "block"),
                        name -> {
                            Predicate<Material> matcher = blockMatcher(name);
                            return matcher != null && matcher.test(type);
                        });
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("b", "block"));
                args.require("b", "block");
                PlayerComponents.eachOf(args.raw("b", "block"), name -> blockMatcher(name) != null,
                        "isn't a block like diamond_ore or a block tag like #minecraft:diamond_ores");
            }
        }, "blocktype", "block");

        // The tool in hand is one that makes the broken block drop (vanilla rules: no stone pickaxe for diamond ore)
        registry.registerCondition(new RuleComponents.Condition() {
            @Override
            public boolean test(RuleContext ctx, RuleContext.@Nullable Target target, Args args) {
                Player player = PlayerComponents.player(ctx, target);
                Block block = ctx.eventBlock();
                if (player == null || block == null)
                    return false;
                return block.isPreferredTool(player.getInventory().getItemInMainHand());
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of());
            }
        }, "correcttool", "propertool");

        // on-interact: which button the player clicked with
        registry.registerCondition(new RuleComponents.Condition() {
            @Override
            public boolean test(RuleContext ctx, RuleContext.@Nullable Target target, Args args) {
                if (!(ctx.event() instanceof PlayerInteractEvent event))
                    return false;
                String click = event.getAction().isLeftClick() ? "left" : "right";
                return PlayerComponents.anyOf(args.text(ctx, target, "c", "click"), click::equalsIgnoreCase);
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("c", "click"));
                args.require("c", "click");
                PlayerComponents.eachOf(args.raw("c", "click"),
                        c -> c.equalsIgnoreCase("left") || c.equalsIgnoreCase("right"), "must be left or right");
            }
        }, "click");
    }

    @FunctionalInterface
    private interface PlaceTest {
        boolean test(RuleContext ctx, Args args, Location at);
    }

    /** A condition about where the target is (a player's feet or a place), else where it happened. */
    private static RuleComponents.Condition placeCondition(PlaceTest test, Consumer<Args> validate) {
        return new RuleComponents.Condition() {
            @Override
            public boolean test(RuleContext ctx, RuleContext.@Nullable Target target, Args args) {
                Location at = place(ctx, target);
                return at.getWorld() != null && test.test(ctx, args, at);
            }

            @Override
            public void validate(Args args) {
                validate.accept(args);
            }
        };
    }

    private static Location place(RuleContext ctx, RuleContext.@Nullable Target target) {
        if (target != null)
            return target.player() != null ? target.player().getLocation() : target.location();
        return ctx.player() != null ? ctx.player().getLocation() : ctx.location();
    }

    /** {@code 100} or {@code 50%} as {number, isPercent (1 or 0)}; null if neither. */
    private static double @Nullable [] blocks(@Nullable String value) {
        if (value == null)
            return null;
        String s = value.trim();
        boolean percent = s.endsWith("%");
        try {
            double number = Double.parseDouble(percent ? s.substring(0, s.length() - 1).trim() : s);
            return number < 0 ? null : new double[] { number, percent ? 1 : 0 };
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean blocksAtLeast(@Nullable String min, long left, double percent) {
        double[] parsed = blocks(min);
        return parsed == null || (parsed[1] == 1 ? percent >= parsed[0] : left >= parsed[0]);
    }

    private static boolean blocksAtMost(@Nullable String max, long left, double percent) {
        double[] parsed = blocks(max);
        return parsed == null || (parsed[1] == 1 ? percent <= parsed[0] : left <= parsed[0]);
    }

    /** {@code diamond_ore} or a block tag {@code #minecraft:diamond_ores}. */
    static @Nullable Predicate<Material> blockMatcher(String name) {
        String lower = name.trim().toLowerCase(Locale.ROOT);
        if (lower.startsWith("#")) {
            NamespacedKey key = NamespacedKey.fromString(lower.substring(1));
            Tag<Material> tag = key == null ? null : Bukkit.getTag(Tag.REGISTRY_BLOCKS, key, Material.class);
            return tag == null ? null : tag::isTagged;
        }
        Material material = Material.matchMaterial(lower);
        return material == null || !material.isBlock() ? null : material::equals;
    }

    /** The block types of {@code b}, as matchers; empty if none of them is a block. */
    private static List<Predicate<Material>> blockTypes(RuleContext ctx, Args args) {
        return blockTypes(args.text(ctx, null, "b", "block"));
    }

    /** Comma-separated block types and tags, as matchers; empty if none of them is a block. */
    static List<Predicate<Material>> blockTypes(@Nullable String names) {
        List<Predicate<Material>> types = new ArrayList<>();
        PlayerComponents.anyOf(names, name -> {
            Predicate<Material> matcher = blockMatcher(name);
            if (matcher != null)
                types.add(matcher);
            return false;
        });
        return types;
    }

    private static void requireBlockTypes(Args args) {
        PlayerComponents.eachOf(args.raw("b", "block"), name -> blockMatcher(name) != null,
                "isn't a block like diamond_ore or a block tag like #minecraft:diamond_ores");
    }

    // ---- Targeters ----

    private static void registerTargeters(RuleRegistry registry) {
        registry.registerTargeter(players((ctx, args) -> List.copyOf(Bukkit.getOnlinePlayers())),
                "server", "everyone", "all");

        // Blocks of these types in the mine around the origin, nearest first: an ore scanner with glow
        registry.registerTargeter(new RuleComponents.Targeter() {
            @Override
            public List<RuleContext.Target> targets(RuleContext ctx, Args args) {
                List<Predicate<Material>> types = blockTypes(ctx, args);
                if (types.isEmpty())
                    return List.of();
                int radius = (int) Math.clamp(args.number(ctx, null, 5, RADIUS), 1, MAX_BLOCKS_RADIUS);
                int amount = (int) Math.clamp(args.number(ctx, null, MAX_PLACES, AMOUNT), 1, MAX_PLACES);
                Location origin = EffectComponents.origin(ctx);
                World world = origin.getWorld();
                List<Location> found = new ArrayList<>();
                int ox = origin.getBlockX(), oy = origin.getBlockY(), oz = origin.getBlockZ();
                for (int x = ox - radius; x <= ox + radius; x++) {
                    for (int y = oy - radius; y <= oy + radius; y++) {
                        for (int z = oz - radius; z <= oz + radius; z++) {
                            int dx = x - ox, dy = y - oy, dz = z - oz;
                            if (dx * dx + dy * dy + dz * dz > radius * radius
                                    || !world.isChunkLoaded(x >> 4, z >> 4))
                                continue;
                            Material type = world.getType(x, y, z);
                            if (type.isAir() || types.stream().noneMatch(t -> t.test(type)))
                                continue;
                            Location at = new Location(world, x + 0.5, y + 0.5, z + 0.5);
                            if (ctx.compiled().contains(at))
                                found.add(at);
                        }
                    }
                }
                found.sort(Comparator.comparingDouble(at -> at.distanceSquared(origin)));
                return found.stream().limit(amount).map(WorldComponents::place).toList();
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("b", "block", "r", "radius", "amount", "a"));
                args.require("b", "block");
                requireBlockTypes(args);
                args.requireNumber(1, MAX_BLOCKS_RADIUS, RADIUS);
                args.requireNumber(1, MAX_PLACES, AMOUNT);
            }
        }, "blocksnear", "bnear");

        // The vein the block at the origin belongs to, nearest first
        registry.registerTargeter(new RuleComponents.Targeter() {
            @Override
            public List<RuleContext.Target> targets(RuleContext ctx, Args args) {
                int amount = (int) Math.clamp(args.number(ctx, null, Veins.DEFAULT_MAX, AMOUNT), 1, MAX_PLACES);
                return Veins.find(ctx, EffectComponents.origin(ctx).getBlock(),
                                args.has("b", "block") ? blockTypes(ctx, args) : null, Veins.corners(args), amount,
                                block -> true).stream()
                        .map(block -> place(block.getLocation().add(0.5, 0.5, 0.5))).toList();
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("b", "block", "amount", "a", "corners"));
                if (args.has("b", "block"))
                    requireBlockTypes(args);
                args.requireNumber(1, MAX_PLACES, AMOUNT);
                PlayerComponents.requireBoolean(args, "corners");
            }
        }, "vein");

        // Blocks of these types anywhere in the mine, in random order: with rule{r=...} each one runs a rule
        // from where it is, like an infection spreading from every infected block
        registry.registerTargeter(new RuleComponents.Targeter() {
            @Override
            public List<RuleContext.Target> targets(RuleContext ctx, Args args) {
                List<Predicate<Material>> types = blockTypes(ctx, args);
                if (types.isEmpty())
                    return List.of();
                int amount = (int) Math.clamp(args.number(ctx, null, MAX_PLACES, AMOUNT), 1, MAX_PLACES);
                String only = args.text(ctx, null, REGION);
                Collection<CompiledMine.CompiledRegion> regions = ctx.compiled().regions().values();
                Set<BlockVector3> seen = regions.size() > 1 ? new HashSet<>() : null;
                List<Location> found = new ArrayList<>();
                for (CompiledMine.CompiledRegion region : regions) {
                    if (only != null && !PlayerComponents.anyOf(only, region.name()::equalsIgnoreCase))
                        continue;
                    World world = BukkitAdapter.adapt(region.world());
                    for (BlockVector3 point : region.region()) {
                        if (!world.isChunkLoaded(point.x() >> 4, point.z() >> 4)
                                || (seen != null && !seen.add(point)))
                            continue;
                        Material type = world.getType(point.x(), point.y(), point.z());
                        if (!type.isAir() && types.stream().anyMatch(t -> t.test(type)))
                            found.add(new Location(world, point.x() + 0.5, point.y() + 0.5, point.z() + 0.5));
                    }
                }
                Collections.shuffle(found);
                return found.stream().limit(amount).map(WorldComponents::place).toList();
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("b", "block", "amount", "a", "region", "r"));
                args.require("b", "block");
                requireBlockTypes(args);
                args.requireNumber(1, MAX_PLACES, AMOUNT);
            }
        }, "blocksinmine", "binmine");

        // The blocks touching the origin (its 6 sides, or all 26 with corners=true) in the mine, in random order
        registry.registerTargeter(new RuleComponents.Targeter() {
            @Override
            public List<RuleContext.Target> targets(RuleContext ctx, Args args) {
                boolean filtered = args.has("b", "block");
                List<Predicate<Material>> types = filtered ? blockTypes(ctx, args) : List.of();
                if (filtered && types.isEmpty())
                    return List.of();
                boolean air = "true".equalsIgnoreCase(args.raw("air"));
                boolean corners = "true".equalsIgnoreCase(args.raw("corners"));
                int amount = (int) Math.clamp(args.number(ctx, null, corners ? 26 : 6, AMOUNT), 1, 26);
                Block origin = EffectComponents.origin(ctx).getBlock();
                List<Location> found = new ArrayList<>();
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            int touching = Math.abs(dx) + Math.abs(dy) + Math.abs(dz);
                            if (touching == 0 || (!corners && touching > 1))
                                continue;
                            Block block = origin.getRelative(dx, dy, dz);
                            if (!block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4))
                                continue;
                            Material type = block.getType();
                            boolean wanted = filtered ? types.stream().anyMatch(t -> t.test(type))
                                    : air == type.isAir();
                            Location at = block.getLocation().add(0.5, 0.5, 0.5);
                            if (wanted && ctx.compiled().contains(at))
                                found.add(at);
                        }
                    }
                }
                Collections.shuffle(found);
                return found.stream().limit(amount).map(WorldComponents::place).toList();
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("b", "block", "amount", "a", "air", "corners"));
                if (args.has("b", "block"))
                    requireBlockTypes(args);
                if (args.has("b", "block") && args.has("air"))
                    throw new IllegalArgumentException("use either 'b' or 'air'");
                args.requireNumber(1, 26, AMOUNT);
                PlayerComponents.requireBoolean(args, "air");
                PlayerComponents.requireBoolean(args, "corners");
            }
        }, "adjacent", "touching");

        registry.registerTargeter(players((ctx, args) -> EffectComponents.origin(ctx).getWorld().getPlayers()),
                "world");

        registry.registerTargeter(new RuleComponents.Targeter() {
            @Override
            public List<RuleContext.Target> targets(RuleContext ctx, Args args) {
                Location origin = EffectComponents.origin(ctx);
                double radius = args.number(ctx, null, 100, RADIUS);
                Player nearest = null;
                double best = radius * radius;
                for (Player player : origin.getWorld().getPlayers()) {
                    double distance = player.getLocation().distanceSquared(origin);
                    if (distance <= best && !player.isDead()) {
                        best = distance;
                        nearest = player;
                    }
                }
                return nearest == null ? List.of() : List.of(new RuleContext.Target(nearest, nearest.getLocation()));
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of(RADIUS));
                args.requireNumber(0, 10000, RADIUS);
            }
        }, "nearestplayer", "nearest");

        registry.registerTargeter(new RuleComponents.Targeter() {
            @Override
            public List<RuleContext.Target> targets(RuleContext ctx, Args args) {
                String from = args.raw("from");
                double distance = args.number(ctx, null, 10, "d", "distance");
                List<Player> pool = new ArrayList<>();
                for (Player player : Bukkit.getOnlinePlayers()) {
                    boolean in = switch (from == null ? "near" : from.toLowerCase(Locale.ROOT)) {
                        case "mine" -> ctx.compiled().contains(player.getLocation());
                        case "world" -> player.getWorld().equals(EffectComponents.origin(ctx).getWorld());
                        case "server" -> true;
                        default -> ctx.compiled().isNear(player.getLocation(), distance);
                    };
                    if (in)
                        pool.add(player);
                }
                Collections.shuffle(pool);
                int amount = (int) Math.max(1, args.number(ctx, null, 1, AMOUNT));
                return pool.subList(0, Math.min(amount, pool.size())).stream()
                        .map(p -> new RuleContext.Target(p, p.getLocation())).toList();
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("from", "amount", "a", "d", "distance"));
                args.requireNumber(1, 1000, AMOUNT);
                args.requireNumber(0, 1000, "d", "distance");
                String from = args.raw("from");
                if (from != null && !Set.of("mine", "near", "world", "server").contains(from.toLowerCase(Locale.ROOT)))
                    throw new IllegalArgumentException("'from' must be mine, near, world or server");
            }
        }, "randomplayer", "rp");

        registry.registerTargeter(new RuleComponents.Targeter() {
            @Override
            public List<RuleContext.Target> targets(RuleContext ctx, Args args) {
                List<RuleContext.Target> targets = new ArrayList<>();
                for (Player player : Bukkit.getOnlinePlayers()) {
                    if (PlayerComponents.anyOf(args.text(ctx, null, REGION), name -> {
                        CompiledMine.CompiledRegion region = ctx.compiled().regions().get(name);
                        return region != null && region.contains(player.getLocation());
                    }))
                        targets.add(new RuleContext.Target(player, player.getLocation()));
                }
                return targets;
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of(REGION));
                args.require(REGION);
            }
        }, "playersinregion", "pinr");

        registry.registerTargeter(new RuleComponents.Targeter() {
            @Override
            public List<RuleContext.Target> targets(RuleContext ctx, Args args) {
                List<RuleContext.Target> targets = new ArrayList<>();
                for (String name : args.text(ctx, null, REGION).split(",")) {
                    CompiledMine.CompiledRegion region = ctx.compiled().regions().get(name.trim());
                    if (region == null)
                        continue;
                    BlockVector3 min = region.region().getMinimumPoint();
                    BlockVector3 max = region.region().getMaximumPoint();
                    targets.add(place(new Location(BukkitAdapter.adapt(region.world()), (min.x() + max.x() + 1) / 2.0,
                            (min.y() + max.y() + 1) / 2.0, (min.z() + max.z() + 1) / 2.0)));
                }
                return targets;
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of(REGION));
                args.require(REGION);
            }
        }, "regioncenter");

        // Evenly over the surface of a sphere (a Fibonacci sphere)
        registry.registerTargeter(shape((ctx, args, origin, amount) -> {
            double radius = args.number(ctx, null, 2, RADIUS);
            List<RuleContext.Target> targets = new ArrayList<>();
            double golden = Math.PI * (3 - Math.sqrt(5));
            for (int i = 0; i < amount; i++) {
                double y = amount == 1 ? 0 : 1 - 2.0 * i / (amount - 1);
                double ring = Math.sqrt(1 - y * y);
                double angle = golden * i;
                targets.add(place(origin.clone().add(Math.cos(angle) * ring * radius, y * radius,
                        Math.sin(angle) * ring * radius)));
            }
            return targets;
        }, 40, "r", "radius"), "sphere");

        // From the origin to the trigger player (their eyes), or to the mine's middle without one
        registry.registerTargeter(shape((ctx, args, origin, amount) -> {
            Location end = "center".equalsIgnoreCase(args.raw("to")) || ctx.player() == null
                    ? RuleDispatcher.center(ctx.compiled(), ctx.mine().currentPlan())
                    : ctx.player().getEyeLocation();
            if (!end.getWorld().equals(origin.getWorld()))
                return List.of();
            Vector step = end.toVector().subtract(origin.toVector()).multiply(amount == 1 ? 0 : 1.0 / (amount - 1));
            List<RuleContext.Target> targets = new ArrayList<>();
            for (int i = 0; i < amount; i++)
                targets.add(place(origin.clone().add(step.clone().multiply(i))));
            return targets;
        }, 20, "to"), "line");

        // Up around the origin like a spring
        registry.registerTargeter(shape((ctx, args, origin, amount) -> {
            double radius = args.number(ctx, null, 1, RADIUS);
            double height = args.number(ctx, null, 2, "height", "h");
            double turns = args.number(ctx, null, 2, "turns");
            List<RuleContext.Target> targets = new ArrayList<>();
            for (int i = 0; i < amount; i++) {
                double part = amount == 1 ? 0 : (double) i / (amount - 1);
                double angle = 2 * Math.PI * turns * part;
                targets.add(place(origin.clone().add(Math.cos(angle) * radius, height * part,
                        Math.sin(angle) * radius)));
            }
            return targets;
        }, 40, "r", "radius", "height", "h", "turns"), "spiral", "helix");
    }

    private static RuleContext.Target place(Location location) {
        return new RuleContext.Target(null, location);
    }

    @FunctionalInterface
    private interface PlayerList {
        Collection<? extends Player> players(RuleContext ctx, Args args);
    }

    private static RuleComponents.Targeter players(PlayerList list) {
        return new RuleComponents.Targeter() {
            @Override
            public List<RuleContext.Target> targets(RuleContext ctx, Args args) {
                return list.players(ctx, args).stream().map(p -> new RuleContext.Target(p, p.getLocation())).toList();
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of());
            }
        };
    }

    @FunctionalInterface
    private interface Shape {
        List<RuleContext.Target> places(RuleContext ctx, Args args, Location origin, int amount);
    }

    /** Places in a shape around the origin; {@code amount} of them (at most 200), and the shape's own arguments. */
    private static RuleComponents.Targeter shape(Shape shape, int defaultAmount, String... extra) {
        Set<String> allowed = new HashSet<>(List.of(extra));
        allowed.addAll(List.of(AMOUNT));
        return new RuleComponents.Targeter() {
            @Override
            public List<RuleContext.Target> targets(RuleContext ctx, Args args) {
                int amount = Math.clamp(Math.round(args.number(ctx, null, defaultAmount, AMOUNT)), 1, MAX_PLACES);
                return shape.places(ctx, args, EffectComponents.origin(ctx), amount);
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(allowed);
                args.requireNumber(1, MAX_PLACES, AMOUNT);
                args.requireNumber(0, 100, RADIUS);
                args.requireNumber(0, 100, "height", "h");
                args.requireNumber(0, 50, "turns");
                String to = args.raw("to");
                if (to != null && !to.equalsIgnoreCase("trigger") && !to.equalsIgnoreCase("center"))
                    throw new IllegalArgumentException("'to' must be trigger or center");
            }
        };
    }
}
