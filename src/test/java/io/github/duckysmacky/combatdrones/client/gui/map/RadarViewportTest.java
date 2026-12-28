package io.github.duckysmacky.combatdrones.client.gui.map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RadarViewportTest {
    @Test
    void draggingMovesWorldPositionsByTheSameNumberOfScreenPixels() {
        RadarViewport view = new RadarViewport(100, -200);
        double scale = 256 / view.visibleBlocks(512);

        assertEquals(144, view.screenX(132, 128, scale));
        assertEquals(136, view.screenY(-184, 128, scale));
        view.pan(25, -12, scale);
        assertEquals(169, view.screenX(132, 128, scale));
        assertEquals(124, view.screenY(-184, 128, scale));
    }

    @Test
    void scrollingChangesTheVisibleWidthAroundTheSameCenter() {
        RadarViewport view = new RadarViewport(100, -200);
        view.zoom(1);
        assertEquals(409.6, view.visibleBlocks(512), 1.0E-9);
        double scale = 256 / view.visibleBlocks(512);
        assertEquals(128, view.screenX(100, 128, scale));
        assertEquals(128, view.screenY(-200, 128, scale));

        view.zoom(-1);
        assertEquals(512, view.visibleBlocks(512), 1.0E-9);
    }
}
