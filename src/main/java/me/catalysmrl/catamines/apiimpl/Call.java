package me.catalysmrl.catamines.apiimpl;

import me.catalysmrl.catamines.api.CataMine;
import me.catalysmrl.catamines.api.rules.RuleCall;
import me.catalysmrl.catamines.api.rules.RuleTarget;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.rules.Args;
import me.catalysmrl.catamines.rules.RuleContext;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/** {@link RuleCall}: a rule line running, for another plugin's action, condition, targeter or placeholder. */
final class Call extends Arguments implements RuleCall {

    private final RuleContext ctx;
    private final RuleContext.@Nullable Target target;

    Call(RuleContext ctx, RuleContext.@Nullable Target target, Args args) {
        super(args);
        this.ctx = ctx;
        this.target = target;
    }

    /** For placeholders: no arguments. */
    Call(RuleContext ctx, RuleContext.@Nullable Target target) {
        this(ctx, target, new Args(Map.of()));
    }

    static RuleContext.Target internal(RuleTarget target) {
        return new RuleContext.Target(target.player(), target.location());
    }

    @Override
    public CataMine mine() {
        return MineView.of(ctx.mine());
    }

    @Override
    public String trigger() {
        return ctx.trigger();
    }

    @Override
    public @Nullable Player triggerPlayer() {
        return ctx.player();
    }

    @Override
    public Location location() {
        return ctx.location();
    }

    @Override
    public @Nullable Block block() {
        return ctx.eventBlock();
    }

    @Override
    public @Nullable String variant() {
        return ctx.variant();
    }

    @Override
    public @Nullable Event event() {
        return ctx.event();
    }

    @Override
    public @Nullable RuleTarget target() {
        return target == null ? null : new RuleTarget(target.player(), target.location());
    }

    @Override
    public @Nullable String text(String... names) {
        return args.text(ctx, target, names);
    }

    @Override
    public @Nullable Component message(String... names) {
        String message = args.message(ctx, target, names);
        Player viewer = target != null && target.player() != null ? target.player() : ctx.player();
        return message == null ? null : Lang.get().parseResolved(message, viewer);
    }

    @Override
    public double number(double fallback, String... names) {
        return args.number(ctx, target, fallback, names);
    }

    @Override
    public String resolve(String text) {
        return ctx.resolve(text, target);
    }
}
