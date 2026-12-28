package io.github.duckysmacky.combatdrones.common.rules;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AirSeekerTest {
    @Test
    void angleInConeRespectsConeAndRange() {
        // Straight ahead along +Z at 50 blocks
        assertEquals(0.0, AirSeeker.angleInCone(0, 0, 1, 0, 0, 50, 160, 14), 1e-6);
        // 10 degrees off nose, inside 14 degree cone
        double dx = Math.sin(Math.toRadians(10)) * 80;
        double dz = Math.cos(Math.toRadians(10)) * 80;
        assertEquals(10.0, AirSeeker.angleInCone(0, 0, 1, dx, 0, dz, 160, 14), 1e-4);
        // 20 degrees off nose, outside 14 degree cone
        double dxWide = Math.sin(Math.toRadians(20)) * 80;
        double dzWide = Math.cos(Math.toRadians(20)) * 80;
        assertEquals(-1.0, AirSeeker.angleInCone(0, 0, 1, dxWide, 0, dzWide, 160, 14));
        // Straight ahead but beyond maxRange
        assertEquals(-1.0, AirSeeker.angleInCone(0, 0, 1, 0, 0, 161, 160, 14));
        // Behind the aircraft
        assertEquals(-1.0, AirSeeker.angleInCone(0, 0, 1, 0, 0, -40, 160, 14));
    }

    @Test
    void pickBestPrefersSmallestAngleThenClosestRange() {
        assertNull(AirSeeker.pickBest(Collections.emptyList()));
        AirSeeker.Candidate wideClose = new AirSeeker.Candidate(1, 8.0, 20 * 20);
        AirSeeker.Candidate narrowFar = new AirSeeker.Candidate(2, 2.0, 120 * 120);
        AirSeeker.Candidate narrowNear = new AirSeeker.Candidate(3, 2.1, 60 * 60);
        AirSeeker.Candidate picked = AirSeeker.pickBest(Arrays.asList(wideClose, narrowFar, narrowNear));
        assertNotNull(picked);
        assertEquals(3, picked.entityId);
    }

    @Test
    void trackerAcquiresHoldsGraceAndResets() {
        AirSeeker.Tracker tracker = new AirSeeker.Tracker(3);
        assertEquals(-1, tracker.getTargetId());
        assertEquals(0.0F, tracker.getProgress());

        // Start seeking entity 42 over 5 ticks
        tracker.tick(false, 42, 5);
        assertEquals(42, tracker.getTargetId());
        assertFalse(tracker.isLocked());
        assertTrue(tracker.getProgress() > 0 && tracker.getProgress() < 1);

        for (int tick = 0; tick < 5; tick++) {
            tracker.tick(true, -1, 5);
        }
        assertTrue(tracker.isLocked());
        assertEquals(42, tracker.getLockedId());
        assertEquals(1.0F, tracker.getProgress());

        // Brief occlusion within grace window (3 ticks) preserves lock
        tracker.tick(false, -1, 5);
        tracker.tick(false, -1, 5);
        tracker.tick(false, -1, 5);
        assertTrue(tracker.isLocked());

        // One more tick past grace drops lock
        tracker.tick(false, -1, 5);
        assertFalse(tracker.isLocked());
        assertEquals(-1, tracker.getTargetId());

        // Re-lock and verify reset clears immediately
        tracker.tick(false, 77, 1);
        assertTrue(tracker.isLocked());
        tracker.reset();
        assertFalse(tracker.isLocked());
        assertEquals(-1, tracker.getTargetId());
        assertEquals(0.0F, tracker.getProgress());
    }
}
