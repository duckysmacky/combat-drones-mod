package io.github.duckysmacky.combatdrones.client.gui.map;

import io.github.duckysmacky.combatdrones.common.physics.Route;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

class MapIconsTest {
    /** A strip with its threshold at the world origin; vanilla yaw 0 runs south, 90 west. */
    private static Route.Runway strip(double heading, double length, double width) {
        return new Route.Runway(UUID.randomUUID(), 0, 64, 0, heading, length, width);
    }

    private static int[] rect(Route.Runway strip, double scale) {
        return MapIcons.runwayRect(strip, new MapViewport(0, 0, scale, 0.1, 8), 100, 100);
    }

    @Test
    void runwayShowsItsRealFootprintAlongItsHeading() {
        assertArrayEquals(new int[] {92, 100, 108, 148}, rect(strip(0, 6, 2), 8));
        assertArrayEquals(new int[] {20, 88, 100, 112}, rect(strip(90, 10, 3), 8));
    }

    @Test
    void zoomedOutRunwaysKeepAMinimumSizeRoundTheirCentre() {
        assertArrayEquals(new int[] {97, 91, 103, 109}, rect(strip(0, 6, 2), 0.1));
        assertArrayEquals(new int[] {96, 86, 105, 116}, rect(strip(0, 10, 3), 0.1));
    }

    @Test
    void thresholdSitsAtTheEndPlanesTakeOffFrom() {
        int[] rect = {10, 20, 40, 50};

        assertArrayEquals(new int[] {10, 20, 40, 22}, MapIcons.thresholdRect(strip(0, 6, 2), rect));
        assertArrayEquals(new int[] {38, 20, 40, 50}, MapIcons.thresholdRect(strip(90, 6, 2), rect));
        assertArrayEquals(new int[] {10, 48, 40, 50}, MapIcons.thresholdRect(strip(180, 6, 2), rect));
        assertArrayEquals(new int[] {10, 20, 12, 50}, MapIcons.thresholdRect(strip(270, 6, 2), rect));
    }
}
