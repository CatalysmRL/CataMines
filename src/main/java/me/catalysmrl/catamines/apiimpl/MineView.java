package me.catalysmrl.catamines.apiimpl;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.api.CataMine;
import me.catalysmrl.catamines.api.ResetCause;
import me.catalysmrl.catamines.api.ResetResult;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.CompletableFuture;

/** {@link CataMine} for other plugins: looks the mine up by name on every call, so it never goes stale. */
public final class MineView implements CataMine {

    private final CataMines plugin;
    private final String name;

    MineView(CataMines plugin, String name) {
        this.plugin = plugin;
        this.name = name;
    }

    /** The view of a mine, for events. */
    public static CataMine of(Mine mine) {
        return new MineView(CataMines.getInstance(), mine.name());
    }

    private Mine mine() {
        return plugin.getMineRegistry().get(name)
                .orElseThrow(() -> new IllegalStateException("mine " + name + " doesn't exist anymore"));
    }

    /** The mine compiled, or null while it has problems (then it contains nothing). */
    private @Nullable CompiledMine compiled() {
        try {
            return plugin.getResetter().compile(mine());
        } catch (CompiledMine.CompileException e) {
            return null;
        }
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public boolean exists() {
        return plugin.getMineRegistry().contains(name);
    }

    @Override
    public String displayName() {
        return mine().definition().displayName();
    }

    @Override
    public Component displayName(@Nullable CommandSender viewer) {
        return Lang.get().parseName(displayName(), viewer);
    }

    @Override
    public List<String> regions() {
        return List.copyOf(mine().definition().regions().keySet());
    }

    @Override
    public boolean contains(Location location) {
        CompiledMine compiled = compiled();
        return compiled != null && location.getWorld() != null && compiled.contains(location);
    }

    @Override
    public Collection<Player> players() {
        CompiledMine compiled = compiled();
        if (compiled == null)
            return List.of();
        return Bukkit.getOnlinePlayers().stream().filter(p -> compiled.contains(p.getLocation()))
                .map(p -> (Player) p).toList();
    }

    @Override
    public long blocksTotal() {
        return mine().state().totalBlocks();
    }

    @Override
    public long blocksLeft() {
        return mine().state().remainingBlocks();
    }

    @Override
    public double percentLeft() {
        return mine().state().remainingPercent();
    }

    @Override
    public OptionalLong secondsUntilReset() {
        return plugin.getResetScheduler().secondsUntilReset(mine(), System.currentTimeMillis());
    }

    @Override
    public Optional<Instant> lastReset() {
        long last = mine().state().lastReset();
        return last == 0 ? Optional.empty() : Optional.of(Instant.ofEpochMilli(last));
    }

    @Override
    public List<String> currentVariants() {
        return List.copyOf(mine().currentPlan().variants());
    }

    @Override
    public List<String> variants() {
        return List.copyOf(mine().definition().variants().keySet());
    }

    @Override
    public boolean isResetting() {
        return mine().isResetting();
    }

    @Override
    public CompletableFuture<ResetResult> reset() {
        return plugin.getResetter().reset(mine(), ResetCause.PLUGIN)
                .thenApply(result -> ResetResult.valueOf(result.name()));
    }

    @Override
    public CompletableFuture<ResetResult> reset(String variant) {
        Mine mine = mine();
        if (!mine.definition().variants().containsKey(variant))
            throw new IllegalArgumentException("mine " + name + " has no variant " + variant);
        return plugin.getResetter().reset(mine, ResetCause.PLUGIN, variant)
                .thenApply(result -> ResetResult.valueOf(result.name()));
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof MineView other && other.name.equals(name);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name);
    }

    @Override
    public String toString() {
        return "CataMine[" + name + "]";
    }
}
