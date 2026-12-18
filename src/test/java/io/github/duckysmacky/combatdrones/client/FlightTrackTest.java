package io.github.duckysmacky.combatdrones.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlightTrackTest {
    private final FlightTrack track = new FlightTrack("dji_drone");

    @Test
    void interpolatesPositionAndCountsTheReturnTrip() {
        track.record(100, 64, -20);
        track.record(103, 68, -20);
        track.record(100, 64, -20);

        FlightTrack.Sample halfwayBack = track.at(1.5);
        assertEquals(101.5, halfwayBack.x);
        assertEquals(66, halfwayBack.y);
        assertEquals(-20, halfwayBack.z);
        assertEquals(7.5, halfwayBack.distance);
        assertEquals(10, track.at(2).distance);
    }

    @Test
    void hoverHasDurationButNoDistance() {
        track.record(0, 60, 0);
        track.record(0, 60, 0);

        assertEquals(1, track.duration());
        assertEquals(0, track.at(0.5).distance);
    }

    @Test
    void thinningPreservesTimeDistanceAndThePartialLastInterval() {
        int ticks = 72003;
        for (int i = 0; i <= ticks; i++) {
            track.record(i % 2, 70, i);
        }

        assertTrue(track.size() <= 4097);
        assertEquals(ticks, track.duration());
        assertEquals(0, track.at(0).z);
        for (int i = 0; i < track.size(); i++) {
            assertEquals(track.tickAt(i), track.get(i).z);
        }
        assertEquals(ticks - 0.5, track.at(ticks - 0.5).z);
        assertEquals(ticks, track.at(ticks).z);
        assertEquals(ticks * Math.sqrt(2), track.at(ticks).distance, 1e-5);
    }
}
