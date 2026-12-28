package io.github.duckysmacky.combatdrones.common.physics;

import javax.annotation.Nullable;

/**
 * Fire solutions for unguided artillery rockets: launched at a fixed speed, then gravity only (no drag), stepped like
 * the entity does each tick (move by the velocity, then lose {@code gravity} off its vertical speed). Always the high
 * arc: it clears terrain and walls round the launcher and gives the people underneath a few seconds of warning.
 */
public final class ArtilleryBallistics {
    /** Blocks/tick^2. */
    public static final double GRAVITY = 0.05;

    /** Launch velocity (blocks/tick) and the ticks until it comes back down to the target's height. */
    public static final class Solution {
        public final double x;
        public final double y;
        public final double z;
        public final double ticks;
        /** Elevation of the launch, degrees above the horizon. */
        public final double elevation;

        Solution(double x, double y, double z, double ticks, double elevation) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.ticks = ticks;
            this.elevation = elevation;
        }
    }

    private ArtilleryBallistics() {
    }

    /** Furthest reach over flat ground (the 45 degree shot). */
    public static double maxRange(double speed, double gravity) {
        return speed * speed / gravity;
    }

    /** The high-arc shot from the muzzle onto a point {@code (dx, dy, dz)} away, or null if it's out of reach. */
    @Nullable
    public static Solution solve(double dx, double dy, double dz, double speed, double gravity) {
        double distance = Math.hypot(dx, dz);
        double speedSq = speed * speed;
        double discriminant = speedSq * speedSq - gravity * (gravity * distance * distance + 2 * dy * speedSq);
        if (distance < 1.0E-6 || discriminant < 0) {
            return null;
        }
        double elevation = Math.atan((speedSq + Math.sqrt(discriminant)) / (gravity * distance));
        double horizontal = speed * Math.cos(elevation);
        double ticks = distance / horizontal;
        // Moving before gravity applies each tick lands like a continuous arc launched g/2 faster upward
        double vertical = speed * Math.sin(elevation) - gravity / 2;
        return new Solution(dx / distance * horizontal, vertical, dz / distance * horizontal, ticks, Math.toDegrees(elevation));
    }
}
