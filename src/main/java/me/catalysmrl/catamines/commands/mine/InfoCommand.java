package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.ChatLayout;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.RegionDefinition;
import me.catalysmrl.catamines.model.ResetConditions;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.yaml.Durations;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineState;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.lang.Message;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * {@code /cm info [mine]}: a mine's regions, variants, reset conditions, state and any problems. Without a
 * mine, the one the player is in.
 */
public class InfoCommand extends SubCommand {

    public InfoCommand(CataMines plugin) {
        super(plugin, "info", Message.INFO_USAGE, Message.INFO_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.executes(ctx -> {
            if (sender(ctx) instanceof Player player)
                showHere(player);
            else
                showUsage(sender(ctx));
            return Command.SINGLE_SUCCESS;
        }).then(singleMine().executes(ctx -> {
            show(sender(ctx), mine(ctx));
            return Command.SINGLE_SUCCESS;
        }));
    }

    /** The mine the player is in, or a list to pick from where several overlap. */
    private void showHere(Player player) {
        List<Mine> here = registry().all().stream()
                .filter(mine -> canUse(player, mine.name()) && !regionsAt(player, mine).isEmpty()).toList();
        if (here.isEmpty()) {
            Message.INFO_NOT_IN_MINE.send(player);
            return;
        }
        if (here.size() == 1) {
            show(player, here.getFirst());
            return;
        }
        ChatLayout.header(player, Message.INFO_HERE_HEADER.component(player));
        for (Mine mine : here) {
            player.sendMessage(Message.LIST_ENTRY.component(player, mine.name(),
                            Lang.get().parseName(mine.definition().displayName(), player),
                            Math.round(mine.state().remainingPercent()))
                    .hoverEvent(HoverEvent.showText(Message.LIST_ENTRY_HOVER.component(player, mine.name())))
                    .clickEvent(ClickEvent.runCommand("/cm info " + mine.name())));
        }
        ChatLayout.footer(player);
    }

    /** The regions of {@code mine} the sender is in; none for the console and for a mine with problems. */
    private Set<String> regionsAt(CommandSender sender, Mine mine) {
        if (!(sender instanceof Player player))
            return Set.of();
        try {
            return plugin.getResetter().compile(mine).regions().values().stream()
                    .filter(region -> region.contains(player.getLocation()))
                    .map(CompiledMine.CompiledRegion::name).collect(Collectors.toSet());
        } catch (CompiledMine.CompileException e) {
            return Set.of();
        }
    }

    private void show(CommandSender sender, Mine mine) {
        MineDefinition definition = mine.definition();
        ChatLayout.header(sender, Message.INFO_HEADER.component(sender, mine.name(),
                Lang.get().parseName(definition.displayName(), sender)));

        // Click a region to teleport there
        Set<String> here = regionsAt(sender, mine);
        definition.regions().forEach((name, region) -> sender.sendMessage(Message.INFO_REGION
                .component(sender, name, describe(region), region.world())
                .append(here.contains(name) ? Message.INFO_REGION_HERE.component(sender) : Component.empty())
                .hoverEvent(HoverEvent.showText(
                        Message.INFO_REGION_HOVER.component(sender, name)))
                .clickEvent(ClickEvent.runCommand("/cm tp " + mine.name() + ":" + name))));
        definition.variants().forEach((name, variant) -> {
            Message.INFO_VARIANT.send(sender, name, SetCommand.format(variant.weight()), variant.stepsRoll());
            for (Step step : variant.steps())
                Message.INFO_STEP.send(sender, step.region(), describe(sender, step.content()));
        });

        Message.INFO_RESET.send(sender, describe(sender, definition.reset()));

        MineState state = mine.state();
        long now = System.currentTimeMillis();
        Component next;
        if (mine.isResetting()) {
            next = Message.INFO_TIME_RESETTING.component(sender);
        } else {
            OptionalLong seconds = plugin.getResetScheduler().secondsUntilReset(mine, now);
            next = seconds.isEmpty() ? Message.INFO_TIME_NONE.component(sender)
                    : Message.INFO_TIME_IN.component(sender, Lang.get().time(seconds.getAsLong(), "short", sender));
        }
        Message.INFO_STATE.send(sender, state.remainingBlocks(), state.totalBlocks(),
                Math.round(state.remainingPercent()), next);
        if (definition.variants().size() > 1)
            Message.INFO_NEXT_VARIANT.send(sender, String.join(", ", plugin.getResetter().nextPlan(mine).variants()));

        try {
            plugin.getResetter().compile(mine);
        } catch (CompiledMine.CompileException e) {
            e.problems().forEach(problem -> Message.INFO_PROBLEM.send(sender, problem));
        }
        ChatLayout.footer(sender);
    }

    private static String describe(RegionDefinition region) {
        return switch (region) {
            case RegionDefinition.Cuboid c -> "cuboid " + (Math.abs(c.max().x() - c.min().x()) + 1) + "x"
                    + (Math.abs(c.max().y() - c.min().y()) + 1) + "x" + (Math.abs(c.max().z() - c.min().z()) + 1);
            case RegionDefinition.Ellipsoid e when e.cut() -> "ellipsoid, cut to y " + e.lowestY() + " to " + e.highestY();
            case RegionDefinition.Schematic s -> "schematic " + s.file();
            default -> region.type();
        };
    }

    private static Component describe(CommandSender sender, Step.Content content) {
        return switch (content) {
            case Step.Blocks blocks when blocks.entries().isEmpty() -> Message.INFO_CONTENT_EMPTY.component(sender);
            case Step.Blocks blocks -> Component.text(blocks.entries().stream()
                    .map(e -> SetCommand.format(e.weight()) + " " + e.block())
                    .collect(Collectors.joining(", ")));
            case Step.Pattern pattern -> Message.INFO_CONTENT_PATTERN.component(sender, pattern.pattern());
            case Step.Schematic ignored -> Message.INFO_CONTENT_SCHEMATIC.component(sender);
        };
    }

    private static Component describe(CommandSender sender, ResetConditions reset) {
        List<Component> parts = new ArrayList<>();
        reset.timerOptional().ifPresent(timer -> parts.add(Message.INFO_RESET_TIMER.component(sender, Lang.get().time(timer.toSeconds(), "short", sender))));
        reset.remainingOptional().ifPresent(r ->
                parts.add(Message.INFO_RESET_REMAINING.component(sender, r.toString())));
        return parts.isEmpty() ? Message.INFO_RESET_MANUAL.component(sender)
                : Component.join(JoinConfiguration.commas(true), parts);
    }
}
