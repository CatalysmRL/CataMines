package me.catalysmrl.catamines.commands.generic;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.ChatLayout;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.items.ItemLibrary;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.utils.ItemDrops;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

/**
 * {@code /cm item save|give|list|delete}: the item library. Saved items are used in mine files as {@code "@name"}.
 */
public class ItemCommand extends SubCommand {

    public ItemCommand(CataMines plugin) {
        super(plugin, "item", Message.ITEM_USAGE, Message.ITEM_DESCRIPTION, "items");
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(Commands.literal("list").executes(ctx -> list(ctx, 1))
                        .then(argument("page", IntegerArgumentType.integer(1))
                                .executes(ctx -> list(ctx, IntegerArgumentType.getInteger(ctx, "page")))))
                .then(Commands.literal("save").then(argument("name", StringArgumentType.word())
                        .suggests((ctx, builder) -> suggestNames(builder))
                        .executes(this::save)))
                .then(Commands.literal("give").then(name()
                        .executes(ctx -> give(ctx, List.of(player(ctx)), 1))
                        .then(argument("players", ArgumentTypes.players())
                                .executes(ctx -> give(ctx, targets(ctx), 1))
                                .then(argument("amount", IntegerArgumentType.integer(1, 6400))
                                        .executes(ctx -> give(ctx, targets(ctx),
                                                IntegerArgumentType.getInteger(ctx, "amount")))))))
                .then(Commands.literal("delete").then(name().executes(this::delete)));
    }

    private RequiredArgumentBuilder<CommandSourceStack, String> name() {
        return argument("name", StringArgumentType.word()).suggests((ctx, builder) -> suggestNames(builder));
    }

    private CompletableFuture<Suggestions> suggestNames(
            SuggestionsBuilder builder) {
        String partial = builder.getRemainingLowerCase();
        library().names().stream().filter(name -> name.startsWith(partial)).forEach(builder::suggest);
        return builder.buildFuture();
    }

    private static final int PER_PAGE = 10;

    private int list(CommandContext<CommandSourceStack> ctx, int page) {
        CommandSender sender = sender(ctx);
        if (library().names().isEmpty()) {
            Message.ITEM_LIST_EMPTY.send(sender);
            return Command.SINGLE_SUCCESS;
        }
        List<Component> entries = new ArrayList<>();
        for (String name : library().names()) {
            String item = library().get(name).display();
            Component entry = Message.ITEM_LIST_ENTRY.component(sender, name,
                    item.length() > 40 ? item.substring(0, 37) + "..." : item)
                    .clickEvent(ClickEvent.suggestCommand("/cm item give " + name + " "));
            try {
                // Hover: the item itself
                entry = entry.hoverEvent(library().create(ItemLibrary.PREFIX + name).asHoverEvent());
            } catch (IllegalArgumentException ignored) {
            }
            entries.add(entry);
        }
        ChatLayout.paged(sender, Message.ITEM_LIST_HEADER.component(sender,
                entries.size()), entries, page, PER_PAGE, "/cm item list");
        library().problems().forEach(problem -> Message.RELOAD_PROBLEM.send(sender, problem));
        return Command.SINGLE_SUCCESS;
    }

    private int save(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Player player = player(ctx);
        String name = StringArgumentType.getString(ctx, "name").toLowerCase(Locale.ROOT);
        if (!ItemLibrary.NAME.matcher(name).matches())
            throw fail(player, Message.ITEM_INVALID_NAME, name);
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType().isAir())
            throw fail(player, Message.ITEM_EMPTY_HAND);
        boolean replaced = library().get(name) != null;
        try {
            library().save(name, hand);
        } catch (IOException | IllegalArgumentException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not save library item " + name, e);
            throw fail(player, Message.COMMAND_ERROR, name);
        }
        recompile();
        (replaced ? Message.ITEM_REPLACED : Message.ITEM_SAVED).send(player, name);
        return Command.SINGLE_SUCCESS;
    }

    private int give(CommandContext<CommandSourceStack> ctx, List<Player> targets, int amount) throws CommandSyntaxException {
        String name = StringArgumentType.getString(ctx, "name");
        ItemStack item;
        try {
            item = library().create(ItemLibrary.PREFIX + name);
        } catch (IllegalArgumentException e) {
            throw fail(sender(ctx), Message.ITEM_NOT_FOUND, name);
        }
        if (targets.isEmpty())
            return 0;
        for (Player target : targets) {
            int left = amount;
            while (left > 0) {
                ItemStack stack = item.clone();
                stack.setAmount(Math.min(left, Math.max(1, item.getMaxStackSize())));
                left -= stack.getAmount();
                target.getInventory().addItem(stack).values()
                        .forEach(leftover -> ItemDrops.drop(target.getLocation().add(0, 0.5, 0), leftover));
            }
        }
        Message.ITEM_GIVEN.send(sender(ctx), amount, name, targets.size() <= 5
                ? String.join(", ", targets.stream().map(Player::getName).toList()) : targets.size() + " players");
        return Command.SINGLE_SUCCESS;
    }

    private int delete(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String name = StringArgumentType.getString(ctx, "name").toLowerCase(Locale.ROOT);
        try {
            if (!library().delete(name))
                throw fail(sender(ctx), Message.ITEM_NOT_FOUND, name);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not delete library item " + name, e);
            throw fail(sender(ctx), Message.COMMAND_ERROR, name);
        }
        recompile();
        Message.ITEM_DELETED.send(sender(ctx), name);
        return Command.SINGLE_SUCCESS;
    }

    /** Mines resolve library items when they're compiled, so they pick up the change. */
    private void recompile() {
        plugin.getResetter().clearCache();
        plugin.getResetter().warmUp(registry().all());
    }

    private ItemLibrary library() {
        return plugin.getItemLibrary();
    }

    private static List<Player> targets(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return ctx.getArgument("players", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource());
    }
}
