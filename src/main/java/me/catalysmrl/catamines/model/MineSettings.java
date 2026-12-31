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
 * @param breakDeniedDisplay    where that message is shown
 * @param breakDeniedCooldown   how long a player doesn't get it again after seeing it; zero = on every denied break
 * @param warnings              chat countdown before a timer reset
 * @param warningTimes          how long before the reset the countdown messages come
 * @param resetMessage          a message after each reset
 * @param countdown             a countdown to the next reset, in the action bar or a boss bar (only for mines with
 *                              a timer)
 * @param messagesTo            who gets the warnings and the reset message: a targeter, like {@code @playersNearMine{d=5}}
 * @param countdownTo           who sees the countdown (action bar, boss bar), a targeter; also decides which mine is
 *                              "near" a player for placeholders without a mine name
 * @param warningText           own text for the warnings instead of the language file's
 * @param resetText             own text for the reset message instead of the language file's
 * @param countdownText         own text for the countdown instead of the language file's
 * @param bossbarColor          the color of the countdown's boss bar
 * @param bossbarStyle          whether that bar is solid or has notches
 * @param hitDisplay            how the hits left of a block with {@code hits:} are shown
 * @param hitText               own text for that display instead of the language file's
 * @param hitRange              players this close to a damaged block see its hits left too, not only the players
 *                              hitting it; null = only them
 * @param xp                    the experience mine blocks drop (block entries can set their own)
 * @param dropMultiplier        math (with placeholders) the item drops of mine blocks are multiplied by; null = 1
 * @param fullInventory         {@code drops-to: inventory}: what happens to drops that don't fit
 * @param fullInventoryText     own text for the full inventory warning instead of the language file's; empty = none
 * @param glowRange             how close players must be to a glowing block to see its glow, in blocks
 * @param glowInMine            only players inside the mine see the glowing blocks
 * @param glowLimit             how many of the mine's glowing blocks a player sees at most, the nearest ones
 * @param resetStyle            how a reset fills the mine: at once, or a slice at a time
 * @param resetTime             how long a reset that isn't instant takes
 * @param regenerate            what happens to a mined block until the next reset: stays gone, or a new one comes
 *                              right away or after a time (steps can set their own)
 * @param regenerateBlock       which block comes back: a new pick from the step, or the same block
 * @param regeneratePlaceholder a block shown while a mined block grows back (not with instant); {@code none} for
 *                              none
 * @param defaultDrops          whether the drops of {@code mine-defaults} drop here too
 */
public record MineSettings(@Nullable ResetTeleport resetTeleport, @Nullable Position resetTeleportLocation,
        @Nullable DropsTo dropsTo, @Nullable List<String> breakRequires, @Nullable String breakDenied,
        @Nullable DeniedDisplay breakDeniedDisplay, @Nullable Duration breakDeniedCooldown,
        @Nullable Boolean warnings, @Nullable List<Duration> warningTimes, @Nullable Boolean resetMessage,
        @Nullable Countdown countdown, @Nullable String messagesTo, @Nullable String countdownTo,
        @Nullable String warningText,
        @Nullable String resetText, @Nullable String countdownText, @Nullable BarColor bossbarColor,
        @Nullable BarStyle bossbarStyle, @Nullable HitDisplay hitDisplay,
        @Nullable String hitText, @Nullable Double hitRange, @Nullable Xp xp, @Nullable String dropMultiplier,
        @Nullable FullInventory fullInventory, @Nullable String fullInventoryText, @Nullable Double glowRange,
        @Nullable Boolean glowInMine, @Nullable Integer glowLimit, @Nullable ResetStyle resetStyle, @Nullable Duration resetTime,
        @Nullable Regenerate regenerate, @Nullable Regenerate.Block regenerateBlock,
        @Nullable String regeneratePlaceholder, @Nullable Boolean defaultDrops) {

    /** How a reset fills the mine: all at once, or a slice at a time over {@code reset-time}. */
    public enum ResetStyle {
        /** Everything at once. */
        INSTANT,
        /** From the bottom up, one layer at a time. Players standing in it are lifted. */
        RISING,
        /** From the top down. */
        FALLING,
        /** From the north side to the south side. */
        FROM_NORTH,
        FROM_EAST,
        FROM_SOUTH,
        FROM_WEST,
        /** From the middle of the mine outwards, in growing shells. */
        OUTWARD,
        /** From the outside of the mine in to its middle. */
        INWARD,
        /** Block by block in random order. */
        RANDOM
    }

    /** Where the message for a denied break is shown. */
    public enum DeniedDisplay {
        CHAT,
        /** Above the hotbar. */
        ACTIONBAR,
        /** The smaller title line in the middle of the screen. */
        SUBTITLE
    }

    public enum HitDisplay {
        /** Floating text at the block, only for the player hitting it. */
        TEXT,
        /** A boss bar for the player hitting it. */
        BOSSBAR,
        /** The action bar of the player hitting it. */
        ACTIONBAR,
        /** Only the cracks. */
        NONE
    }

    public enum Countdown {
        /** Above the hotbar. */
        ACTIONBAR,
        /** A boss bar that empties as the reset gets closer. */
        BOSSBAR,
        NONE
    }

    /** The colors of boss bars, named like in Minecraft. */
    public enum BarColor {
        PINK, BLUE, RED, GREEN, YELLOW, PURPLE, WHITE
    }

    /** A solid boss bar, or one with this many notches. */
    public enum BarStyle {
        PROGRESS, NOTCHED_6, NOTCHED_10, NOTCHED_12, NOTCHED_20
    }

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

    public enum FullInventory {
        /** What doesn't fit drops on the ground, for anyone to pick up. */
        DROP,
        /** What doesn't fit drops on the ground, and only this player can pick it up. */
        OWNED,
        /** Mine blocks can't be broken while the inventory has no free slot. */
        STOP
    }

    public record Position(String world, double x, double y, double z, float yaw, float pitch) {
        public Position {
            Objects.requireNonNull(world);
        }
    }

    /** Who gets the messages and the countdown unless set: players in the mine or within 5 blocks of it. */
    public static final String NEAR_DEFAULT = "@playersNearMine{d=5}";

    public static final double DEFAULT_GLOW_RANGE = 64;
    public static final int DEFAULT_GLOW_LIMIT = 500;
    /** So many outlines cost the players a lot of FPS. */
    public static final int MAX_GLOW_LIMIT = 5000;

    /** {@code @playersNearMine{d=<distance>}}: players in the mine or within this many blocks of it. */
    public static String near(double distance) {
        String d = distance == Math.rint(distance) && Math.abs(distance) < 1e15 ? String.valueOf((long) distance)
                : String.valueOf(distance);
        return "@playersNearMine{d=" + d + "}";
    }

    /** Nothing set: everything comes from {@code mine-defaults} or the built-in defaults. */
    public static final MineSettings NONE = new MineSettings(null, null, null, null, null, null, null, null, null, null, null, null,
            null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);

    /**
     * What applies when neither the mine nor {@code mine-defaults} set something. Messages are off, so a new mine
     * doesn't start broadcasting; texts come from the language files.
     */
    public static final MineSettings BUILT_IN = new MineSettings(ResetTeleport.TOP, null, DropsTo.GROUND, List.of(),
            "", DeniedDisplay.CHAT, Duration.ofSeconds(3), false, List.of(Duration.ofSeconds(60), Duration.ofSeconds(20), Duration.ofSeconds(5)),
            false, Countdown.NONE, NEAR_DEFAULT, NEAR_DEFAULT, null, null, null,
            BarColor.GREEN, BarStyle.PROGRESS, HitDisplay.TEXT, null, null, Xp.VANILLA, null,
            FullInventory.DROP, null, DEFAULT_GLOW_RANGE, false, DEFAULT_GLOW_LIMIT, ResetStyle.INSTANT, Duration.ofSeconds(3), Regenerate.NONE,
            Regenerate.Block.ROLL, Regenerate.NO_PLACEHOLDER, true);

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
                or(breakDeniedDisplay, fallback.breakDeniedDisplay),
                or(breakDeniedCooldown, fallback.breakDeniedCooldown),
                or(warnings, fallback.warnings),
                or(warningTimes, fallback.warningTimes),
                or(resetMessage, fallback.resetMessage),
                or(countdown, fallback.countdown),
                or(messagesTo, fallback.messagesTo),
                or(countdownTo, fallback.countdownTo),
                or(warningText, fallback.warningText),
                or(resetText, fallback.resetText),
                or(countdownText, fallback.countdownText),
                or(bossbarColor, fallback.bossbarColor),
                or(bossbarStyle, fallback.bossbarStyle),
                or(hitDisplay, fallback.hitDisplay),
                or(hitText, fallback.hitText),
                or(hitRange, fallback.hitRange),
                or(xp, fallback.xp),
                or(dropMultiplier, fallback.dropMultiplier),
                or(fullInventory, fallback.fullInventory),
                or(fullInventoryText, fallback.fullInventoryText),
                or(glowRange, fallback.glowRange),
                or(glowInMine, fallback.glowInMine),
                or(glowLimit, fallback.glowLimit),
                or(resetStyle, fallback.resetStyle),
                or(resetTime, fallback.resetTime),
                or(regenerate, fallback.regenerate),
                or(regenerateBlock, fallback.regenerateBlock),
                or(regeneratePlaceholder, fallback.regeneratePlaceholder),
                or(defaultDrops, fallback.defaultDrops));
    }

    // ---- Copies with one setting changed (null = not set here, use mine-defaults) ----

    public MineSettings withResetTeleport(@Nullable ResetTeleport mode, @Nullable Position location) {
        return new MineSettings(mode, location, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings, warningTimes,
                resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText,
                bossbarColor, bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory,
                fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime, regenerate,
                regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    public MineSettings withDropsTo(@Nullable DropsTo dropsTo) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings,
                warningTimes, resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText,
                bossbarColor, bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory,
                fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime, regenerate,
                regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    public MineSettings withBreakRequires(@Nullable List<String> breakRequires) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings,
                warningTimes, resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText,
                bossbarColor, bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory,
                fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime, regenerate,
                regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    public MineSettings withBreakDenied(@Nullable String breakDenied) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings,
                warningTimes, resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText,
                bossbarColor, bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory,
                fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime, regenerate,
                regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    public MineSettings withWarnings(@Nullable Boolean warnings) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings,
                warningTimes, resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText,
                bossbarColor, bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory,
                fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime, regenerate,
                regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    public MineSettings withWarningTimes(@Nullable List<Duration> warningTimes) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings,
                warningTimes, resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText,
                bossbarColor, bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory,
                fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime, regenerate,
                regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    public MineSettings withResetMessage(@Nullable Boolean resetMessage) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings,
                warningTimes, resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText,
                bossbarColor, bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory,
                fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime, regenerate,
                regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    public MineSettings withCountdown(@Nullable Countdown countdown) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings,
                warningTimes, resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText,
                bossbarColor, bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory,
                fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime, regenerate,
                regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    public MineSettings withMessagesTo(@Nullable String messagesTo) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings,
                warningTimes, resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText,
                bossbarColor, bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory,
                fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime, regenerate,
                regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    public MineSettings withCountdownTo(@Nullable String countdownTo) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings,
                warningTimes, resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText,
                bossbarColor, bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory,
                fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime, regenerate,
                regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    /** The look of the countdown's boss bar. */
    public MineSettings withBossbar(@Nullable BarColor bossbarColor, @Nullable BarStyle bossbarStyle) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings,
                warningTimes, resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText,
                bossbarColor, bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory,
                fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime, regenerate,
                regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    public MineSettings withHitDisplay(@Nullable HitDisplay hitDisplay) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings,
                warningTimes, resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText,
                bossbarColor, bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory,
                fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime, regenerate,
                regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    public MineSettings withHitRange(@Nullable Double hitRange) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings,
                warningTimes, resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText,
                bossbarColor, bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory,
                fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime, regenerate,
                regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    /**
     * One of the own texts: {@code warning-text}, {@code reset-text}, {@code countdown-text}, {@code hit-text} or
     * {@code full-inventory-text}; null for the language file's.
     */
    public MineSettings withText(String key, @Nullable String text) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings,
                warningTimes, resetMessage, countdown, messagesTo, countdownTo,
                key.equals("warning-text") ? text : warningText, key.equals("reset-text") ? text : resetText,
                key.equals("countdown-text") ? text : countdownText, bossbarColor, bossbarStyle, hitDisplay,
                key.equals("hit-text") ? text : hitText, hitRange, xp, dropMultiplier, fullInventory,
                key.equals("full-inventory-text") ? text : fullInventoryText, glowRange, glowInMine, glowLimit,
                resetStyle, resetTime, regenerate, regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    /** The own text of {@link #withText}'s keys; null for the language file's. */
    public @Nullable String text(String key) {
        return switch (key) {
            case "warning-text" -> warningText;
            case "reset-text" -> resetText;
            case "countdown-text" -> countdownText;
            case "hit-text" -> hitText;
            case "full-inventory-text" -> fullInventoryText;
            default -> throw new IllegalArgumentException(key);
        };
    }

    public MineSettings withXp(@Nullable Xp xp) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings,
                warningTimes, resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText,
                bossbarColor, bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory,
                fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime, regenerate,
                regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    public MineSettings withDropMultiplier(@Nullable String dropMultiplier) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings,
                warningTimes, resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText,
                bossbarColor, bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory,
                fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime, regenerate,
                regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    public MineSettings withFullInventory(@Nullable FullInventory fullInventory) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings,
                warningTimes, resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText,
                bossbarColor, bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory,
                fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime, regenerate,
                regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    public MineSettings withBreakDeniedDisplay(@Nullable DeniedDisplay breakDeniedDisplay) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings,
                warningTimes, resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText,
                bossbarColor, bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory,
                fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime, regenerate,
                regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    public MineSettings withBreakDeniedCooldown(@Nullable Duration breakDeniedCooldown) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings,
                warningTimes, resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText,
                bossbarColor, bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory,
                fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime, regenerate,
                regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    public MineSettings withGlow(@Nullable Double glowRange, @Nullable Boolean glowInMine) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings,
                warningTimes, resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText,
                bossbarColor, bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory,
                fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime, regenerate,
                regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    public MineSettings withGlowLimit(@Nullable Integer glowLimit) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings,
                warningTimes, resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText,
                bossbarColor, bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory,
                fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime, regenerate,
                regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    public MineSettings withReset(@Nullable ResetStyle resetStyle, @Nullable Duration resetTime) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings,
                warningTimes, resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText,
                bossbarColor, bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory,
                fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime, regenerate,
                regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    public MineSettings withRegenerate(@Nullable Regenerate regenerate, @Nullable Regenerate.Block regenerateBlock,
            @Nullable String regeneratePlaceholder) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings,
                warningTimes, resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText,
                bossbarColor, bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory,
                fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime, regenerate,
                regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    public MineSettings withDefaultDrops(@Nullable Boolean defaultDrops) {
        return new MineSettings(resetTeleport, resetTeleportLocation, dropsTo, breakRequires, breakDenied,
                breakDeniedDisplay, breakDeniedCooldown, warnings,
                warningTimes, resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText,
                bossbarColor, bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory,
                fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime, regenerate,
                regenerateBlock, regeneratePlaceholder, defaultDrops);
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
