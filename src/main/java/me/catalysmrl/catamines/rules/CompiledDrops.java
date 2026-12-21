package me.catalysmrl.catamines.rules;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.engine.DropRoller;
import me.catalysmrl.catamines.engine.Roller;
import me.catalysmrl.catamines.engine.rules.Expression;
import me.catalysmrl.catamines.model.Drops;
import me.catalysmrl.catamines.model.RollMode;
import me.catalysmrl.catamines.runtime.PityCounters;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.random.RandomGenerator;

/**
 * Drops with items parsed, tables looked up, math checked and conditions and {@code on-drop} rules compiled: a
 * block entry's {@code drops:}, a mine's or {@code mine-defaults.drops}.
 */
public record CompiledDrops(boolean replace, RollMode roll, List<Item> items, double chance) {

    /**
     * @param item   the item, or null for a table
     * @param table  the table's drops, or null for an item
     * @param chance the chance's math, or null for the plain number
     * @param amount the amount's math, or null for the plain range
     */
    public record Item(Drops.Item source, @Nullable ItemStack item, @Nullable CompiledDrops table,
            @Nullable Expression chance, @Nullable Expression amount, List<CompiledRule.Condition> conditions,
            List<CompiledRule> rules) {
    }

    /**
     * An item that dropped.
     *
     * @param stacks the amount split into stacks the item allows
     * @param tries  for drops with {@code pity}: the try it dropped on (1 = right away); 0 otherwise
     */
    public record Rolled(Item item, int amount, List<ItemStack> stacks, int tries) {
    }

    // Math that failed while rolling, logged once each
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();

    /**
     * Picks the items that drop and their amounts (nothing if the list's own {@code chance} misses) (with Fortune); tables are rolled and give their items. Items
     * whose conditions don't hold are left out first; then {@code each} rolls every item's chance, {@code weighted}
     * picks items with the chances as weights. Main thread only.
     */
    public List<Rolled> roll(RuleContext ctx, int fortuneLevel, RandomGenerator random) {
        if (chance < Drops.DEFAULT_CHANCE && random.nextDouble() * 100 >= chance)
            return List.of(); // the whole list missed
        List<Item> possible = items.stream()
                .filter(item -> item.conditions().stream().allMatch(c -> c.test(ctx, ctx.triggerTarget())))
                .toList();
        Map<Item, Double> chances = new IdentityHashMap<>();
        possible.forEach(item -> chances.put(item, chance(item, ctx)));
        List<Item> picked = roll.kind() == RollMode.Kind.WEIGHTED
                ? Roller.roll(roll, possible, chances::get, 0, random).indices().stream().map(possible::get).toList()
                : possible.stream().filter(item -> DropRoller.rollsChance(chances.get(item), random)).toList();
        // Pity: every try of an item counts, the ones that missed may drop anyway
        Map<Item, Integer> tries = new IdentityHashMap<>();
        Player player = ctx.player();
        if (player != null && roll.kind() == RollMode.Kind.EACH) {
            PityCounters pity = CataMines.getInstance().getPity();
            Set<Item> hits = Collections.newSetFromMap(new IdentityHashMap<>());
            hits.addAll(picked);
            List<Item> withPity = new ArrayList<>();
            for (Item item : possible) {
                boolean hit = hits.contains(item);
                if (item.source().pity() > 0) {
                    int tryNumber = pity.roll(player.getUniqueId(), item.source().pityKey(), item.source().pity(),
                            hit);
                    if (tryNumber > 0) {
                        tries.put(item, tryNumber);
                        withPity.add(item);
                    }
                } else if (hit) {
                    withPity.add(item);
                }
            }
            picked = withPity;
        }
        List<Rolled> result = new ArrayList<>();
        for (Item item : picked) {
            int amount = amount(item, ctx, fortuneLevel, random);
            if (item.table() != null) {
                for (int i = 0; i < amount; i++)
                    result.addAll(item.table().roll(ctx, fortuneLevel, random));
                continue;
            }
            if (amount <= 0)
                continue;
            // Split into stacks the item allows, so big amounts don't make oversized stacks
            int max = Math.max(1, item.item().getMaxStackSize());
            List<ItemStack> stacks = new ArrayList<>();
            for (int left = amount; left > 0; ) {
                ItemStack stack = item.item().clone();
                stack.setAmount(Math.min(left, max));
                left -= stack.getAmount();
                stacks.add(stack);
            }
            result.add(new Rolled(item, amount, stacks, tries.getOrDefault(item, 0)));
        }
        return result;
    }

    /** The chance in percent (or weight); math that fails counts as 0. */
    private static double chance(Item item, RuleContext ctx) {
        if (item.chance() == null)
            return item.source().chance();
        Double value = evaluate(item.chance(), ctx, "chance");
        return value == null ? 0 : value;
    }

    private static int amount(Item item, RuleContext ctx, int fortuneLevel, RandomGenerator random) {
        // Fortune multiplies items, not how often a table rolls
        boolean fortune = item.source().fortune() && item.table() == null;
        if (item.amount() == null)
            return item.table() == null ? DropRoller.amount(item.source(), fortuneLevel, random)
                    : DropRoller.amount(item.source().withFortune(false), 0, random);
        Double value = evaluate(item.amount(), ctx, "amount");
        return value == null ? 0 : DropRoller.amount(value, fortune, fortuneLevel, random);
    }

    private static @Nullable Double evaluate(Expression math, RuleContext ctx, String what) {
        try {
            double value = math.number(p -> ctx.resolve(p, ctx.triggerTarget()));
            if (Double.isFinite(value))
                return value;
            throw new Expression.ExpressionException("not a number");
        } catch (Expression.ExpressionException e) {
            if (FAILED.add(what + math.source()))
                CataMines.getInstance().getLogger().warning("Mine " + ctx.mine().name() + ": drop " + what + " '"
                        + math.source() + "' failed (" + e.getMessage() + "), it counts as 0");
            return null;
        }
    }
}
