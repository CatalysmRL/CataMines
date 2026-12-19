package me.catalysmrl.catamines.apiimpl;

import me.catalysmrl.catamines.api.rules.RuleArguments;
import me.catalysmrl.catamines.rules.Args;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/** {@link RuleArguments} over the plugin's {@link Args}. */
class Arguments implements RuleArguments {

    final Args args;

    Arguments(Args args) {
        this.args = args;
    }

    @Override
    public @Nullable String raw(String... names) {
        return args.raw(names);
    }

    @Override
    public boolean has(String... names) {
        return args.has(names);
    }

    @Override
    public void require(String... names) {
        args.require(names);
    }

    @Override
    public void requireNumber(double min, double max, String... names) {
        args.requireNumber(min, max, names);
    }

    @Override
    public void allowOnly(Set<String> allowed) {
        args.allowOnly(allowed);
    }
}
