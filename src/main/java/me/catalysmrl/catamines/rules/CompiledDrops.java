package me.catalysmrl.catamines.rules;

import me.catalysmrl.catamines.engine.DropRoller;
import me.catalysmrl.catamines.model.Drops;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/** A block entry's {@code drops:}, with items parsed and conditions compiled. */
public record CompiledDrops(boolean replace, List<Item> items) {

    public record Item(Drops.Item source, ItemStack item, List<CompiledRule.Condition> conditions) {
    }

    /** Rolls every item: chance, conditions, amount (with Fortune). Main thread only. */
    public List<ItemStack> roll(RuleContext ctx, int fortuneLevel, RandomGenerator random) {
        List<ItemStack> result = new ArrayList<>();
        for (Item item : items) {
            if (!DropRoller.rollsChance(item.source(), random))
                continue;
            if (!item.conditions().stream().allMatch(c -> c.test(ctx, ctx.triggerTarget())))
                continue;
            int amount = DropRoller.amount(item.source(), fortuneLevel, random);
            // Split into stacks the item allows, so big amounts don't make oversized stacks
            int max = Math.max(1, item.item().getMaxStackSize());
            while (amount > 0) {
                ItemStack stack = item.item().clone();
                stack.setAmount(Math.min(amount, max));
                amount -= stack.getAmount();
                result.add(stack);
            }
        }
        return result;
    }
}
