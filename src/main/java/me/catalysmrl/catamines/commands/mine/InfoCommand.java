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

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import java.util.stream.Collectors;

/** {@code /cm info <mine>}: regions, variants, reset conditions, state and any problems. */
public class InfoCommand extends SubCommand {

    public InfoCommand(CataMines plugin) {
        super(plugin, "info", Message.INFO_USAGE, Message.INFO_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(singleMine().executes(ctx -> {
            show(sender(ctx), mine(ctx));
            return Command.SINGLE_SUCCESS;
        }));
    }

    private void show(CommandSender sender, Mine mine) {
        MineDefinition definition = mine.definition();
        ChatLayout.header(sender, Message.INFO_HEADER.component(sender, mine.name(),
                Lang.get().parseName(definition.displayName(), sender)));

        // Click a region to teleport there
        definition.regions().forEach((name, region) -> sender.sendMessage(Message.INFO_REGION
                .component(sender, name, describe(region), region.world())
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
