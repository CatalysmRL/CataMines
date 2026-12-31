package me.catalysmrl.catamines.reset;

import me.catalysmrl.catamines.api.event.CataMineBlockBreakEvent;
import me.catalysmrl.catamines.api.event.CataMineDropEvent;
import me.catalysmrl.catamines.api.ResetCause;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.api.event.CataMineBlocksLeftChangeEvent;
import me.catalysmrl.catamines.apiimpl.MineView;
import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.model.BlocksLeft;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.Xp;
import me.catalysmrl.catamines.engine.rules.Expression;
import me.catalysmrl.catamines.engine.rules.RuleEvaluator;
import me.catalysmrl.catamines.items.DropEffects;
import me.catalysmrl.catamines.rules.CompiledDrops;
import me.catalysmrl.catamines.rules.CompiledRule;
import me.catalysmrl.catamines.rules.RuleContext;
import me.catalysmrl.catamines.rules.RuleDispatcher;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import me.catalysmrl.catamines.runtime.MineState;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.Drops;
import me.catalysmrl.catamines.rules.CompiledRules;
import me.catalysmrl.catamines.utils.Attributes;
import me.catalysmrl.catamines.worldedit.BlockMatcher;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import me.catalysmrl.catamines.utils.ItemDrops;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageAbortEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/**
 * Block breaks in mines, in event order:
 * <ol>
 *   <li>HIGH: {@code settings.break-requires}, cancels the break if not met</li>
 *   <li>HIGHEST: {@code on-break} rules, then the block entry's {@code drops:}</li>
 *   <li>MONITOR: counts blocks left, runs {@code on-remaining} rules, resets at {@code reset.remaining}</li>
 *   <li>drops: {@code settings.drops-to: inventory}</li>
 * </ol>
 * Only blocks inside regions filled by the last reset count. Blocks players place in a mine are remembered until the
 * next reset ({@code track-placed-blocks}) and aren't mine blocks when broken: no requirements, rules or custom drops,
 * and they don't count for blocks left. Blocks changed by other means (explosions, pistons, falling sand, WorldEdit)
 * aren't told apart; the count is corrected on the next reset.
 */
public final class MineListener implements Listener {

    public static final String BYPASS_REQUIREMENTS = "catamines-admin.bypass";

    private final Plugin plugin;
    private final MineRegistry registry;
    private final MineResetter resetter;
    private final BlockHealth blockHealth;
    private final Regenerator regenerator;

    public MineListener(Plugin plugin, MineRegistry registry, MineResetter resetter, BlockHealth blockHealth,
            Regenerator regenerator) {
        this.regenerator = regenerator;
        this.plugin = plugin;
        this.registry = registry;
        this.resetter = resetter;
        this.blockHealth = blockHealth;
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::lookAround, 1, 1);
    }

    /** A block of a mine together with the step that placed it and its block entry (if the step has a block list). */
    private record Hit(Mine mine, CompiledMine compiled, ResetPlan.StepRef step, @Nullable CompiledRules.Entry entry) {
    }

    /** The break being handled and its hit: the same break is looked at in several event priorities. */
    private @Nullable BlockBreakEvent cachedEvent;
    private @Nullable Hit cachedHit;
    /** The type of {@link #cachedEvent}'s block before anyone broke it (Oraxen removes its blocks during the
     * event). */
    private Material cachedType = Material.AIR;
    /** The last counted break, for the drop event that follows it (the block is gone by then). */
    private @Nullable Location lastBrokenAt;
    private @Nullable Hit lastBrokenHit;
    /** Where the last break's drops get {@code drop-multiplier}, and by how much (for its drop event). */
    private @Nullable Location multipliedAt;
    private double multiplier = 1;
    /** When each player last saw the {@code break-denied} message of a mine, by mine name ({@link System#nanoTime}). */
    private final Map<UUID, Map<String, Long>> deniedShown = new HashMap<>();
    private static final Title.Times DENIED_TIMES = Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2),
            Duration.ofMillis(500));
    /** Multipliers that failed, so each is logged once. */
    private final Set<String> badMultipliers = ConcurrentHashMap.newKeySet();

    /**
     * NORMAL: after protection plugins like WorldGuard (which load before CataMines), but before plugins with custom
     * blocks like Oraxen, which remove their block at HIGH: a denied break or a hit must still be able to keep it.
     */
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void checkRequirements(BlockBreakEvent event) {
        Hit hit = find(event);
        if (hit == null)
            return;
        Player player = event.getPlayer();
        MineSettings settings = hit.compiled().definition().settings();
        if (settings.dropsTo() == MineSettings.DropsTo.INVENTORY
                && settings.fullInventory() == MineSettings.FullInventory.STOP
                && player.getGameMode() != GameMode.CREATIVE && player.getInventory().firstEmpty() < 0) {
            event.setCancelled(true);
            warnFull(player, settings);
            return;
        }
        if (!hit.compiled().breakRequires().isEmpty() && !player.hasPermission(BYPASS_REQUIREMENTS)) {
            RuleContext ctx = RuleDispatcher.blockContext(event, hit.mine(), hit.compiled(), hit.step().variant());
            for (CompiledRule.Condition condition : hit.compiled().breakRequires()) {
                if (!condition.test(ctx, ctx.triggerTarget())) {
                    event.setCancelled(true);
                    showDenied(player, hit.mine(), settings, ctx);
                    RuleDispatcher.fireBreakDenied(event, hit.mine(), hit.compiled(), hit.step());
                    return;
                }
            }
        }
        countHit(event, hit);
    }

    /**
     * The {@code break-denied} message, where {@code break-denied-display} says and not more often than
     * {@code break-denied-cooldown} (per player and mine).
     */
    private void showDenied(Player player, Mine mine, MineSettings settings, RuleContext ctx) {
        String denied = settings.activeBreakDenied();
        if (denied == null)
            return;
        long now = System.nanoTime();
        Map<String, Long> shown = deniedShown.computeIfAbsent(player.getUniqueId(), id -> new HashMap<>());
        Long last = shown.get(mine.name());
        if (last != null && now - last < settings.breakDeniedCooldown().toNanos())
            return;
        shown.put(mine.name(), now);
        Component text = Lang.get().parseSettingText(ctx.resolveText(denied, ctx.triggerTarget()), player);
        switch (settings.breakDeniedDisplay()) {
            case CHAT -> player.sendMessage(text);
            case ACTIONBAR -> ActionBars.send(player, text);
            case SUBTITLE -> player.showTitle(Title.title(Component.empty(), text, DENIED_TIMES));
        }
    }

    /**
     * {@code hits:} every hit but the last is a cancelled break: no rules but {@code on-hit}, no drops, the block
     * stays (cracked) and the tool still wears down. Creative mode breaks blocks right away.
     */
    private void countHit(BlockBreakEvent event, Hit hit) {
        CompiledRules.Entry entry = hit.entry();
        Player player = event.getPlayer();
        if (entry == null || entry.hits() <= 1 || player.getGameMode() == GameMode.CREATIVE)
            return;
        Block block = event.getBlock();
        int hits = blockHealth.hit(hit.mine(), block, BukkitAdapter.asBlockType(block.getType()).id(), entry.hits(),
                hit.compiled().definition().settings());
        if (hits >= entry.hits()) {
            blockHealth.broken(player);
            return; // this one breaks it
        }
        event.setCancelled(true);
        blockHealth.hitWithoutBreaking(player, block);
        player.damageItemStack(EquipmentSlot.HAND, 1);
        RuleDispatcher.fireHit(event, hit.mine(), hit.compiled(), hit.step(), entry, hits, entry.hits());
        blockHealth.show(player, block);
    }

    /**
     * {@code hardness:} a player starts digging a block. Their break speed is usually already scaled for it (they
     * looked at it first, see {@link #lookAround}), so a tool that is still fast enough breaks it at once.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDig(BlockDamageEvent event) {
        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.CREATIVE)
            return;
        Block block = event.getBlock();
        Hit hit = find(block.getLocation(), BlockMatcher.Seen.of(block));
        Double given = hit == null ? null : blockHealth.override(player, hit.mine().name());
        double hardness = given != null ? given : hit == null || hit.entry() == null ? 1 : hit.entry().hardness();
        blockHealth.setHardness(player, hardness);
        if (hit != null)
            blockHealth.startedDigging(player, block);
    }

    @EventHandler
    public void onDigAbort(BlockDamageAbortEvent event) {
        blockHealth.stoppedDigging(event.getPlayer(), event.getBlock());
    }

    /** The arm swings every tick while digging: the digging sound after a hit (see {@link BlockHealth#swung}). */
    @EventHandler(ignoreCancelled = true)
    public void onSwing(PlayerAnimationEvent event) {
        if (event.getAnimationType() == PlayerAnimationType.ARM_SWING)
            blockHealth.swung(event.getPlayer());
    }

    /** The block each player looked at last, so the hardness is only looked up when it changes. */
    private final Map<UUID, Block> lookedAt = new HashMap<>();
    private final Map<UUID, Material> lookedAtType = new HashMap<>();

    /**
     * Every tick: sets each player's break speed for the hardness of the mine block they look at, before they start
     * digging, so tools that would break it at once still take the right time.
     */
    private void lookAround() {
        if (Bukkit.getCurrentTick() % 20 == 0)
            hard = hardnessMines();
        if (hard.isEmpty() && !blockHealth.hasOverrides()) {
            if (!lookedAt.isEmpty()) {
                lookedAt.keySet().stream().map(Bukkit::getPlayer).filter(Objects::nonNull)
                        .forEach(blockHealth::clearHardness);
                lookedAt.clear();
                lookedAtType.clear();
                lookedFrom.clear();
            }
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            GameMode mode = player.getGameMode();
            if (mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR)
                continue;
            UUID id = player.getUniqueId();
            // Looking around costs a ray trace: only near a mine with hardness, or with a hardness from a rule (far
            // away the hardness goes back to normal). Not again while they look the same way at the same block:
            // starting to dig sets the hardness anyway (onDig)
            Location eye = player.getEyeLocation();
            Block last = lookedAt.get(id);
            if (eye.equals(lookedFrom.get(id)) && (last == null || last.getType() == lookedAtType.get(id)))
                continue;
            lookedFrom.put(id, eye);
            Block target = null;
            if (blockHealth.hasOverride(player) || near(hard, player.getLocation())) {
                AttributeInstance range = Attributes
                        .BLOCK_INTERACTION_RANGE == null ? null
                        : player.getAttribute(Attributes.BLOCK_INTERACTION_RANGE);
                target = player.getTargetBlockExact((int) Math.ceil(range == null ? 4.5 : range.getValue()));
            }
            if (Objects.equals(target, lookedAt.get(id))
                    && (target == null || target.getType() == lookedAtType.get(id)))
                continue;
            lookedAt.put(id, target);
            lookedAtType.put(id, target == null ? null : target.getType());
            Hit hit = target == null ? null : find(target.getLocation(), BlockMatcher.Seen.of(target));
            Double given = hit == null ? blockHealth.overrideNearby(player)
                    : blockHealth.override(player, hit.mine().name());
            if (given == null && hit != null)
                blockHealth.dropOverride(player); // a block of another mine
            blockHealth.setHardness(player, given != null ? given
                    : hit == null || hit.entry() == null ? 1 : hit.entry().hardness());
        }
    }

    /** How close to a mine players must be for {@link #lookAround} to look at what they aim at. */
    private static final double LOOK_DISTANCE = 16;

    /** Where each player's eyes were and which way they looked when {@link #lookAround} last looked. */
    private final Map<UUID, Location> lookedFrom = new HashMap<>();

    private static boolean near(List<CompiledMine> mines, Location location) {
        for (CompiledMine compiled : mines) {
            if (compiled.isNear(location, LOOK_DISTANCE))
                return true;
        }
        return false;
    }

    /** The {@link #hardnessMines}, looked up once a second. */
    private List<CompiledMine> hard = List.of();

    /** The mines with a block of another hardness than 1. */
    private List<CompiledMine> hardnessMines() {
        List<CompiledMine> found = new ArrayList<>();
        for (Mine mine : registry.all()) {
            try {
                CompiledMine compiled = resetter.compile(mine);
                if (compiled.rules().hasHardness())
                    found.add(compiled);
            } catch (CompiledMine.CompileException ignored) {
            }
        }
        return found;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        blockHealth.clearHardness(event.getPlayer());
        lookedAt.remove(event.getPlayer().getUniqueId());
        lookedAtType.remove(event.getPlayer().getUniqueId());
        lookedFrom.remove(event.getPlayer().getUniqueId());
        deniedShown.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        blockHealth.clearHardness(event.getPlayer()); // in case the server stopped while they were digging
    }

    /** HIGHEST: after protection plugins decided, but early enough that rules can still change drops. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void runRules(BlockBreakEvent event) {
        multipliedAt = null;
        Hit hit = find(event);
        if (hit == null)
            return;
        blockXp(event, hit);
        // Other plugins can skip the rules and drops of this break
        if (!new CataMineBlockBreakEvent(event.getPlayer(),
                MineView.of(hit.mine()), hit.step().variant(), event).callEvent())
            return;
        boolean drops = RuleDispatcher.fireBreak(event, hit.mine(), hit.compiled(), hit.step(), hit.entry());
        if (RuleDispatcher.vanishing(event.getPlayer())) {
            // breakblocks{drops=false}: the block vanishes
            event.setDropItems(false);
            event.setExpToDrop(0);
            drops = false;
        }
        if (drops && !event.isCancelled()) {
            double m = dropMultiplier(event, hit);
            if (m != 1) {
                multipliedAt = event.getBlock().getLocation();
                multiplier = m;
            }
            customDrops(event, hit, m);
        }
    }

    /**
     * {@code settings.drop-multiplier}, worked out for the player who broke the block (0 to 100). Errors count as 1
     * and are logged once.
     */
    private double dropMultiplier(BlockBreakEvent event, Hit hit) {
        String source = hit.compiled().definition().settings().dropMultiplier();
        if (source == null)
            return 1;
        RuleContext ctx = RuleDispatcher.blockContext(event, hit.mine(), hit.compiled(), hit.step().variant());
        try {
            double m = Expression.parse(source).number(p -> ctx.resolve(p, ctx.triggerTarget()));
            return Double.isFinite(m) ? Math.clamp(m, 0, 100) : 1;
        } catch (Expression.ExpressionException e) {
            if (badMultipliers.add(hit.mine().name() + source))
                plugin.getLogger().warning("Mine " + hit.mine().name() + ": drop-multiplier '" + source
                        + "' failed (" + e.getMessage() + "), drops aren't multiplied");
            return 1;
        }
    }

    /**
     * {@code amount * multiplier} in stacks of at most the item's max size; a fraction is a chance for one more
     * (2 x 1.5 = 3, 1 x 1.5 = 1 or 2).
     */
    static List<ItemStack> multiply(ItemStack item, double multiplier) {
        double exact = item.getAmount() * multiplier;
        long total = (long) Math.floor(exact);
        if (ThreadLocalRandom.current().nextDouble() < exact - total)
            total++;
        List<ItemStack> stacks = new ArrayList<>();
        int max = Math.max(1, item.getMaxStackSize());
        while (total > 0) {
            ItemStack stack = item.clone();
            stack.setAmount((int) Math.min(total, max));
            total -= stack.getAmount();
            stacks.add(stack);
        }
        return stacks;
    }

    /**
     * The block's own (vanilla) drops: multiplied by {@code drop-multiplier}, shown to other plugins
     * ({@link CataMineDropEvent}, they can change them), then into the player's inventory with
     * {@code drops-to: inventory} (what doesn't fit drops) or onto the ground. Uses the actual drops, so Fortune,
     * Silk Touch and other plugins' changes are respected.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void blockDrops(BlockDropItemEvent event) {
        // The block is already gone here; its state from before the break has the type
        Location location = event.getBlock().getLocation();
        double m = location.equals(multipliedAt) ? multiplier : 1;
        multipliedAt = null;
        Hit hit = location.equals(lastBrokenAt) ? lastBrokenHit
                : find(location, BlockMatcher.Seen.of(event.getBlockState()));
        if (hit == null)
            return;
        MineSettings settings = hit.compiled().definition().settings();
        List<ItemStack> stacks = new ArrayList<>();
        for (Item item : event.getItems())
            stacks.addAll(m == 1 ? List.of(item.getItemStack()) : multiply(item.getItemStack(), m));
        CataMineDropEvent drop = new CataMineDropEvent(event.getPlayer(),
                MineView.of(hit.mine()), event.getBlock(), stacks,
                CataMineDropEvent.Kind.BLOCK, settings.dropsTo() == MineSettings.DropsTo.INVENTORY);
        if (!drop.callEvent()) {
            event.getItems().clear();
            return;
        }
        List<ItemStack> result = drop.getItems().stream().filter(MineListener::isItem).toList();
        Location at = location.clone().add(0.5, 0.5, 0.5);
        if (drop.isToInventory()) {
            event.getItems().clear();
            for (ItemStack stack : result)
                give(event.getPlayer(), settings, at, stack, landed -> { });
            return;
        }
        // The event's own item entities take the first stacks (other plugins still see them), the rest drop here
        int i = 0;
        for (Iterator<Item> it = event.getItems().iterator(); it.hasNext(); ) {
            Item item = it.next();
            if (i < result.size())
                item.setItemStack(result.get(i++));
            else
                it.remove();
        }
        for (; i < result.size(); i++)
            ItemDrops.drop(at, result.get(i));
    }

    /** A real item, not air or nothing (other plugins may put those into a drop list). */
    private static boolean isItem(@Nullable ItemStack stack) {
        return stack != null && !stack.getType().isAir() && stack.getAmount() > 0;
    }

    /** {@code xp:} of the block entry, else of the mine. Set before the rules, so they can still change it. */
    private static void blockXp(BlockBreakEvent event, Hit hit) {
        Xp xp = hit.entry() != null && hit.entry().xp() != null ? hit.entry().xp()
                : hit.compiled().definition().settings().xp();
        if (xp != null && !xp.vanilla() && event.getPlayer().getGameMode() != GameMode.CREATIVE)
            event.setExpToDrop(xp.roll(ThreadLocalRandom.current()));
    }

    /**
     * {@code drops-to: inventory}: the experience goes straight to the player (Mending repairs with it, like picking
     * up orbs).
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void moveXp(BlockBreakEvent event) {
        Hit hit = find(event);
        int xp = event.getExpToDrop();
        if (hit == null || xp <= 0
                || hit.compiled().definition().settings().dropsTo() != MineSettings.DropsTo.INVENTORY)
            return;
        event.setExpToDrop(0);
        event.getPlayer().giveExp(xp, true);
    }

    /**
     * The block entry's {@code drops:}. Rolled now (the tool is still in hand), handed out next tick once the block
     * is gone, so items don't spawn inside it. Nothing drops in creative mode, like vanilla.
     */
    private void customDrops(BlockBreakEvent event, Hit hit, double multiplier) {
        Block block = event.getBlock();
        CompiledDrops drops = hit.entry() == null ? null : hit.entry().drops();
        List<CompiledDrops> extra = hit.compiled().extraDrops();
        Player player = event.getPlayer();
        if (drops == null && extra.isEmpty() || player.getGameMode() == GameMode.CREATIVE)
            return;
        if (drops != null && drops.replace())
            event.setDropItems(false);
        RuleContext ctx = RuleDispatcher.blockContext(event, hit.mine(), hit.compiled(), hit.step().variant());
        int fortune = player.getInventory().getItemInMainHand().getEnchantmentLevel(Enchantment.FORTUNE);
        // The block's own drops, then the mine's, then mine-defaults'
        List<CompiledDrops.Rolled> rolled = new ArrayList<>();
        if (drops != null)
            rolled.addAll(drops.roll(ctx, fortune, ThreadLocalRandom.current()));
        for (CompiledDrops more : extra)
            rolled.addAll(more.roll(ctx, fortune, ThreadLocalRandom.current()));
        if (rolled.isEmpty())
            return;
        boolean toInventory = hit.compiled().definition().settings().dropsTo() == MineSettings.DropsTo.INVENTORY;
        Material before = brokenType(event);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (block.getType() == before)
                return; // another plugin cancelled the break after us
            Location at = block.getLocation().add(0.5, 0.5, 0.5);
            // Each stack remembers its drop (owner, effects); stacks other plugins add have none
            Map<ItemStack, Drops.Item> sources = new IdentityHashMap<>();
            List<ItemStack> stacks = new ArrayList<>();
            for (CompiledDrops.Rolled drop : rolled) {
                for (ItemStack stack : drop.stacks()) {
                    for (ItemStack item : multiplier == 1 ? List.of(stack) : multiply(stack, multiplier)) {
                        sources.put(item, drop.item().source());
                        stacks.add(item);
                    }
                }
            }
            CataMineDropEvent dropEvent = new CataMineDropEvent(player,
                    MineView.of(hit.mine()), block, stacks,
                    CataMineDropEvent.Kind.CUSTOM, toInventory);
            if (!dropEvent.callEvent())
                return;
            for (ItemStack item : dropEvent.getItems()) {
                if (!isItem(item))
                    continue;
                Drops.Item source = sources.get(item);
                if (dropEvent.isToInventory() && player.isOnline()) {
                    give(player, hit.compiled().definition().settings(), at, item, landed -> {
                        if (source != null)
                            onGround(landed, player, source, ctx);
                    });
                } else {
                    Item landed = ItemDrops.drop(at, item);
                    if (source != null)
                        onGround(landed, player, source, ctx);
                }
            }
            // on-drop rules, once the items are out
            for (CompiledDrops.Rolled drop : rolled) {
                if (!drop.item().rules().isEmpty())
                    RuleEvaluator.run(drop.item().rules(), ctx.withExtra(Map.of(
                            "drop.item", drop.item().source().item(),
                            "drop.amount", String.valueOf(drop.amount()),
                            "drop.tries", String.valueOf(Math.max(1, drop.tries())))));
            }
        });
    }

    /** A custom drop that landed on the ground: its {@code owner} and its effects (glow, beam, name). */
    private static void onGround(Item item, Player player, Drops.Item source,
            RuleContext ctx) {
        DropEffects effects =
                CataMines.getInstance().getDropEffects();
        effects.apply(item, source.effects(), text -> ctx.resolveText(text, ctx.triggerTarget()));
        effects.own(item, player.getUniqueId(), source.owner());
    }

    /**
     * With FastAsyncWorldEdit a mine fills in the background and players inside are moved out right after, a moment
     * later: no suffocation damage while a mine they're in is resetting.
     */
    @EventHandler(ignoreCancelled = true)
    public void noSuffocationWhileResetting(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.SUFFOCATION
                || !(event.getEntity() instanceof Player player))
            return;
        Location feet = player.getLocation();
        Location eyes = player.getEyeLocation();
        for (Mine mine : registry.all()) {
            if (!mine.isResetting())
                continue;
            try {
                CompiledMine compiled = resetter.compile(mine);
                if (compiled.contains(feet) || compiled.contains(eyes)) {
                    event.setCancelled(true);
                    return;
                }
            } catch (CompiledMine.CompileException e) {
                // a broken mine doesn't reset
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void countBlocks(BlockBreakEvent event) {
        if (forgetPlaced(event.getBlock(), brokenType(event)))
            return;
        Hit hit = find(event);
        lastBrokenAt = event.getBlock().getLocation();
        lastBrokenHit = hit;
        if (hit == null)
            return;
        Mine mine = hit.mine();
        if (event.getPlayer().getGameMode() != GameMode.CREATIVE)
            CataMines.getInstance().getStats().blockMined(event.getPlayer().getUniqueId(),
                    event.getPlayer().getName(), mine.name());
        // A block that grows back (regenerate) isn't really gone: it doesn't count for the blocks left
        if (regenerator.broken(mine, hit.compiled(), hit.step(), event.getBlock()))
            return;
        long before = mine.state().remainingBlocks();
        double beforePercent = mine.state().remainingPercent();
        long after = mine.state().blockBroken();
        double afterPercent = mine.state().remainingPercent();
        new CataMineBlocksLeftChangeEvent(
                MineView.of(mine), before, after).callEvent();
        if (hit.compiled().rules().has(RuleDispatcher.REMAINING))
            RuleDispatcher.fireRemaining(event, mine, hit.compiled(), before, beforePercent, after, afterPercent);
        BlocksLeft threshold = mine.definition().reset().remaining();
        if (threshold != null && before > 0 && threshold.reached(after, afterPercent))
            resetter.reset(mine, ResetCause.REMAINING).exceptionally(e -> null); // problems are logged by the resetter
    }

    /**
     * {@code drops-to: inventory}: into the player's inventory. What doesn't fit drops at {@code at} (owned by
     * them with {@code full-inventory: owned}), and they get the full inventory warning.
     */
    private static void give(Player player, MineSettings settings, Location at, ItemStack stack,
            Consumer<Item> landed) {
        Map<Integer, ItemStack> left = player.getInventory().addItem(stack);
        if (left.isEmpty())
            return;
        for (ItemStack leftover : left.values()) {
            Item item = ItemDrops.drop(at, leftover);
            landed.accept(item);
            if (settings.fullInventory() == MineSettings.FullInventory.OWNED)
                item.setOwner(player.getUniqueId());
        }
        warnFull(player, settings);
    }

    /** The full inventory warning in the action bar: {@code full-inventory-text}, or the language file's. */
    private static void warnFull(Player player, MineSettings settings) {
        String text = settings.fullInventoryText();
        if (text == null)
            ActionBars.send(player, Message.MINE_FULL_INVENTORY.component(player));
        else if (!text.isEmpty())
            ActionBars.send(player, Lang.get().parseSettingText(text, player));
    }

    /** The broken block's type, as it was when CataMines first saw the break. */
    private Material brokenType(BlockBreakEvent event) {
        find(event);
        return cachedType;
    }

    private @Nullable Hit find(BlockBreakEvent event) {
        if (event != cachedEvent) {
            cachedEvent = event;
            cachedType = event.getBlock().getType();
            cachedHit = find(event.getBlock().getLocation(), BlockMatcher.Seen.of(event.getBlock()));
            RuleDispatcher.rememberBrokenType(event, BukkitAdapter.asBlockType(cachedType).id());
        }
        return cachedHit;
    }

    /** If a player placed this block in a mine, forgets it and returns true. */
    private boolean forgetPlaced(Block block, Material type) {
        String blockType = BukkitAdapter.asBlockType(type).id();
        for (Mine mine : registry.all()) {
            if (isPlaced(mine, block.getLocation(), blockType)) {
                mine.state().unplaced(pos(block.getLocation()));
                return true;
            }
        }
        return false;
    }

    /** The mine a block belongs to, the step it came from ({@link ResetPlan#sourceOf}) and its block entry. */
    private @Nullable Hit find(Location location, BlockMatcher.Seen block) {
        String blockType = block.type();
        for (Mine mine : registry.all()) {
            CompiledMine compiled;
            try {
                compiled = resetter.compile(mine);
            } catch (CompiledMine.CompileException e) {
                continue;
            }
            if (!compiled.contains(location))
                continue; // another mine's block, or none
            if (isPlaced(mine, location, blockType))
                return null; // a player put it there
            ResetPlan.StepRef step = mine.currentPlan().sourceOf(compiled.definition(), region -> {
                CompiledMine.CompiledRegion r = compiled.regions().get(region);
                return r != null && r.contains(location);
            }, ref -> compiled.rules().couldPlace(ref, block)).orElse(null);
            if (step != null)
                return new Hit(mine, compiled, step, compiled.rules().entry(step, block));
        }
        return null;
    }

    /** {@code on-interact}: a left or right click on a mine block, once per click (not again for the off hand). A left
     * click is when a player starts mining it. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        Action action = event.getAction();
        if (block == null || (action != Action.RIGHT_CLICK_BLOCK
                && action != Action.LEFT_CLICK_BLOCK)
                || event.getHand() != EquipmentSlot.HAND)
            return;
        if (action == Action.LEFT_CLICK_BLOCK)
            blockHealth.dropOverride(event.getPlayer()); // each dig asks the rules again
        Hit hit = find(block.getLocation(), BlockMatcher.Seen.of(block));
        if (hit != null && hit.compiled().rules().has(RuleDispatcher.INTERACT))
            RuleDispatcher.fireInteract(event, block, hit.mine(), hit.compiled(), hit.step(), hit.entry());
    }

    /** {@code on-place}: after protection plugins allowed it, early enough that a rule can still {@code cancel} it. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void runPlaceRules(BlockPlaceEvent event) {
        MineAt at = mineAt(event.getBlockPlaced().getLocation());
        if (at != null && at.compiled().rules().has(RuleDispatcher.PLACE))
            RuleDispatcher.firePlace(event, at.mine(), at.compiled());
    }

    /** Remembers blocks players placed in a mine, once the place went through. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (!plugin.getConfig().getBoolean("track-placed-blocks", true))
            return;
        MineAt at = mineAt(event.getBlockPlaced().getLocation());
        if (at == null)
            return;
        // Doors, beds and the like place more than one block
        List<Block> blocks = event instanceof BlockMultiPlaceEvent multi
                ? multi.getReplacedBlockStates().stream().map(BlockState::getBlock).toList()
                : List.of(event.getBlockPlaced());
        for (Block block : blocks) {
            if (!block.getType().isAir())
                at.mine().state().placed(pos(block.getLocation()), BukkitAdapter.asBlockType(block.getType()).id());
        }
    }

    private record MineAt(Mine mine, CompiledMine compiled) {
    }

    /** The first usable mine whose regions contain {@code location}. */
    private @Nullable MineAt mineAt(Location location) {
        for (Mine mine : registry.all()) {
            try {
                CompiledMine compiled = resetter.compile(mine);
                if (compiled.contains(location))
                    return new MineAt(mine, compiled);
            } catch (CompiledMine.CompileException ignored) {
                // a mine with problems is skipped
            }
        }
        return null;
    }

    private static MineState.Pos pos(Location location) {
        return new MineState.Pos(location.getWorld().getName(), location.getBlockX(), location.getBlockY(),
                location.getBlockZ());
    }

    /**
     * Whether a player placed this block in {@code mine} (and it wasn't changed since). Such blocks aren't mine
     * blocks: no requirements, rules or custom drops, and they don't count for blocks left.
     */
    private static boolean isPlaced(Mine mine, Location location, String blockType) {
        return mine.state().isPlaced(pos(location), blockType);
    }

    /** A mine in a world that loads late (e.g. Multiverse) couldn't compile before; let it try again. */
    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        resetter.clearCache();
    }
}
