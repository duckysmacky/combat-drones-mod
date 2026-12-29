package io.github.duckysmacky.combatdrones.common.entity.vehicle;

import io.github.duckysmacky.combatdrones.common.physics.HandFlownFlight;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HandFlownModeTest {
    @Test
    void restrictsFlightModesToVehicleTraits() {
        List<HandFlownFlight.Mode> fpv = Arrays.asList(HandFlownFlight.Mode.ACRO, HandFlownFlight.Mode.ANGLE, HandFlownFlight.Mode.HOVER);
        List<HandFlownFlight.Mode> gps = Collections.singletonList(HandFlownFlight.Mode.GPS);

        assertEquals(HandFlownFlight.Mode.ACRO, EntityHandFlownDrone.clampMode(fpv, HandFlownFlight.Mode.ACRO));
        assertEquals(HandFlownFlight.Mode.ANGLE, EntityHandFlownDrone.clampMode(fpv, HandFlownFlight.Mode.ANGLE));
        assertEquals(HandFlownFlight.Mode.HOVER, EntityHandFlownDrone.clampMode(fpv, HandFlownFlight.Mode.HOVER));
        assertEquals(HandFlownFlight.Mode.HOVER, EntityHandFlownDrone.clampMode(fpv, HandFlownFlight.Mode.GPS));

        assertEquals(HandFlownFlight.Mode.GPS, EntityHandFlownDrone.clampMode(gps, HandFlownFlight.Mode.GPS));
        assertEquals(HandFlownFlight.Mode.GPS, EntityHandFlownDrone.clampMode(gps, HandFlownFlight.Mode.ACRO));
        assertEquals(HandFlownFlight.Mode.GPS, EntityHandFlownDrone.clampMode(gps, HandFlownFlight.Mode.ANGLE));
        assertEquals(HandFlownFlight.Mode.GPS, EntityHandFlownDrone.clampMode(gps, HandFlownFlight.Mode.HOVER));
    }
}
