package me.catalysmrl.catamines.model;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * The {@code settings:} section of a mine.
 *
 * @param resetTeleport         where players stuck in freshly placed blocks go
 * @param resetTeleportLocation target for {@link ResetTeleport#LOCATION}
 * @param dropsTo               where block drops end up
 * @param actionbar             a reset timer shown to players near the mine; null = off
 * @param breakRequires         conditions (rule syntax) that must all hold to break mine blocks
 * @param breakDenied           message when a break is denied; null = none
 */
public record MineSettings(ResetTeleport resetTeleport, @Nullable Position resetTeleportLocation, DropsTo dropsTo,
        @Nullable Actionbar actionbar, List<String> breakRequires, @Nullable String breakDenied) {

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
        public Actionbar {
            Objects.requireNonNull(text);
        }
    }

    public static final MineSettings DEFAULT = new MineSettings(ResetTeleport.TOP, null, DropsTo.GROUND, null,
            List.of(), null);

    public MineSettings {
        Objects.requireNonNull(resetTeleport);
        Objects.requireNonNull(dropsTo);
        breakRequires = List.copyOf(breakRequires);
    }
}
