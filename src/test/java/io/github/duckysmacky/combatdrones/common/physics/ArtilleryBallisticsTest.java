package io.github.duckysmacky.combatdrones.common.physics;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArtilleryBallisticsTest {
    private static final double SPEED = 4;
    private static final double GRAVITY = ArtilleryBallistics.GRAVITY;

    /** Steps the rocket like the entity does and returns where it crosses back down through the target height. */
    private static double[] landing(ArtilleryBallistics.Solution shot, double targetY) {
        double x = 0;
        double y = 0;
        double z = 0;
        double motionY = shot.y;
        for (int tick = 0; tick < 2000; tick++) {
            double nextY = y + motionY;
            if (motionY < 0 && nextY <= targetY) {
                double share = (y - targetY) / (y - nextY);
                return new double[] {x + shot.x * share, z + shot.z * share};
            }
            x += shot.x;
            y = nextY;
            z += shot.z;
            motionY -= GRAVITY;
        }
        throw new AssertionError("never came down");
    }

    @Test
    void landsOnTargetsAtEveryRangeAndHeight() {
        double[][] targets = {{60, 0, 0}, {0, 0, -150}, {200, 12, 90}, {-250, -30, 40}, {35, 20, 35}};
        for (double[] target : targets) {
            ArtilleryBallistics.Solution shot = ArtilleryBallistics.solve(target[0], target[1], target[2], SPEED, GRAVITY);
            assertNotNull(shot);
            double[] landed = landing(shot, target[1]);
            assertEquals(target[0], landed[0], 0.5);
            assertEquals(target[2], landed[1], 0.5);
        }
    }

    @Test
    void takesTheHighArc() {
        ArtilleryBallistics.Solution shot = ArtilleryBallistics.solve(100, 0, 0, SPEED, GRAVITY);
        assertNotNull(shot);
        assertTrue(shot.elevation > 45);
        assertEquals(SPEED, Math.sqrt(shot.x * shot.x + (shot.y + GRAVITY / 2) * (shot.y + GRAVITY / 2) + shot.z * shot.z), 1.0E-9);
    }

    @Test
    void refusesWhatItCannotReach() {
        double reach = ArtilleryBallistics.maxRange(SPEED, GRAVITY);
        assertNotNull(ArtilleryBallistics.solve(reach - 1, 0, 0, SPEED, GRAVITY));
        assertNull(ArtilleryBallistics.solve(reach + 1, 0, 0, SPEED, GRAVITY));
        assertNull(ArtilleryBallistics.solve(0, 0, 0, SPEED, GRAVITY));
    }
}
