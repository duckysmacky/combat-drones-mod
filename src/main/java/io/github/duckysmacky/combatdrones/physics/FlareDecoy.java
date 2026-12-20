package io.github.duckysmacky.combatdrones.physics;

import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure-Java physics for countermeasure flares: fanned ejection velocities, decelerating ballistic arc, and missile
 * seeker decoy checks. Kept free of Minecraft world/entity classes so every rule is unit-tested directly.
 */
public final class FlareDecoy {
    /** High aerodynamic drag per tick so flares separate quickly behind the jet. */
    public static final double DRAG = 0.085;
    /** Gentle downward acceleration (blocks/tick^2) so flares float visibly through the air. */
    public static final double GRAVITY = 0.022;
    /** Maximum angle off a missile's flight vector at which a flare can draw its seeker, degrees. */
    public static final double SEEKER_CONE_DEGREES = 65.0;

    private FlareDecoy() {
    }

    /** Advances a burning flare's velocity by one tick (drag + gravity). */
    public static Vec3d stepVelocity(Vec3d velocity) {
        double retain = 1.0 - DRAG;
        return new Vec3d(velocity.x * retain, velocity.y * retain - GRAVITY, velocity.z * retain);
    }

    /**
     * Computes ejection velocities for {@code count} flares fanned downward and outward from an aircraft moving at
     * {@code planeVelocity} along {@code forward} (unit vector).
     */
    public static List<Vec3d> burstVelocities(Vec3d planeVelocity, Vec3d forward, int count, double ejectSpeed) {
        List<Vec3d> result = new ArrayList<>(Math.max(0, count));
        if (count <= 0) {
            return result;
        }
        Vec3d normForward = forward.lengthSquared() > 1.0E-9 ? forward.normalize() : new Vec3d(0, 0, 1);
        Vec3d worldUp = new Vec3d(0, 1, 0);
        Vec3d right = normForward.crossProduct(worldUp);
        if (right.lengthSquared() < 1.0E-6) {
            right = new Vec3d(1, 0, 0);
        } else {
            right = right.normalize();
        }
        Vec3d down = normForward.crossProduct(right).normalize();
        // Ensure 'down' actually points generally downward in world space
        if (down.y > 0) {
            down = down.scale(-1);
        }
        for (int index = 0; index < count; index++) {
            double lateral = count == 1 ? 0.0 : -1.0 + 2.0 * index / (count - 1);
            Vec3d dir = down.scale(0.85).add(right.scale(lateral * 0.75)).add(normForward.scale(-0.35)).normalize();
            result.add(planeVelocity.scale(0.65).add(dir.scale(ejectSpeed)));
        }
        return result;
    }

    /**
     * Whether a burning flare at {@code flarePos} can attract a homing missile at {@code missilePos} moving with
     * {@code missileVel} chasing a target at {@code targetPos}. The flare must be within {@code decoyRadius} of either
     * the missile or its target (while the missile is within closing distance) and inside the missile's forward seeker
     * cone so flares left far behind can't pull a missile backwards.
     */
    public static boolean isCandidate(Vec3d missilePos, Vec3d missileVel, Vec3d targetPos, Vec3d flarePos, double decoyRadius) {
        if (decoyRadius <= 0 || missileVel.lengthSquared() <= 1.0E-9) {
            return false;
        }
        double radiusSq = decoyRadius * decoyRadius;
        double closeRange = Math.max(decoyRadius * 2.5, 48.0);
        boolean nearMissile = missilePos.squareDistanceTo(flarePos) <= radiusSq;
        boolean nearTarget = targetPos.squareDistanceTo(flarePos) <= radiusSq
                && missilePos.squareDistanceTo(targetPos) <= closeRange * closeRange;
        if (!nearMissile && !nearTarget) {
            return false;
        }
        Vec3d toFlare = flarePos.subtract(missilePos);
        if (toFlare.lengthSquared() <= 1.0E-9) {
            return true;
        }
        double angle = LockOnAttempt.angleBetween(missileVel.x, missileVel.y, missileVel.z, toFlare.x, toFlare.y, toFlare.z);
        return angle <= SEEKER_CONE_DEGREES;
    }

    /** Whether a single decoy roll succeeds against {@code decoyChance} (0..1). */
    public static boolean rollsDecoy(double decoyChance, double unitRandom) {
        return decoyChance > 0 && unitRandom < decoyChance;
    }
}
