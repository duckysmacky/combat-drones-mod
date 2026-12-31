package io.github.duckysmacky.combatdrones.client.render.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModeLightTest {
    @Test
    void scanPulsesOnceAPeriod() {
        assertEquals(0.25, ModeLight.SCAN.pulse(0), 1e-9);
        assertEquals(1.0, ModeLight.SCAN.pulse(12), 1e-9);
        assertEquals(0.25, ModeLight.SCAN.pulse(24), 1e-9);
    }

    @Test
    void radiusKeepsAFloorThenGrowsWithDistance() {
        assertEquals(0.45, ModeLight.SCAN.radius(0), 1e-9);
        assertEquals(1.1, ModeLight.SCAN.radius(100), 1e-9);
    }

    @Test
    void gunnerIsSubtlerThanScan() {
        for (int distance = 0; distance <= 160; distance += 10) {
            assertTrue(ModeLight.GUNNER.radius(distance) <= ModeLight.SCAN.radius(distance));
        }
    }
}
