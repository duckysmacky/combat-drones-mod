package io.github.duckysmacky.combatdrones.common.entity.vehicle;

import io.github.duckysmacky.combatdrones.common.physics.HandFlownFlight;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HandFlownModeTest {
    @Test
    void restrictsFlightModesToCurrentScheme() {
        assertEquals(HandFlownFlight.Mode.ACRO, EntityHandFlownDrone.clampMode(false, HandFlownFlight.Mode.ACRO));
        assertEquals(HandFlownFlight.Mode.ANGLE, EntityHandFlownDrone.clampMode(false, HandFlownFlight.Mode.ANGLE));
        assertEquals(HandFlownFlight.Mode.HOVER, EntityHandFlownDrone.clampMode(false, HandFlownFlight.Mode.HOVER));
        assertEquals(HandFlownFlight.Mode.HOVER, EntityHandFlownDrone.clampMode(false, HandFlownFlight.Mode.GPS));

        assertEquals(HandFlownFlight.Mode.GPS, EntityHandFlownDrone.clampMode(true, HandFlownFlight.Mode.GPS));
        assertEquals(HandFlownFlight.Mode.GPS, EntityHandFlownDrone.clampMode(true, HandFlownFlight.Mode.ACRO));
        assertEquals(HandFlownFlight.Mode.GPS, EntityHandFlownDrone.clampMode(true, HandFlownFlight.Mode.ANGLE));
        assertEquals(HandFlownFlight.Mode.GPS, EntityHandFlownDrone.clampMode(true, HandFlownFlight.Mode.HOVER));
    }
}
