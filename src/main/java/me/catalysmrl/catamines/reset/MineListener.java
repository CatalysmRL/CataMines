package me.catalysmrl.catamines.reset;

import me.catalysmrl.catamines.api.event.CataMineBlockBreakEvent;
import me.catalysmrl.catamines.api.ResetCause;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.engine.rules.RuleEvaluator;
import me.catalysmrl.catamines.rules.CompiledDrops;
import me.catalysmrl.catamines.rules.CompiledRule;
import me.catalysmrl.catamines.rules.RuleContext;
import me.catalysmrl.catamines.rules.RuleDispatcher;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Block breaks in mines, in event order:
 * <ol>
 *   <li>HIGH: {@code settings.break-requires}, cancels the break if not met</li>
 *   <li>HIGHEST: {@code on-break} rules, then the block entry's {@code drops:}</li>
 *   <li>MONITOR: counts blocks left, runs {@code on-remaining} rules, resets below {@code reset.remaining-below}</li>
 *   <li>drops: {@code settings.drops-to: inventory}</li>
 * </ol>
 * Only blocks inside regions filled by the last reset count. Blocks placed or removed by other means (explosions,
 * pistons, WorldEdit, players placing blocks) aren't told apart; the count is corrected on the next reset.
 */
public final class MineListener implements Listener {

    public static final String BYPASS_REQUIREMENTS = "catamines.bypass.requirements";

    private final Plugin plugin;
    private final MineRegistry registry;
    private final MineResetter resetter;

    public MineListener(Plugin plugin, MineRegistry registry, MineResetter resetter) {
        this.plugin = plugin;
        this.registry = registry;
        this.resetter = resetter;
    }

    /** A block of a mine together with the step that placed it. */
    private record Hit(Mine mine, CompiledMine compiled, ResetPlan.StepRef step) {
    }

    /** HIGH: after protection plugins, before rules, so a denied break never pays out. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void checkRequirements(BlockBreakEvent event) {
        Hit hit = find(event.getBlock());
        if (hit == null || hit.compiled().breakRequires().isEmpty())
            return;
        Player player = event.getPlayer();
        if (player.hasPermission(BYPASS_REQUIREMENTS))
            return;
        RuleContext ctx = RuleDispatcher.blockContext(event, hit.mine(), hit.compiled(), hit.step().variant());
        for (CompiledRule.Condition condition : hit.compiled().breakRequires()) {
            if (!condition.test(ctx, ctx.triggerTarget())) {
                event.setCancelled(true);
                String denied = hit.compiled().definition().settings().activeBreakDenied();
                if (denied != null)
                    player.sendMessage(Lang.get().parse(ctx.resolve(denied, ctx.triggerTarget()), player));
                return;
            }
        }
    }

    /** HIGHEST: after protection plugins decided, but early enough that rules can still change drops. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void runRules(BlockBreakEvent event) {
        Hit hit = find(event.getBlock());
        if (hit == null)
            return;
        // Other plugins can skip the rules and drops of this break
        if (!new CataMineBlockBreakEvent(event.getPlayer(), hit.mine(), hit.step().variant(), event).callEvent())
            return;
        RuleDispatcher.fireBreak(event, hit.mine(), hit.compiled(), hit.step());
        if (!event.isCancelled())
            customDrops(event, hit);
    }

    /**
     * The block entry's {@code drops:}. Rolled now (the tool is still in hand), handed out next tick once the block
     * is gone, so items don't spawn inside it. Nothing drops in creative mode, like vanilla.
     */
    private void customDrops(BlockBreakEvent event, Hit hit) {
        Block block = event.getBlock();
        String blockType = BukkitAdapter.asBlockType(block.getType()).id();
        CompiledDrops drops = hit.compiled().rules().drops(hit.step(), blockType);
        Player player = event.getPlayer();
        if (drops == null || player.getGameMode() == GameMode.CREATIVE)
            return;
        if (drops.replace())
            event.setDropItems(false);
        RuleContext ctx = RuleDispatcher.blockContext(event, hit.mine(), hit.compiled(), hit.step().variant());
        int fortune = player.getInventory().getItemInMainHand().getEnchantmentLevel(Enchantment.FORTUNE);
        List<CompiledDrops.Rolled> rolled = drops.roll(ctx, fortune, ThreadLocalRandom.current());
        if (rolled.isEmpty())
            return;
        boolean toInventory = hit.compiled().definition().settings().dropsTo() == MineSettings.DropsTo.INVENTORY;
        Material before = block.getType();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (block.getType() == before)
                return; // another plugin cancelled the break after us
            Location at = block.getLocation().add(0.5, 0.5, 0.5);
            for (ItemStack item : rolled.stream().flatMap(r -> r.stacks().stream()).toList()) {
                if (toInventory && player.isOnline()) {
                    player.getInventory().addItem(item).values()
                            .forEach(leftover -> block.getWorld().dropItemNaturally(at, leftover));
                } else {
                    block.getWorld().dropItemNaturally(at, item);
                }
            }
            // on-drop rules, once the items are out
            for (CompiledDrops.Rolled drop : rolled) {
                if (!drop.item().rules().isEmpty())
                    RuleEvaluator.run(drop.item().rules(), ctx.withExtra(java.util.Map.of(
                            "drop.item", drop.item().source().item(),
                            "drop.amount", String.valueOf(drop.amount()))));
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void countBlocks(BlockBreakEvent event) {
        Hit hit = find(event.getBlock());
        if (hit == null)
            return;
        Mine mine = hit.mine();
        double before = mine.state().remainingPercent();
        mine.state().blockBroken();
        if (hit.compiled().rules().has(RuleDispatcher.REMAINING))
            RuleDispatcher.fireRemaining(event, mine, hit.compiled(), before, mine.state().remainingPercent());
        Double threshold = mine.definition().reset().remainingBelow();
        if (threshold != null && mine.state().remainingPercent() < threshold)
            resetter.reset(mine, ResetCause.REMAINING).exceptionally(e -> null); // problems are logged by the resetter
    }

    /**
     * {@code drops-to: inventory}: moves the block's drops into the player's inventory; what doesn't fit stays on the
     * ground. Uses the actual drops, so Fortune, Silk Touch and other plugins' changes are respected.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void moveDrops(BlockDropItemEvent event) {
        // The block is already gone here; its state from before the break has the type
        Hit hit = find(event.getBlock().getLocation(), event.getBlockState().getType());
        if (hit == null || hit.compiled().definition().settings().dropsTo() != MineSettings.DropsTo.INVENTORY)
            return;
        Player player = event.getPlayer();
        for (Iterator<Item> it = event.getItems().iterator(); it.hasNext(); ) {
            Item item = it.next();
            Map<Integer, ItemStack> leftover = player.getInventory().addItem(item.getItemStack());
            if (leftover.isEmpty())
                it.remove();
            else
                item.setItemStack(leftover.values().iterator().next());
        }
    }

    private @Nullable Hit find(Block block) {
        return find(block.getLocation(), block.getType());
    }

    /** The mine a block belongs to and the step it came from ({@link ResetPlan#sourceOf}). */
    private @Nullable Hit find(Location location, Material type) {
        String blockType = BukkitAdapter.asBlockType(type).id();
        for (Mine mine : registry.all()) {
            CompiledMine compiled;
            try {
                compiled = resetter.compile(mine);
            } catch (CompiledMine.CompileException e) {
                continue;
            }
            ResetPlan.StepRef step = mine.currentPlan().sourceOf(compiled.definition(), region -> {
                CompiledMine.CompiledRegion r = compiled.regions().get(region);
                return r != null && r.contains(location);
            }, ref -> compiled.rules().couldPlace(ref, blockType)).orElse(null);
            if (step != null)
                return new Hit(mine, compiled, step);
        }
        return null;
    }

    /** {@code on-place}: after protection plugins allowed it. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Location location = event.getBlockPlaced().getLocation();
        for (Mine mine : registry.all()) {
            CompiledMine compiled;
            try {
                compiled = resetter.compile(mine);
            } catch (CompiledMine.CompileException e) {
                continue;
            }
            if (compiled.rules().has(RuleDispatcher.PLACE) && compiled.contains(location)) {
                RuleDispatcher.firePlace(event, mine, compiled);
                return;
            }
        }
    }

    /** A mine in a world that loads late (e.g. Multiverse) couldn't compile before; let it try again. */
    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        resetter.clearCache();
    }
}
