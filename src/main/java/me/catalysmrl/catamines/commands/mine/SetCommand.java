package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.sk89q.worldedit.extension.input.InputParseException;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Depth;
import me.catalysmrl.catamines.command.argument.WorldEditBlockArgument;
import me.catalysmrl.catamines.mine.components.composition.CataMineBlock;
import me.catalysmrl.catamines.mine.components.composition.CataMineComposition;
import me.catalysmrl.catamines.utils.message.Message;

/**
 * {@code /cm set <target> <block> [chance]}: adds a block to a composition. Without a region or composition
 * in the target, the {@code default} ones are used.
 */
public class SetCommand extends SubCommand {

    public SetCommand(CataMines plugin) {
        super(plugin, "set", Message.SET_USAGE, Message.SET_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Depth.COMPOSITION)
                // Commands.argument, not argument(): no forced server suggestions, so the client completes
                // block ids and states with its own vanilla block state logic.
                .then(Commands.argument("block", new WorldEditBlockArgument())
                        .executes(ctx -> set(ctx, 100.0))
                        .then(argument("chance", DoubleArgumentType.doubleArg(0, 100))
                                .suggests((ctx, builder) -> {
                                    for (String s : new String[] { "100", "50", "25", "10", "5", "1" })
                                        if (s.startsWith(builder.getRemaining()))
                                            builder.suggest(s);
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> set(ctx, DoubleArgumentType.getDouble(ctx, "chance"))))));
    }

    private int set(CommandContext<CommandSourceStack> ctx, double chance) throws CommandSyntaxException {
        // Kept exactly as typed: it's stored as-is and re-parsed by WorldEdit on load, so NBT survives.
        String blockInput = ctx.getArgument("block", String.class);

        return forEachTarget(ctx, (sender, target) -> {
            target.resolveDefaults();
            CataMineComposition composition = target.getComposition();
            if (target.getRegion() == null || composition == null)
                throw fail(sender, Message.INVALID_TARGET, target.toPath());

            try {
                composition.addBlock(new CataMineBlock(blockInput, chance));
            } catch (InputParseException | IllegalArgumentException e) {
                throw fail(sender, Message.SET_INVALID_BLOCKSTATE, e.getMessage());
            }

            double remaining = 100.0 - composition.getChanceSum();
            Message.SET_SUCCESS.send(sender, target.getMine().getName(), blockInput, chance,
                    target.getRegion().getName(), composition.getName(),
                    (remaining >= 0 ? "&a" : "&c") + String.format("%.2f", remaining));
            return Outcome.CHANGED;
        });
    }
}
