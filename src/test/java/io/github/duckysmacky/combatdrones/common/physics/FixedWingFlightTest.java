package io.github.duckysmacky.combatdrones.common.physics;

import io.github.duckysmacky.combatdrones.common.physics.FixedWingFlight.Controls;
import io.github.duckysmacky.combatdrones.common.physics.FixedWingFlight.Params;
import io.github.duckysmacky.combatdrones.common.physics.FixedWingFlight.State;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FixedWingFlightTest {
    private static final Params PLANE = new Params(1.0, 0.1);

    private static State cruising() {
        State state = new State();
        state.speed = 0.8;
        return state;
    }

    private static void run(State state, Controls controls, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            FixedWingFlight.step(state, controls, PLANE);
        }
    }

    @Test
    void fullThrottleLevelFlightSettlesAtTopSpeed() {
        State state = cruising();
        run(state, new Controls(0, 0, 1, true), 200);
        assertEquals(1.0, state.speed, 1e-3);
        assertEquals(0, state.position.y, 1e-6);
        assertTrue(state.position.z > 100, "heading 0 flies toward +Z");
    }

    @Test
    void bankingRightTurnsRight() {
        State state = cruising();
        run(state, new Controls(30, 0, 0.8, true), 20);
        assertTrue(state.heading > 5, "positive bank should increase heading (turn right)");
        assertTrue(state.position.x < 0, "turning right from +Z drifts toward -X");
    }

    @Test
    void noseUpClimbsAndSlows() {
        State state = cruising();
        run(state, new Controls(0, -20, 0.8, true), 40);
        assertTrue(state.position.y > 5);
        assertTrue(state.speed < 0.8);
    }

    @Test
    void stalledPlaneRecovers() {
        State state = new State();
        state.speed = 0.05;
        run(state, new Controls(0, 0, 1, true), 100);
        assertTrue(state.speed > PLANE.stallSpeed(), "full throttle should recover from a stall");
    }

    @Test
    void engineOffGlidesDown() {
        State state = cruising();
        run(state, new Controls(0, FixedWingFlight.GLIDE_PITCH_DEG, 0, false), 200);
        assertTrue(state.position.y < -10);
        assertTrue(state.speed > PLANE.stallSpeed(), "a glide keeps flying speed");
        assertTrue(state.position.z > -state.position.y * 2, "a glide covers more ground than it loses height");
    }

    @Test
    void fullForwardStickDivesSteeply() {
        State state = cruising();
        run(state, FixedWingFlight.fromStick(1, 0, 1, true), 40);
        assertEquals(FixedWingFlight.MAX_DIVE_PITCH_DEG, state.pitch, 1e-6);
        assertTrue(state.position.y < -20);
    }

    @Test
    void releasedStickLevelsOut() {
        State state = cruising();
        run(state, FixedWingFlight.fromStick(0.5, 1, 0.8, true), 20);
        assertTrue(state.bank > 30 && state.pitch > 10);
        run(state, FixedWingFlight.fromStick(0, 0, 0.8, true), 40);
        assertEquals(0, state.bank, 1e-6);
        assertEquals(0, state.pitch, 1e-6);
    }

    @Test
    void stickWithoutFuelCutsTheEngine() {
        Controls controls = FixedWingFlight.fromStick(0, 0, 1, false);
        assertEquals(0, controls.throttle, 1e-9);
        assertTrue(!controls.engineOn);
    }

    @Test
    void freeStickHoldsTheAttitudeWhenReleased() {
        State state = cruising();
        for (int tick = 0; tick < 5; tick++) {
            FixedWingFlight.step(state, FixedWingFlight.fromRates(state, PLANE, 0.5, 1, 0.8, true), PLANE);
        }
        assertEquals(5 * FixedWingFlight.ROLL_RATE_DEG, state.bank, 1e-6);
        assertEquals(5 * 0.5 * FixedWingFlight.PITCH_RATE_DEG, state.pitch, 1e-6);
        double bank = state.bank;
        double pitch = state.pitch;
        for (int tick = 0; tick < 20; tick++) {
            FixedWingFlight.step(state, FixedWingFlight.fromRates(state, PLANE, 0, 0, 0.8, true), PLANE);
        }
        assertEquals(bank, state.bank, 1e-6);
        assertEquals(pitch, state.pitch, 1e-6);
    }

    @Test
    void agileAirframeTurnsTighter() {
        Params agile = new Params(1.0, 0.1, 2.5);
        State plane = cruising();
        State rocket = cruising();
        // Short enough that neither heading wraps past 180
        for (int tick = 0; tick < 10; tick++) {
            FixedWingFlight.step(plane, new Controls(45, 0, 0.8, true), PLANE);
            FixedWingFlight.step(rocket, new Controls(45, 0, 0.8, true), agile);
        }
        assertTrue(rocket.heading > plane.heading * 2, "agility 2.5 should turn well over twice as far");
    }

    @Test
    void pitchAgilityOnlySpeedsUpPitch() {
        Params snappy = new Params(1.0, 0.1, 1.0, 2.0);
        State plane = cruising();
        State pitchy = cruising();
        FixedWingFlight.step(plane, new Controls(45, -30, 0.8, true), PLANE);
        FixedWingFlight.step(pitchy, new Controls(45, -30, 0.8, true), snappy);
        assertEquals(plane.pitch * 2, pitchy.pitch, 1e-6);
        assertEquals(plane.bank, pitchy.bank, 1e-6);
    }

    @Test
    void boostRaisesTopSpeed() {
        State state = cruising();
        run(state, new Controls(0, 0, 1, true), 300);
        double normal = state.speed;
        Params boosted = PLANE.boosted(1.5);
        for (int tick = 0; tick < 300; tick++) {
            FixedWingFlight.step(state, new Controls(0, 0, 1, true), boosted);
        }
        assertEquals(normal * 1.5, state.speed, 1e-3);
    }

    @Test
    void turnRateFollowsAgilityOrder() {
        // Same speed, full bank, half a second: more agile airframes come round further
        double[] agilities = {3.0, 2.0, 1.4, 1.1};
        double previous = Double.MAX_VALUE;
        for (double agility : agilities) {
            Params params = new Params(1.0, 0.1, agility);
            State state = cruising();
            for (int tick = 0; tick < 10; tick++) {
                FixedWingFlight.step(state, new Controls(FixedWingFlight.MAX_BANK_DEG, 0, 0.8, true), params);
            }
            assertTrue(state.heading < previous, "agility " + agility + " should turn less than the one before");
            previous = state.heading;
        }
    }
}
