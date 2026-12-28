package io.github.duckysmacky.combatdrones.common.physics;

import io.github.duckysmacky.combatdrones.common.physics.HandFlownFlight.Input;
import io.github.duckysmacky.combatdrones.common.physics.HandFlownFlight.Mode;
import io.github.duckysmacky.combatdrones.common.physics.HandFlownFlight.Params;
import io.github.duckysmacky.combatdrones.common.physics.HandFlownFlight.State;
import org.junit.jupiter.api.Test;

import javax.vecmath.Vector3d;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HandFlownFlightTest {
    private static final Params RACER = new Params(1.3, 0.12);
    private static final double HOVER_THROTTLE = HandFlownFlight.GRAVITY / (HandFlownFlight.GRAVITY + 0.12);

    private static Input input(double throttle, double pitch, double roll, double yaw, Mode mode) {
        return new Input(throttle, 0, pitch, roll, yaw, mode, true);
    }

    private static State run(State state, Input input, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            HandFlownFlight.step(state, input, RACER);
        }
        return state;
    }

    @Test
    void fpvCameraLooksUpFromTheAirframe() {
        // Level, facing yaw 30: the camera keeps the heading and looks 20 deg up (negative pitch, vanilla convention)
        double[] level = HandFlownFlight.fpvCameraEuler(HandFlownFlight.fromEuler(30, 0, 0));
        assertEquals(30, level[0], 1e-6);
        assertEquals(-20, level[1], 1e-6);
        // Nose down 20 deg: the camera looks straight ahead
        assertEquals(0, HandFlownFlight.fpvCameraEuler(HandFlownFlight.fromEuler(30, 20, 0))[1], 1e-6);
    }

    @Test
    void hoverThrottleHoldsAltitude() {
        State state = run(new State(), input(HOVER_THROTTLE, 0, 0, 0, Mode.ANGLE), 100);
        assertEquals(0, state.position.y, 1e-6);
    }

    @Test
    void reportsThrustFraction() {
        assertEquals(HOVER_THROTTLE, HandFlownFlight.step(new State(), input(HOVER_THROTTLE, 0, 0, 0, Mode.ANGLE), RACER), 1e-9);
        // Hover mode holding still needs the same thrust as the manual hover throttle
        assertEquals(HOVER_THROTTLE, HandFlownFlight.step(new State(), HandFlownFlight.Input.HOLD_POSITION, RACER), 1e-9);
        assertEquals(0, HandFlownFlight.step(new State(), HandFlownFlight.Input.MOTORS_OFF, RACER), 1e-9);
    }

    @Test
    void fullThrottleNeverExceedsMaxSpeed() {
        State state = new State();
        for (int tick = 0; tick < 200; tick++) {
            HandFlownFlight.step(state, input(1, 1, 0, 0, Mode.ACRO), RACER);
            assertTrue(state.velocity.length() <= 1.3 + 1e-9);
        }
    }

    @Test
    void acroHoldsAttitudeWithCentredSticks() {
        State state = run(new State(), input(HOVER_THROTTLE, 1, 0, 0, Mode.ACRO), 3);
        Vector3d tilted = HandFlownFlight.forwardOf(state.orientation);
        run(state, input(HOVER_THROTTLE, 0, 0, 0, Mode.ACRO), 20);
        Vector3d after = HandFlownFlight.forwardOf(state.orientation);
        assertTrue(tilted.y < -0.1, "pitch forward should drop the nose");
        assertEquals(tilted.y, after.y, 1e-9);
    }

    @Test
    void angleModeSelfLevels() {
        State state = run(new State(), input(HOVER_THROTTLE, 1, 1, 0, Mode.ANGLE), 20);
        assertTrue(HandFlownFlight.upOf(state.orientation).y < 0.9, "full stick should tilt the drone");
        run(state, input(HOVER_THROTTLE, 0, 0, 0, Mode.ANGLE), 40);
        assertEquals(1, HandFlownFlight.upOf(state.orientation).y, 1e-4);
    }

    @Test
    void stickDirectionsMatchConventions() {
        State pitched = run(new State(), input(HOVER_THROTTLE, 1, 0, 0, Mode.ANGLE), 10);
        assertTrue(pitched.velocity.z > 0, "nose down should accelerate forward (+Z)");
        State rolled = run(new State(), input(HOVER_THROTTLE, 0, 1, 0, Mode.ANGLE), 10);
        assertTrue(rolled.velocity.x < 0, "roll right should accelerate right (-X)");
        State yawed = run(new State(), input(HOVER_THROTTLE, 0, 0, 1, Mode.ANGLE), 10);
        assertTrue(HandFlownFlight.forwardOf(yawed.orientation).x < 0, "yaw right should turn the nose right (-X)");
    }

    @Test
    void yawKeepsDroneLevel() {
        State state = run(new State(), input(HOVER_THROTTLE, 0, 0, 1, Mode.ANGLE), 50);
        assertEquals(1, HandFlownFlight.upOf(state.orientation).y, 1e-6);
        assertEquals(0, state.position.y, 1e-6);
    }

    @Test
    void hoverModeHoldsAltitudeAndClimbsOnCommand() {
        State state = new State();
        state.velocity.set(0.5, -0.3, 0.5);
        run(state, new Input(0, 0, 0, 0, 0, Mode.HOVER, true), 100);
        assertEquals(0, state.velocity.length(), 0.01);

        double altitude = state.position.y;
        run(state, new Input(0, 1, 0, 0, 0, Mode.HOVER, true), 40);
        assertTrue(state.position.y > altitude + 5, "full vertical input should climb");
    }

    @Test
    void eulerRoundTripsAndMatchesMinecraftYaw() {
        double[] euler = HandFlownFlight.toEuler(HandFlownFlight.fromEuler(120, -30, 25));
        assertEquals(120, euler[0], 1e-6);
        assertEquals(-30, euler[1], 1e-6);
        assertEquals(25, euler[2], 1e-6);
        // Vanilla: yaw 90 faces -X
        Vector3d forward = HandFlownFlight.forwardOf(HandFlownFlight.fromEuler(90, 0, 0));
        assertEquals(-1, forward.x, 1e-9);
    }

    private static final Params DJI = new Params(0.9, 0.07);

    private static Input velocity(double forward, double right, double vertical, double yaw) {
        return new Input(0, vertical, forward, right, yaw, Mode.GPS, true);
    }

    private static State runDji(State state, Input input, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            HandFlownFlight.step(state, input, DJI);
        }
        return state;
    }

    @Test
    void velocityModeReachesCommandedSpeedAlongHeading() {
        State state = runDji(new State(), velocity(1, 0, 0, 0), 60);
        assertEquals(0.9, state.velocity.z, 0.02);
        assertEquals(0, state.velocity.x, 1e-6);
        assertEquals(0, state.position.y, 0.5);
    }

    @Test
    void velocityModeBrakesAndHoldsAltitudeWhenReleased() {
        State state = runDji(new State(), velocity(1, 0, 0, 0), 40);
        runDji(state, HandFlownFlight.Input.GPS_HOLD, 40);
        assertEquals(0, Math.hypot(state.velocity.x, state.velocity.z), 1e-6);
        assertEquals(0, state.velocity.y, 0.01);
    }

    @Test
    void velocityModeStrafesRelativeToHeading() {
        State state = runDji(new State(), velocity(0, 1, 0, 0), 30);
        assertTrue(state.velocity.x < -0.5, "strafe right should move toward -X at yaw 0");
        // After yawing right 90 degrees (3 ticks at full rate), forward is -X too
        State turned = runDji(new State(), velocity(0, 0, 0, 1), 3);
        runDji(turned, velocity(1, 0, 0, 0), 30);
        assertTrue(turned.velocity.x < -0.5);
    }

    @Test
    void velocityModeBuildsSpeedGraduallyButStopsQuickly() {
        State state = runDji(new State(), velocity(1, 0, 0, 0), 10);
        assertTrue(state.velocity.z < 0.45, "should still be building speed after half a second");
        runDji(state, velocity(1, 0, 0, 0), 60);
        int ticksToStop = 0;
        while (Math.hypot(state.velocity.x, state.velocity.z) > 1e-6 && ticksToStop < 100) {
            HandFlownFlight.step(state, HandFlownFlight.Input.GPS_HOLD, DJI);
            ticksToStop++;
        }
        assertTrue(ticksToStop <= 14, "braking from top speed should take well under a second, took " + ticksToStop);
    }

    @Test
    void leaningIntoMovementNeverTurnsTheHeading() {
        State state = new State();
        for (int tick = 0; tick < 60; tick++) {
            // forward + strafe, then strafe only, then stop: every combination of lean
            Input input = tick < 20 ? velocity(1, 1, 0, 0) : tick < 40 ? velocity(0, -1, 0, 0) : HandFlownFlight.Input.GPS_HOLD;
            HandFlownFlight.step(state, input, DJI);
            assertEquals(0, HandFlownFlight.headingYaw(state.orientation), 1e-6);
        }
        assertTrue(HandFlownFlight.upOf(state.orientation).y > 0.99, "should level out once stopped");
    }

    @Test
    void headingYawMatchesMinecraftYaw() {
        assertEquals(135, HandFlownFlight.headingYaw(HandFlownFlight.fromEuler(135, 20, 0)), 1e-6);
        assertEquals(-60, HandFlownFlight.headingYaw(HandFlownFlight.fromEuler(-60, 0, -15)), 1e-6);
    }

    @Test
    void velocityModeClimbsOnCommand() {
        State state = runDji(new State(), velocity(0, 0, 1, 0), 40);
        assertTrue(state.position.y > 5);
    }

    @Test
    void motorsOffFalls() {
        State state = run(new State(), new Input(1, 0, 0, 0, 0, Mode.ANGLE, false), 20);
        assertTrue(state.position.y < -2);
        assertTrue(state.velocity.y < 0);
    }

    @Test
    void downedDroneArcsDownAndTumblesOnlyWhenShotDown() {
        State emped = new State();
        emped.velocity.set(0, 0, 0.8);
        State shotDown = emped.copy();
        for (int tick = 0; tick < 20; tick++) {
            HandFlownFlight.stepDowned(emped, DownedFall.Params.perSecond(0.2, 4, 12, 0, 0));
            HandFlownFlight.stepDowned(shotDown, DownedFall.Params.perSecond(0.35, 8, 30, 240, 25));
        }
        assertTrue(emped.position.z > 10 && emped.position.y < 0, "glides forward and down");
        assertTrue(shotDown.position.y < emped.position.y, "a shot-down drone drops faster");
        assertEquals(1.0, emped.orientation.w, 1e-9); // attitude held
        assertTrue(Math.abs(shotDown.orientation.w) < 0.99, "tumbling");
    }
}
