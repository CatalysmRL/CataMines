package me.catalysmrl.catamines.commands.mine;

import com.destroystokyo.paper.ParticleBuilder;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.Vector3;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument;
import me.catalysmrl.catamines.command.target.CommandTarget;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import me.catalysmrl.catamines.worldedit.RegionOutline;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * {@code /cm show <mine[:region]>}: outlines a mine's regions (or one region) with particles for a minute, only for
 * the player, each region in its own color. The same command again hides it.
 */
public class ShowCommand extends SubCommand {

    private static final int SECONDS = 60;
    private static final Color[] COLORS = { Color.AQUA, Color.LIME, Color.ORANGE, Color.FUCHSIA, Color.YELLOW,
            Color.RED, Color.WHITE };

    private record Outline(World world, List<Vector3> points, Color color) {
    }

    private record Showing(String target, BukkitTask task) {
    }

    private final Map<UUID, Showing> showing = new HashMap<>();

    public ShowCommand(CataMines plugin) {
        super(plugin, "show", Message.SHOW_USAGE, Message.SHOW_DESCRIPTION, "highlight");
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(argument(TARGET, new MineTargetArgument(registry(), this, MineTargetArgument.Kind.REGION, false))
                .executes(this::show));
    }

    private int show(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Player player = player(ctx);
        CommandTarget target = ctx.getArgument(TARGET, CommandTarget.class);
        Showing old = showing.remove(player.getUniqueId());
        if (old != null) {
            old.task().cancel();
            if (old.target().equals(target.raw())) {
                Message.SHOW_HIDDEN.send(player);
                return Command.SINGLE_SUCCESS;
            }
        }

        List<Outline> outlines = new ArrayList<>();
        int result = forEachTarget(ctx, (sender, mine, t) -> {
            CompiledMine compiled;
            try {
                compiled = plugin.getResetter().compile(mine);
            } catch (CompiledMine.CompileException e) {
                throw fail(sender, Message.SHOW_FAILED, mine.name(), String.join("; ", e.problems()));
            }
            int i = 0;
            for (CompiledMine.CompiledRegion region : compiled.regions().values()) {
                Color color = COLORS[i++ % COLORS.length];
                if (t.second() == null || t.second().equals(region.name()))
                    outlines.add(new Outline(BukkitAdapter.adapt(region.world()), RegionOutline.of(region.region()), color));
            }
            if (outlines.isEmpty())
                throw fail(sender, Message.INVALID_TARGET, t.raw());
            return mine.definition();
        });
        if (outlines.isEmpty())
            return result;

        int[] runs = { 0 };
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            Showing current = showing.get(player.getUniqueId());
            if (!player.isOnline() || ++runs[0] > SECONDS * 2) {
                if (current != null && current.target().equals(target.raw()))
                    showing.remove(player.getUniqueId()).task().cancel();
                return;
            }
            for (Outline outline : outlines) {
                if (!outline.world().equals(player.getWorld()))
                    continue;
                ParticleBuilder particle = new ParticleBuilder(Particle.DUST).receivers(player).force(true)
                        .color(outline.color(), 1.2f);
                for (Vector3 p : outline.points())
                    particle.location(outline.world(), p.x(), p.y(), p.z()).spawn();
            }
        }, 0, 10);
        showing.put(player.getUniqueId(), new Showing(target.raw(), task));
        Message.SHOW_SHOWN.send(player, target.raw(), String.valueOf(SECONDS));
        return result;
    }
}
