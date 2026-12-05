package me.catalysmrl.catamines.rules;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.engine.rules.Expression;
import me.catalysmrl.catamines.engine.rules.LineParser;
import me.catalysmrl.catamines.runtime.Variables;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.UUID;

/** Variables ({@code setvar}, {@code addvar}, {@code delvar}) and comparisons ({@code compare}). */
final class VariableComponents {

    private static final String[] VAR = { "var", "variable" };
    private static final String[] VALUE = { "value", "val", "v" };
    private static final String[] AMOUNT = { "amount", "a" };
    private static final String[] EXPRESSION = { "v", "value" };

    private VariableComponents() {
    }

    static void register(RuleRegistry registry) {
        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                Variables.Ref ref = Variables.parse(args.raw(VAR));
                UUID player = ctx.playerId(target);
                if (ref.scope().perPlayer() && player == null)
                    return;
                variables().set(ref, ctx.mine().name(), player, value(ctx, target, args.raw(VALUE)));
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("var", "variable", "value", "val", "v"));
                args.require(VAR);
                args.require(VALUE);
                checkVariable(args);
            }
        }, "setvar", "setvariable");

        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                Variables.Ref ref = Variables.parse(args.raw(VAR));
                UUID player = ctx.playerId(target);
                if (ref.scope().perPlayer() && player == null)
                    return;
                double amount = args.has(AMOUNT) ? args.number(ctx, target, 0, AMOUNT) : 1;
                Object current = Expression.value(String.valueOf(variables().get(ref, ctx.mine().name(), player)));
                double old = current instanceof Double d ? d : 0; // not set or text: start at 0
                variables().set(ref, ctx.mine().name(), player, Expression.format(old + amount));
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("var", "variable", "amount", "a"));
                args.require(VAR);
                checkVariable(args);
                String amount = args.raw(AMOUNT);
                if (amount != null && !amount.contains("<") && !amount.contains("%"))
                    args.requireNumber(-Double.MAX_VALUE, Double.MAX_VALUE, AMOUNT);
                else
                    args.requireExpression(false, AMOUNT);
            }
        }, "addvar", "addvariable", "variableadd");

        registry.registerAction(new RuleComponents.Action() {
            @Override
            public void run(RuleContext ctx, RuleContext.Target target, Args args) {
                Variables.Ref ref = Variables.parse(args.raw(VAR));
                if (ref.scope().perPlayer() && "true".equalsIgnoreCase(args.raw("all"))) {
                    variables().clearAllPlayers(ref, ctx.mine().name());
                    return;
                }
                UUID player = ctx.playerId(target);
                if (ref.scope().perPlayer() && player == null)
                    return;
                variables().set(ref, ctx.mine().name(), player, null);
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of("var", "variable", "all"));
                args.require(VAR);
                Variables.Ref ref = checkVariable(args);
                String all = args.raw("all");
                if (all != null && !all.equalsIgnoreCase("true") && !all.equalsIgnoreCase("false"))
                    throw new IllegalArgumentException("'all' must be true or false");
                if ("true".equalsIgnoreCase(all) && !ref.scope().perPlayer())
                    throw new IllegalArgumentException("'all' is for player. and mine.player. variables");
            }
        }, "delvar", "unsetvar", "delvariable");

        registry.registerCondition(new RuleComponents.Condition() {
            @Override
            public boolean test(RuleContext ctx, @Nullable RuleContext.Target target, Args args) {
                try {
                    return Expression.parse(args.raw(EXPRESSION)).test(placeholder -> ctx.resolve(placeholder, target));
                } catch (Expression.ExpressionException e) {
                    return false; // like math on a placeholder that isn't a number
                }
            }

            @Override
            public void validate(Args args) {
                args.allowOnly(Set.of(EXPRESSION));
                args.require(EXPRESSION);
                args.requireExpression(true, EXPRESSION);
            }
        }, LineParser.COMPARE, "check");
    }

    /**
     * What {@code setvar} stores: the result if the value is math or a comparison ({@code <var.mine.x> + 5}),
     * else the text with placeholders filled in.
     */
    private static String value(RuleContext ctx, RuleContext.Target target, String raw) {
        try {
            return Expression.text(Expression.parse(raw).evaluate(placeholder -> ctx.resolve(placeholder, target)));
        } catch (Expression.ExpressionException e) {
            return ctx.resolve(raw, target);
        }
    }

    private static Variables.Ref checkVariable(Args args) {
        return Variables.parse(args.raw(VAR));
    }

    private static Variables variables() {
        return CataMines.getInstance().getVariables();
    }
}
