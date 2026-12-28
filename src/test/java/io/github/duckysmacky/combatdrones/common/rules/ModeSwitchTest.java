package io.github.duckysmacky.combatdrones.common.rules;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModeSwitchTest {
    @Test
    void switchesAtMidpointAndFinishesAtEnd() {
        ModeSwitch mode = new ModeSwitch();
        assertFalse(mode.isSecondary());
        assertEquals(ModeSwitch.Event.NONE, mode.start(true, 100, 0.85));
        assertTrue(mode.isSwitching());
        assertTrue(mode.getTargetSecondary());
        assertEquals(0.85, mode.getSavedPrimarySpeed(), 1e-6);

        for (int i = 0; i < 49; i++) {
            assertEquals(ModeSwitch.Event.NONE, mode.tick());
            assertFalse(mode.isSecondary());
        }
        assertEquals(ModeSwitch.Event.MIDPOINT, mode.tick());
        assertTrue(mode.isSecondary());
        assertTrue(mode.isSwitching());

        for (int i = 0; i < 49; i++) {
            assertEquals(ModeSwitch.Event.NONE, mode.tick());
            assertTrue(mode.isSecondary());
        }
        assertEquals(ModeSwitch.Event.FINISHED, mode.tick());
        assertFalse(mode.isSwitching());
        assertTrue(mode.isSecondary());
    }

    @Test
    void zeroDurationSwitchesImmediately() {
        ModeSwitch mode = new ModeSwitch();
        assertEquals(ModeSwitch.Event.INSTANT, mode.start(true, 0, 0.9));
        assertTrue(mode.isSecondary());
        assertFalse(mode.isSwitching());
        assertEquals(0.9, mode.restoreSpeed(0.95), 1e-6);
        assertEquals(0.7, mode.restoreSpeed(0.7), 1e-6);
    }

    @Test
    void ignoresDuplicateStartWhileSwitchingOrAlreadyInTarget() {
        ModeSwitch mode = new ModeSwitch();
        assertEquals(ModeSwitch.Event.NONE, mode.start(false, 40, 0.8));
        assertFalse(mode.isSwitching());

        mode.start(true, 40, 0.8);
        assertEquals(ModeSwitch.Event.NONE, mode.start(false, 40, 0.5));
        assertTrue(mode.getTargetSecondary());
        assertEquals(40, mode.getTicksRemaining());
    }

    @Test
    void cancelPreservesCurrentActiveMode() {
        ModeSwitch mode = new ModeSwitch();
        mode.start(true, 20, 0.8);
        for (int i = 0; i < 5; i++) {
            mode.tick();
        }
        mode.cancel();
        assertFalse(mode.isSwitching());
        assertFalse(mode.isSecondary());
    }

    @Test
    void progressAndSecondsLeftClampCleanly() {
        assertEquals(0.0F, ModeSwitch.progress(100, 0, 50, 0.0F), 1e-6);
        assertEquals(0.5F, ModeSwitch.progress(200, 100, 150, 0.0F), 1e-6);
        assertEquals(2.5F, ModeSwitch.secondsLeft(200, 100, 150, 0.0F), 1e-6);
        assertEquals(1.0F, ModeSwitch.progress(200, 100, 250, 0.0F), 1e-6);
        assertEquals(0.0F, ModeSwitch.secondsLeft(200, 100, 250, 0.0F), 1e-6);
    }
}
