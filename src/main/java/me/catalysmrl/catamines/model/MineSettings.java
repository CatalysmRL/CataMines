package me.catalysmrl.catamines.model;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * The {@code settings:} section of a mine (or of {@code mine-defaults}). Every field may be null: "not set here",
 * filled in from {@code mine-defaults} and then {@link #BUILT_IN} by {@link #orElse}.
 *
 * @param resetTeleport         where players stuck in freshly placed blocks go
 * @param resetTeleportLocation target for {@link ResetTeleport#LOCATION}
 * @param dropsTo               where block drops end up
 * @param actionbar             a reset timer shown to players near the mine; {@link Actionbar#OFF} = explicitly off
 * @param breakRequires         conditions (rule syntax) that must all hold to break mine blocks
 * @param breakDenied           message when a break is denied; empty = explicitly none
 */
public record MineSettings(@Nullable ResetTeleport resetTeleport, @Nullable Position resetTeleportLocation,
        @Nullable DropsTo dropsTo, @Nullable Actionbar actionbar, @Nullable List<String> breakRequires,
        @Nullable String breakDenied) {

    public enum ResetTeleport {
        /** On top of the region they're stuck in. */
        TOP,
        /** Leave them where they are. */
        NONE,
        /** To {@code reset-teleport-location}. */
        LOCATION
    }

    public enum DropsTo {
        GROUND,
        /** Into the player's inventory; what doesn't fit drops on the ground. */
        INVENTORY
    }

    public record Position(String world, double x, double y, double z, float yaw, float pitch) {
        public Position {
            Objects.requireNonNull(world);
        }
    }

    /** @param distance shown within this many blocks of the mine (see {@code @playersNearMine}) */
    public record Actionbar(double distance, String text) {

        /** {@code actionbar: off}: no action bar, even if {@code mine-defaults} has one. */
        public static final Actionbar OFF = new Actionbar(0, "");

        public Actionbar {
            Objects.requireNonNull(text);
        }

        public boolean isOff() {
            return this.equals(OFF);
        }
    }

    /** Nothing set: everything comes from {@code mine-defaults} or the built-in defaults. */
    public static final MineSettings NONE = new MineSettings(null, null, null, null, null, null);

    /** What applies when neither the mine nor {@code mine-defaults} set something. */
    public static final MineSettings BUILT_IN = new MineSettings(ResetTeleport.TOP, null, DropsTo.GROUND,
            Actionbar.OFF, List.of(), "");

    public MineSettings {
        breakRequires = breakRequires == null ? null : List.copyOf(breakRequires);
    }

    /** These settings, with what isn't set here taken from {@code fallback}. */
    public MineSettings orElse(MineSettings fallback) {
        return new MineSettings(
                resetTeleport != null ? resetTeleport : fallback.resetTeleport,
                resetTeleportLocation != null ? resetTeleportLocation : fallback.resetTeleportLocation,
                dropsTo != null ? dropsTo : fallback.dropsTo,
                actionbar != null ? actionbar : fallback.actionbar,
                breakRequires != null ? breakRequires : fallback.breakRequires,
                breakDenied != null ? breakDenied : fallback.breakDenied);
    }

    /** The action bar to show, or null if off. Use on resolved settings. */
    public @Nullable Actionbar activeActionbar() {
        return actionbar == null || actionbar.isOff() ? null : actionbar;
    }

    /** The denied message, or null if none. Use on resolved settings. */
    public @Nullable String activeBreakDenied() {
        return breakDenied == null || breakDenied.isEmpty() ? null : breakDenied;
    }

    public List<String> breakRequiresOrEmpty() {
        return breakRequires == null ? List.of() : breakRequires;
    }
}
