package io.github.duckysmacky.combatdrones.common.physics;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlareDecoyTest {
    @Test
    void stepVelocityAppliesDragAndGravity() {
        Vec3 start = new Vec3(1.0, 0.0, 0.0);
        Vec3 next = FlareDecoy.stepVelocity(start);
        assertTrue(next.x > 0 && next.x < start.x, "forward speed decays under drag");
        assertTrue(next.y < 0, "gravity pulls flare downward");
    }

    @Test
    void burstVelocitiesFanOutwardAndDownward() {
        Vec3 planeVel = new Vec3(0, 0, 1.2);
        Vec3 forward = new Vec3(0, 0, 1);
        List<Vec3> burst = FlareDecoy.burstVelocities(planeVel, forward, 3, 0.45);
        assertEquals(3, burst.size());
        // Outer flares spread symmetrically left/right, all eject downward and slower than the plane
        assertTrue(burst.get(0).x * burst.get(2).x < 0, "left and right flares fan in opposite lateral directions");
        assertEquals(0.0, burst.get(0).x + burst.get(2).x, 1e-6);
        for (Vec3 vel : burst) {
            assertTrue(vel.y < 0, "flares eject downward");
            assertTrue(vel.z < planeVel.z, "flares separate behind the jet");
        }
        // Handles straight-up vertical climb without NaN
        List<Vec3> vertical = FlareDecoy.burstVelocities(new Vec3(0, 1.0, 0), new Vec3(0, 1, 0), 2, 0.4);
        assertEquals(2, vertical.size());
        for (Vec3 vel : vertical) {
            assertTrue(Double.isFinite(vel.x) && Double.isFinite(vel.y) && Double.isFinite(vel.z));
        }
    }

    @Test
    void candidateCheckRequiresRangeAndForwardCone() {
        Vec3 missilePos = new Vec3(0, 50, 0);
        Vec3 missileVel = new Vec3(0, 0, 3.0);
        Vec3 targetPos = new Vec3(0, 50, 40);

        // Flare directly ahead of missile and close to target
        assertTrue(FlareDecoy.isCandidate(missilePos, missileVel, targetPos, new Vec3(2, 48, 36), 28));
        // Flare close to missile within forward cone
        assertTrue(FlareDecoy.isCandidate(missilePos, missileVel, targetPos, new Vec3(4, 49, 15), 28));
        // Flare behind the missile must not pull it backwards
        assertFalse(FlareDecoy.isCandidate(missilePos, missileVel, targetPos, new Vec3(0, 50, -10), 28));
        // Flare far outside decoy radius
        assertFalse(FlareDecoy.isCandidate(missilePos, missileVel, targetPos, new Vec3(80, 50, 40), 28));
        // Flare near target when missile is still far away
        assertFalse(FlareDecoy.isCandidate(missilePos, missileVel, new Vec3(0, 50, 150), new Vec3(0, 48, 145), 28));
    }

    @Test
    void rollsDecoyHonoursChanceBounds() {
        assertFalse(FlareDecoy.rollsDecoy(0.0, 0.0));
        assertTrue(FlareDecoy.rollsDecoy(1.0, 0.9999));
        assertTrue(FlareDecoy.rollsDecoy(0.45, 0.44));
        assertFalse(FlareDecoy.rollsDecoy(0.45, 0.45));
    }
}
