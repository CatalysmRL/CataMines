package me.catalysmrl.catamines.model;

import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * The {@code settings:} section of a mine (or of {@code mine-defaults}). Every field may be null: "not set here",
 * filled in from {@code mine-defaults} and then {@link #BUILT_IN} by {@link #orElse}.
 *
 * @param resetTeleport         where players stuck in freshly placed blocks go
 * @param resetTeleportLocation target for {@link ResetTeleport#LOCATION}
 * @param dropsTo               where block drops end up
 * @param breakRequires         conditions (rule syntax) that must all hold to break mine blocks
 * @param breakDenied           message when a break is denied; empty = explicitly none
 * @param warnings              chat countdown before a timer reset
 * @param warningTimes          how long before the reset the countdown messages come
 * @param resetMessage          a message after each reset
 * @param actionbar             a reset countdown in the action bar (only for mines with a timer)
 * @param broadcastDistance     players inside the mine or within this many blocks get these messages
 * @param warningText           own text for the warnings instead of the language file's
 * @param resetText             own text for the reset message instead of the language file's
 * @param actionbarText         own text for the action bar instead of the language file's
 */
public record MineSettings(@Nullable ResetTeleport resetTeleport, @Nullable Position resetTeleportLocation,
        @Nullable DropsTo dropsTo, @Nullable List<String> breakRequires, @Nullable String breakDenied,
        @Nullable Boolean warnings, @Nullable List<Duration> warningTimes, @Nullable Boolean resetMessage,
        @Nullable Boolean actionbar, @Nullable Double broadcastDistance, @Nullable String warningText,
        @Nullable String resetText, @Nullable String actionbarText) {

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

    /** Nothing set: everything comes from {@code mine-defaults} or the built-in defaults. */
    public static final MineSettings NONE = new MineSettings(null, null, null, null, null, null, null, null, null,
            null, null, null, null);

    /**
     * What applies when neither the mine nor {@code mine-defaults} set something. Messages are off, so a new mine
     * doesn't start broadcasting; texts come from the language files.
     */
    public static final MineSettings BUILT_IN = new MineSettings(ResetTeleport.TOP, null, DropsTo.GROUND, List.of(),
            "", false, List.of(Duration.ofSeconds(60), Duration.ofSeconds(20), Duration.ofSeconds(5)),
            false, false, 5.0, null, null, null);

    public MineSettings {
        breakRequires = breakRequires == null ? null : List.copyOf(breakRequires);
        warningTimes = warningTimes == null ? null : List.copyOf(warningTimes);
    }

    /** These settings, with what isn't set here taken from {@code fallback}. */
    public MineSettings orElse(MineSettings fallback) {
        return new MineSettings(
                or(resetTeleport, fallback.resetTeleport),
                or(resetTeleportLocation, fallback.resetTeleportLocation),
                or(dropsTo, fallback.dropsTo),
                or(breakRequires, fallback.breakRequires),
                or(breakDenied, fallback.breakDenied),
                or(warnings, fallback.warnings),
                or(warningTimes, fallback.warningTimes),
                or(resetMessage, fallback.resetMessage),
                or(actionbar, fallback.actionbar),
                or(broadcastDistance, fallback.broadcastDistance),
                or(warningText, fallback.warningText),
                or(resetText, fallback.resetText),
                or(actionbarText, fallback.actionbarText));
    }

    // ---- Copies with one setting changed (null = not set here, use mine-defaults) ----

    public MineSettings withResetTeleport(@Nullable ResetTeleport mode, @Nullable Position location) {
        return new MineSettings(mode, location, dropsTo, breakRequires, breakDenied, warnings, warningTimes,
                resetMessage, actionbar, broadcastDistance, warningText, resetText, actionbarText);
    }

    public MineSettings withDropsTo(@Nullable DropsTo dropsTo) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied, warnings,
                warningTimes, resetMessage, actionbar, broadcastDistance, warningText, resetText, actionbarText);
    }

    public MineSettings withWarnings(@Nullable Boolean warnings) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied, warnings,
                warningTimes, resetMessage, actionbar, broadcastDistance, warningText, resetText, actionbarText);
    }

    public MineSettings withWarningTimes(@Nullable List<Duration> warningTimes) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied, warnings,
                warningTimes, resetMessage, actionbar, broadcastDistance, warningText, resetText, actionbarText);
    }

    public MineSettings withResetMessage(@Nullable Boolean resetMessage) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied, warnings,
                warningTimes, resetMessage, actionbar, broadcastDistance, warningText, resetText, actionbarText);
    }

    public MineSettings withActionbar(@Nullable Boolean actionbar) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied, warnings,
                warningTimes, resetMessage, actionbar, broadcastDistance, warningText, resetText, actionbarText);
    }

    public MineSettings withBroadcastDistance(@Nullable Double broadcastDistance) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied, warnings,
                warningTimes, resetMessage, actionbar, broadcastDistance, warningText, resetText, actionbarText);
    }

    private static <T> @Nullable T or(@Nullable T value, @Nullable T fallback) {
        return value != null ? value : fallback;
    }

    /** The denied message, or null if none. Use on resolved settings. */
    public @Nullable String activeBreakDenied() {
        return breakDenied == null || breakDenied.isEmpty() ? null : breakDenied;
    }

    public List<String> breakRequiresOrEmpty() {
        return breakRequires == null ? List.of() : breakRequires;
    }

    /** Use on resolved settings: whether a switch is on. */
    public static boolean on(@Nullable Boolean value) {
        return Boolean.TRUE.equals(value);
    }
}
