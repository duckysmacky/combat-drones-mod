package io.github.duckysmacky.combatdrones.client.gui.map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MapViewportTest {
    @Test
    void draggingMovesWorldPositionsByTheSameNumberOfScreenPixels() {
        MapViewport view = new MapViewport(100, -200, 1, 0.25, 16);
        double scale = 256 / view.visibleBlocks(512);

        assertEquals(144, view.screenX(132, 128, scale));
        assertEquals(136, view.screenY(-184, 128, scale));
        view.pan(25, -12, scale);
        assertEquals(169, view.screenX(132, 128, scale));
        assertEquals(124, view.screenY(-184, 128, scale));
    }

    @Test
    void scrollingChangesTheVisibleWidthAroundTheSameCenterAndClamps() {
        MapViewport view = new MapViewport(100, -200, 1, 0.25, 16);
        view.zoom(1);
        assertEquals(409.6, view.visibleBlocks(512), 1.0E-9);
        double scale = 256 / view.visibleBlocks(512);
        assertEquals(128, view.screenX(100, 128, scale));
        assertEquals(128, view.screenY(-200, 128, scale));

        view.zoom(-1);
        assertEquals(512, view.visibleBlocks(512), 1.0E-9);

        for (int i = 0; i < 40; i++) {
            view.zoom(1);
        }
        assertEquals(16.0, view.getScale(), 1.0E-9);
        for (int i = 0; i < 40; i++) {
            view.zoom(-1);
        }
        assertEquals(0.25, view.getScale(), 1.0E-9);
    }

    @Test
    void worldAndScreenCoordinatesRoundTrip() {
        MapViewport view = new MapViewport(40, -120, 1.5, 0.05, 8);
        double screenX = view.toScreenX(112, 200);
        double screenY = view.toScreenY(-80, 150);
        assertEquals(112, view.toWorldX((int) Math.round(screenX), 200), 1.0);
        assertEquals(-80, view.toWorldZ((int) Math.round(screenY), 150), 1.0);
        view.pan(15, -30);
        assertEquals(30, view.centerX, 1.0E-9);
        assertEquals(-100, view.centerZ, 1.0E-9);
    }
}
