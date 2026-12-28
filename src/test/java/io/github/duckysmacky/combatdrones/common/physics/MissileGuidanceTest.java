package io.github.duckysmacky.combatdrones.common.physics;


import io.github.duckysmacky.combatdrones.common.rules.LockOnAttempt;
import net.minecraft.util.math.AxisAlignedBB;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class MissileGuidanceTest {
    private static final double[] STILL = {0, 0, 0};

    @Test
    void keepsItsSpeed() {
        double[] velocity = MissileGuidance.steer(new double[] {0, 0, 3}, new double[] {40, 10, 5}, new double[] {1, 0, 0}, 3, 12);
        assertEquals(3, Math.sqrt(velocity[0] * velocity[0] + velocity[1] * velocity[1] + velocity[2] * velocity[2]), 1.0E-9);
    }

    @Test
    void turnsNoFasterThanItsLimit() {
        // Target square to the right: only 12 degrees of the 90 this tick
        double[] velocity = MissileGuidance.steer(new double[] {0, 0, 3}, new double[] {50, 0, 0}, STILL, 3, 12);
        assertEquals(12, LockOnAttempt.angleBetween(0, 0, 3, velocity[0], velocity[1], velocity[2]), 1.0E-6);
        assertTrue(velocity[0] > 0);
    }

    @Test
    void pointsStraightAtATargetInsideItsLimit() {
        double[] velocity = MissileGuidance.steer(new double[] {0, 0, 3}, new double[] {1, 0, 20}, STILL, 3, 12);
        assertEquals(0, LockOnAttempt.angleBetween(1, 0, 20, velocity[0], velocity[1], velocity[2]), 1.0E-6);
    }

    @Test
    void turnsRoundFromDeadAstern() {
        double[] velocity = MissileGuidance.steer(new double[] {0, 0, 3}, new double[] {0, 0, -30}, STILL, 3, 12);
        assertEquals(12, LockOnAttempt.angleBetween(0, 0, 3, velocity[0], velocity[1], velocity[2]), 1.0E-6);
    }

    @Test
    void launchedWithNoHeadingGoesForTheTarget() {
        double[] velocity = MissileGuidance.steer(STILL, new double[] {0, 10, 0}, STILL, 3, 12);
        assertEquals(3, velocity[1], 1.0E-9);
    }

    @Test
    void runsDownACrossingTarget() {
        // The fastest aircraft (2.35 blocks/tick) crossing 60 blocks out, the missile launched pointing 30 degrees off
        double[] missile = {0, 0, 0};
        double[] velocity = {1.5, 0, 2.6};
        double[] target = {-20, 30, 50};
        double[] targetMotion = {2.35, 0, 0};
        double closest = Double.MAX_VALUE;
        for (int tick = 0; tick < 200 && closest > 1.5; tick++) {
            velocity = MissileGuidance.steer(velocity, new double[] {target[0] - missile[0], target[1] - missile[1], target[2] - missile[2]},
                    targetMotion, 3, 12);
            // Closest pass within the tick, as the missile's swept hit check sees it
            for (int step = 1; step <= 10; step++) {
                double dx = target[0] + targetMotion[0] * step / 10 - missile[0] - velocity[0] * step / 10;
                double dy = target[1] - missile[1] - velocity[1] * step / 10;
                double dz = target[2] - missile[2] - velocity[2] * step / 10;
                closest = Math.min(closest, Math.sqrt(dx * dx + dy * dy + dz * dz));
            }
            for (int axis = 0; axis < 3; axis++) {
                missile[axis] += velocity[axis];
                target[axis] += targetMotion[axis];
            }
        }
        assertTrue(closest <= 1.5, "closest pass " + closest);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"Stinger, 3, 12", "SAM, 2, 15"})
    void steadyTargetsAreHit(String launcher, double missileSpeed, double turnLimit) {
        assertEquals(Pass.HIT, flyPass(missileSpeed, turnLimit, Vec3.ZERO, 0), "stationary target");
        assertEquals(Pass.HIT, flyPass(missileSpeed, turnLimit, new Vec3(1.1, 0, 0), 0), "crossing target");
        assertEquals(Pass.HIT, flyPass(missileSpeed, turnLimit, new Vec3(0, 0, 1.1), 0), "outbound target");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"Stinger, 3, 12", "SAM, 2, 15"})
    void aHardTurnCanDodgeIfItStartsInTime(String launcher, double missileSpeed, double turnLimit) {
        Vec3 outbound = new Vec3(0, 0, 1.1);
        assertEquals(Pass.DODGED, flyPass(missileSpeed, turnLimit, outbound, 20));
        assertEquals(Pass.HIT, flyPass(missileSpeed, turnLimit, outbound, 4));
    }

    private enum Pass { HIT, DODGED }

    private static Pass flyPass(double missileSpeed, double turnLimit, Vec3 targetMotion, double turnDistance) {
        MissileGuidance guidance = new MissileGuidance(turnLimit);
        Vec3 missile = Vec3.ZERO;
        Vec3 velocity = new Vec3(0, 0, missileSpeed);
        Vec3 target = new Vec3(0, 0, 35);
        boolean turning = false;
        // Spitfire hitbox and the missile's 0.75-block proximity envelope.
        AxisAlignedBB envelope = new AxisAlignedBB(-0.79, -0.33, -0.79, 0.79, 0.33, 0.79).grow(0.75);
        for (int tick = 0; tick < 200; tick++) {
            Vec3 steered = guidance.track(missile, velocity, target, targetMotion);
            if (steered == null) {
                return Pass.DODGED;
            }
            Vec3 next = missile.add(steered);
            if (envelope.offset(target.x, target.y, target.z).calculateIntercept(
                    new net.minecraft.util.math.Vec3d(missile.x, missile.y, missile.z),
                    new net.minecraft.util.math.Vec3d(next.x, next.y, next.z)) != null) {
                return Pass.HIT;
            }
            turning |= missile.squareDistanceTo(target) <= turnDistance * turnDistance;
            if (turning) {
                float yaw = (float) Math.toRadians(5);
                double cos = Math.cos(yaw);
                double sin = Math.sin(yaw);
                targetMotion = new Vec3(targetMotion.x * cos + targetMotion.z * sin, targetMotion.y, -targetMotion.x * sin + targetMotion.z * cos);
            }
            missile = next;
            velocity = steered;
            target = target.add(targetMotion);
        }
        return fail("Missile ran out of fuel without hitting or losing tracking");
    }
}
