package io.github.duckysmacky.combatdrones.client.render.overlay;

import io.github.duckysmacky.combatdrones.client.gui.hud.Feed;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StaticOverlayTest {
    @Test
    void planeStaticStartsFaintAndRisesModeratelyWithDamage() {
        double full = StaticOverlay.planeStaticAlpha(1.0F, 1.0);
        double half = StaticOverlay.planeStaticAlpha(0.5F, 1.0);
        double zero = StaticOverlay.planeStaticAlpha(0.0F, 1.0);

        assertEquals(StaticOverlay.BASE_ALPHA, full, 1e-6);
        assertEquals(0.11, half, 1e-6);
        assertEquals(0.20, zero, 1e-6);
        assertTrue(full < half && half < zero);
    }

    @Test
    void planeStaticScalesWithIntensityAndClampsOutOfRangeHealth() {
        assertEquals(0.0, StaticOverlay.planeStaticAlpha(0.0F, 0.0), 1e-6);
        assertEquals(0.0, StaticOverlay.planeStaticAlpha(0.5F, -0.5), 1e-6);
        assertEquals(0.10, StaticOverlay.planeStaticAlpha(0.0F, 0.5), 1e-6);
        assertEquals(StaticOverlay.BASE_ALPHA, StaticOverlay.planeStaticAlpha(1.5F, 1.0), 1e-6);
        assertEquals(0.20, StaticOverlay.planeStaticAlpha(-0.5F, 1.0), 1e-6);
    }

    @Test
    void planeStaticSkipsFocusViewsWithOwnNoise() {
        for (Feed feed : new Feed[]{Feed.STRIKER, Feed.SPITFIRE, Feed.FIGHTER, Feed.GUNSHIP_FLIGHT, Feed.STEALTH, Feed.UAV_FLIGHT, Feed.CARGO}) {
            assertTrue(StaticOverlay.usesPlaneStatic(feed), feed.name());
        }
        assertFalse(StaticOverlay.usesPlaneStatic(Feed.GUNNER));
        assertFalse(StaticOverlay.usesPlaneStatic(Feed.BOMBSIGHT));
        assertFalse(StaticOverlay.usesPlaneStatic(Feed.RECON));
        assertFalse(StaticOverlay.usesPlaneStatic(null));
    }
}
