package io.github.duckysmacky.combatdrones.common.physics;

import io.github.duckysmacky.combatdrones.common.physics.Route.TerminalAction;
import io.github.duckysmacky.combatdrones.common.physics.Route.Waypoint;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class RouteAutopilotTest {
    private static final FixedWingFlight.Params PLANE = new FixedWingFlight.Params(1.0, 0.1);
    private static final double ORIGIN_Y = 64;

    private static FixedWingFlight.State launched() {
        FixedWingFlight.State state = new FixedWingFlight.State();
        state.position.set(0, ORIGIN_Y, 0);
        state.speed = 0.8;
        return state;
    }

    private static Route route(double x, double z, double altitude) {
        return new Route(Collections.singletonList(new Waypoint(x, z, altitude)), TerminalAction.LOITER);
    }

    /** Flies until the waypoint is passed or time runs out; returns the tick it happened, or -1. */
    private static int flyUntilReached(FixedWingFlight.State state, Route route, double minSafeY, int maxTicks) {
        int index = 0;
        for (int tick = 0; tick < maxTicks; tick++) {
            RouteAutopilot.Command command = RouteAutopilot.guide(state, route, index, ORIGIN_Y, minSafeY, PLANE, true);
            index = command.waypointIndex;
            if (index > 0) {
                return tick;
            }
            FixedWingFlight.step(state, command.controls, PLANE);
        }
        return -1;
    }

    @Test
    void unplannedCircleStaysNearbyAndReturnsOnLowFuel() {
        FixedWingFlight.State state = launched();
        RouteAutopilot.Situation clear = RouteAutopilot.Situation.basic(ORIGIN_Y, 0, true);
        for (int tick = 0; tick < 1000; tick++) {
            RouteAutopilot.Command command = RouteAutopilot.circle(state, clear, PLANE);
            assertEquals(0, command.waypointIndex);
            FixedWingFlight.step(state, command.controls, PLANE);
            assertTrue(Math.hypot(state.position.x, state.position.z) < 150);
        }
        Route.Runway home = new Route.Runway(java.util.UUID.randomUUID(), 500, 60, 500, 0, 10, 3);
        RouteAutopilot.Situation low = new RouteAutopilot.Situation(ORIGIN_Y, 0, true, 0.05, 0.1, false, 0, home, true);
        assertEquals(RouteAutopilot.Phase.RETURN, RouteAutopilot.circle(state, low, PLANE).phase);
    }

    @Test
    void holdHeadingTurnsOntoTheHeadingAndKeepsItsHeight() {
        FixedWingFlight.State state = launched();
        state.bank = 30;
        for (int tick = 0; tick < 400; tick++) {
            FixedWingFlight.step(state, RouteAutopilot.holdHeading(state, 90, ORIGIN_Y + 10, 0.6, true), PLANE);
        }
        assertEquals(90, state.heading, 1.0);
        assertEquals(ORIGIN_Y + 10, state.position.y, 1.5);
        assertEquals(0, state.bank, 1.0);
    }

    @Test
    void reachesAWaypointBehindItAtTheRightAltitude() {
        FixedWingFlight.State state = launched();
        // Behind and to the side of the launch heading, 30 blocks up: needs a turn and a climb
        int tick = flyUntilReached(state, route(150, -100, 30), 0, 1200);
        assertTrue(tick > 0, "should reach the waypoint");
        assertEquals(ORIGIN_Y + 30, state.position.y, 4);
    }

    @Test
    void reachesWaypointsInsideItsTurningCircle() {
        FixedWingFlight.Params[] planes = {new FixedWingFlight.Params(1.05, 0.045, 0.7), new FixedWingFlight.Params(0.72, 0.036, 0.5),
                new FixedWingFlight.Params(1.25, 0.11, 1.55, 1.45), new FixedWingFlight.Params(1.125, 0.08, 1.2)};
        for (FixedWingFlight.Params plane : planes) {
            for (Route.Speed speed : Route.Speed.values()) {
                for (int bank = -50; bank <= 50; bank += 50) {
                    for (int x = -60; x <= 60; x += 5) {
                        for (int z = -60; z <= 60; z += 5) {
                            assertReached(plane, new Waypoint(x, z, 0, speed), bank);
                        }
                    }
                }
            }
        }
    }

    private static void assertReached(FixedWingFlight.Params plane, Waypoint waypoint, double bank) {
        FixedWingFlight.State state = launched();
        state.speed = plane.maxSpeed;
        state.bank = bank;
        Route route = new Route(Collections.singletonList(waypoint), TerminalAction.LOITER);
        for (int tick = 0; tick < 800; tick++) {
            RouteAutopilot.Command command = RouteAutopilot.guide(state, route, 0, ORIGIN_Y, 0, plane, true);
            if (command.waypointIndex > 0) {
                return;
            }
            FixedWingFlight.step(state, command.controls, plane);
        }
        fail("circles " + waypoint.x + ", " + waypoint.z + " at " + waypoint.speed + " without reaching it, top speed " + plane.maxSpeed);
    }

    @Test
    void loitersInACircleAroundTheLastWaypoint() {
        FixedWingFlight.State state = launched();
        Route route = route(0, 80, 20);
        int index = 0;
        for (int tick = 0; tick < 1500; tick++) {
            RouteAutopilot.Command command = RouteAutopilot.guide(state, route, index, ORIGIN_Y, 0, PLANE, true);
            index = command.waypointIndex;
            FixedWingFlight.step(state, command.controls, PLANE);
            if (tick > 1200) {
                double distance = Math.hypot(state.position.x, state.position.z - 80);
                assertTrue(distance > 10 && distance < 45, "orbit drifted to " + distance);
            }
        }
        assertEquals(1, index, "should be orbiting after the only waypoint");
    }

    @Test
    void terrainFloorOverridesAWaypointThatIsTooLow() {
        FixedWingFlight.State state = launched();
        Route route = route(0, 2000, 10);
        int index = 0;
        for (int tick = 0; tick < 500; tick++) {
            RouteAutopilot.Command command = RouteAutopilot.guide(state, route, index, ORIGIN_Y, 120, PLANE, true);
            index = command.waypointIndex;
            FixedWingFlight.step(state, command.controls, PLANE);
        }
        assertTrue(state.position.y > 115, "should climb over the terrain floor, got " + state.position.y);
    }

    @Test
    void slowerLegsFlySlower() {
        FixedWingFlight.State slow = launched();
        FixedWingFlight.State fast = launched();
        Route slowRoute = new Route(Collections.singletonList(new Waypoint(0, 3000, 0, Route.Speed.SLOW)), TerminalAction.LOITER);
        Route fastRoute = new Route(Collections.singletonList(new Waypoint(0, 3000, 0, Route.Speed.FAST)), TerminalAction.LOITER);
        for (int tick = 0; tick < 300; tick++) {
            FixedWingFlight.step(slow, RouteAutopilot.guide(slow, slowRoute, 0, ORIGIN_Y, 0, PLANE, true).controls, PLANE);
            FixedWingFlight.step(fast, RouteAutopilot.guide(fast, fastRoute, 0, ORIGIN_Y, 0, PLANE, true).controls, PLANE);
        }
        assertEquals(0.5, slow.speed, 0.05);
        assertEquals(0.8, fast.speed, 0.05);
    }

    @Test
    void loiterRadiusIsRespected() {
        FixedWingFlight.State state = launched();
        Route route = new Route(Collections.singletonList(new Waypoint(0, 80, 20, Route.Speed.MEDIUM)), TerminalAction.LOITER, 60);
        int index = 0;
        for (int tick = 0; tick < 2500; tick++) {
            RouteAutopilot.Command command = RouteAutopilot.guide(state, route, index, ORIGIN_Y, 0, PLANE, true);
            index = command.waypointIndex;
            FixedWingFlight.step(state, command.controls, PLANE);
            if (tick > 2000) {
                double distance = Math.hypot(state.position.x, state.position.z - 80);
                assertTrue(distance > 45 && distance < 75, "wide orbit drifted to " + distance);
            }
        }
    }

    @Test
    void withoutFuelItGlidesDown() {
        FixedWingFlight.State state = launched();
        Route route = route(0, 500, 30);
        for (int tick = 0; tick < 200; tick++) {
            RouteAutopilot.Command command = RouteAutopilot.guide(state, route, 0, ORIGIN_Y, 0, PLANE, false);
            assertTrue(!command.controls.engineOn);
            FixedWingFlight.step(state, command.controls, PLANE);
        }
        assertTrue(state.position.y < ORIGIN_Y - 10);
    }

    private static RouteAutopilot.Situation situation(double fuelFraction, boolean warhead) {
        return new RouteAutopilot.Situation(ORIGIN_Y, 0, true, fuelFraction, 0.15, warhead, ORIGIN_Y,
                new Route.Runway(new java.util.UUID(0, 1), 0, ORIGIN_Y, 0, 0, 6, 2), true);
    }

    /** Flies until the plane reaches the ground plane at {@code groundY}; returns where it touched, or null. */
    private static FixedWingFlight.State flyToGround(FixedWingFlight.State state, Route route, RouteAutopilot.Situation situation,
                                                     double groundY, int maxTicks) {
        int index = 0;
        for (int tick = 0; tick < maxTicks; tick++) {
            RouteAutopilot.Command command = RouteAutopilot.guide(state, route, index, situation, PLANE);
            index = command.waypointIndex;
            FixedWingFlight.step(state, command.controls, PLANE);
            if (state.position.y <= groundY) {
                return state;
            }
        }
        return null;
    }

    @Test
    void diveHitsTheGroundUnderTheLastWaypoint() {
        FixedWingFlight.State state = launched();
        Route route = new Route(Collections.singletonList(new Waypoint(0, 150, 40)), TerminalAction.DIVE);
        FixedWingFlight.State impact = flyToGround(state, route, situation(1, true), ORIGIN_Y, 2000);
        assertTrue(impact != null, "should dive into the ground");
        assertTrue(Math.hypot(impact.position.x, impact.position.z - 150) < 3, "should hit within 3 blocks of the point, hit " + impact.position);
    }

    @Test
    void destroyHitsTheMarkedTarget() {
        FixedWingFlight.State state = launched();
        Route route = new Route(Collections.singletonList(new Waypoint(0, 100, 40)), TerminalAction.DESTROY)
                .withTarget(new Route.Target(120, ORIGIN_Y - 5, 220));
        FixedWingFlight.State impact = flyToGround(state, route, situation(1, true), ORIGIN_Y - 5, 3000);
        assertTrue(impact != null, "should reach the target");
        assertTrue(Math.hypot(impact.position.x - 120, impact.position.z - 220) < 3, "should hit within 3 blocks of the target, hit " + impact.position);
    }

    @Test
    void lowFuelEndsTheLoiter() {
        Route route = route(0, 10, 30);
        FixedWingFlight.State munition = launched();
        munition.position.set(0, ORIGIN_Y + 30, 10);
        assertEquals(RouteAutopilot.Phase.STRIKE, RouteAutopilot.guide(munition, route, 1, situation(0.1, true), PLANE).phase);
        assertEquals(RouteAutopilot.Phase.LOITER, RouteAutopilot.guide(munition, route, 1, situation(0.5, true), PLANE).phase);
        FixedWingFlight.State gunship = launched();
        gunship.position.set(0, ORIGIN_Y + 30, 10);
        assertEquals(RouteAutopilot.Phase.RETURN, RouteAutopilot.guide(gunship, route, 1, situation(0.1, false), PLANE).phase);
    }

    @Test
    void fastMunitionComesRoundWideEnoughToDive() {
        // Turn circle wider than the dive cone: it has to extend before turning back, or it circles forever
        FixedWingFlight.Params fast = new FixedWingFlight.Params(1.5, 0.15);
        FixedWingFlight.State state = launched();
        state.position.set(80, ORIGIN_Y + 30, 0);
        state.heading = 90;
        state.speed = 1.2;
        Route route = new Route(Collections.singletonList(new Waypoint(0, 0, 30)), TerminalAction.DESTROY)
                .withTarget(new Route.Target(-20, ORIGIN_Y - 1, -60));
        int index = 0;
        for (int tick = 0; tick < 3000 && state.position.y > ORIGIN_Y - 1; tick++) {
            RouteAutopilot.Command command = RouteAutopilot.guide(state, route, index, situation(1, true), fast);
            index = command.waypointIndex;
            FixedWingFlight.step(state, command.controls, fast);
        }
        assertTrue(state.position.y <= ORIGIN_Y - 1, "should dive into the target");
        assertTrue(Math.hypot(state.position.x + 20, state.position.z + 60) < 3, "should hit within 3 blocks, hit " + state.position);
    }

    @Test
    void loopFliesTheRouteAgain() {
        FixedWingFlight.State state = launched();
        Route route = new Route(Arrays.asList(new Waypoint(0, 150, 30), new Waypoint(150, 150, 30)), TerminalAction.LOOP);
        int index = 0;
        boolean wrapped = false;
        for (int tick = 0; tick < 1500 && !wrapped; tick++) {
            RouteAutopilot.Command command = RouteAutopilot.guide(state, route, index, situation(1, false), PLANE);
            wrapped = index == 1 && command.waypointIndex == 0;
            index = command.waypointIndex;
            assertEquals(RouteAutopilot.Phase.ROUTE, command.phase);
            FixedWingFlight.step(state, command.controls, PLANE);
        }
        assertTrue(wrapped, "should head back to the first waypoint after the last");
    }

    @Test
    void lowFuelLoopHeadsHome() {
        FixedWingFlight.State state = launched();
        state.position.set(150, ORIGIN_Y + 30, 150);
        Route route = new Route(Arrays.asList(new Waypoint(0, 150, 30), new Waypoint(150, 150, 30)), TerminalAction.LOOP);
        RouteAutopilot.Phase phase = RouteAutopilot.guide(state, route, 1, situation(0.1, false), PLANE).phase;
        assertEquals(RouteAutopilot.Phase.RETURN, phase);
    }

    @Test
    void lowFuelLoopLeavesItsLapAtOnce() {
        Route route = new Route(Arrays.asList(new Waypoint(0, 150, 30), new Waypoint(150, 150, 30)), TerminalAction.LOOP);
        FixedWingFlight.State state = launched();
        state.position.set(150, ORIGIN_Y + 30, 150);
        RouteAutopilot.Command command = RouteAutopilot.guide(state, route, 0, situation(0.1, false), PLANE);
        assertEquals(RouteAutopilot.Phase.RETURN, command.phase);
        assertEquals(0, command.waypointIndex);
    }

    @Test
    void continueFliesStraightOnAtTheLastHeightAndSpeed() {
        FixedWingFlight.State state = launched();
        state.heading = 90;
        state.bank = 30;
        Route route = new Route(Collections.singletonList(new Waypoint(0, 0, 30, Route.Speed.SLOW)), TerminalAction.CONTINUE);
        double heading = 0;
        for (int tick = 0; tick < 800; tick++) {
            RouteAutopilot.Command command = RouteAutopilot.guide(state, route, 1, situation(1, false), PLANE);
            assertEquals(1, command.waypointIndex);
            assertEquals(RouteAutopilot.Phase.ROUTE, command.phase);
            FixedWingFlight.step(state, command.controls, PLANE);
            if (tick == 100) {
                heading = state.heading;
            }
        }
        assertEquals(heading, state.heading, 1.0);
        assertEquals(ORIGIN_Y + 30, state.position.y, 1.5);
        assertEquals(Route.Speed.SLOW.fraction, state.speed, 0.05);
    }

    @Test
    void lowFuelContinueHeadsHome() {
        Route route = new Route(Collections.singletonList(new Waypoint(0, 150, 30)), TerminalAction.CONTINUE);
        FixedWingFlight.State state = launched();
        state.position.set(150, ORIGIN_Y + 30, 150);
        assertEquals(RouteAutopilot.Phase.RETURN, RouteAutopilot.guide(state, route, 1, situation(0.1, false), PLANE).phase);
    }

    @Test
    void singleWaypointLoopCirclesAtTheLoiterRadius() {
        FixedWingFlight.State state = launched();
        Route route = new Route(Collections.singletonList(new Waypoint(0, 80, 20)), TerminalAction.LOOP, 50);
        int index = 0;
        double nearest = Double.MAX_VALUE;
        double farthest = 0;
        for (int tick = 0; tick < 2000; tick++) {
            RouteAutopilot.Command command = RouteAutopilot.guide(state, route, index, situation(1, false), PLANE);
            index = command.waypointIndex;
            FixedWingFlight.step(state, command.controls, PLANE);
            if (tick > 1400) {
                double distance = Math.hypot(state.position.x, state.position.z - 80);
                nearest = Math.min(nearest, distance);
                farthest = Math.max(farthest, distance);
            }
        }
        assertTrue(nearest > 38 && farthest < 62, "should circle at about 50 blocks, was " + nearest + ".." + farthest);
    }

    /** Light loitering munition stats (loitering_light.json). */
    private static final FixedWingFlight.Params LIGHT_MUNITION = new FixedWingFlight.Params(1.2, 0.2, 2.75);

    /**
     * Pursues a designated point from {@code (0, ORIGIN_Y + 40, 0)} heading +Z at speed 1.5 until it reaches the
     * target's height over flat ground (terrain floor 6 blocks up, as the entity gives it); checks it hits, never
     * climbs and never wanders off.
     */
    private static void assertPursuitHits(double targetX, double targetZ) {
        double minSafeY = ORIGIN_Y + 6;
        double targetY = ORIGIN_Y;
        FixedWingFlight.State state = launched();
        state.position.set(0, ORIGIN_Y + 40, 0);
        state.speed = 1.5;
        double startY = state.position.y;
        double farthest = 0;
        int tick = 0;
        for (; tick < 600 && state.position.y > targetY; tick++) {
            FixedWingFlight.step(state, RouteAutopilot.pursue(state, targetX, targetY, targetZ, minSafeY, LIGHT_MUNITION, true), LIGHT_MUNITION);
            assertTrue(state.position.y <= startY + 0.5, "should never climb, reached y " + state.position.y);
            farthest = Math.max(farthest, Math.hypot(state.position.x - targetX, state.position.z - targetZ));
        }
        String run = "target " + targetX + ", " + targetZ + ": ";
        assertTrue(state.position.y <= targetY, run + "should reach the target, ended at " + state.position);
        assertTrue(Math.hypot(state.position.x - targetX, state.position.z - targetZ) < 3, run + "should hit within 3 blocks, hit " + state.position);
        // The old route strike took up to 160 ticks and strayed ~95 blocks on these
        assertTrue(tick < 120, run + "should hit within 6 s, took " + tick + " ticks");
        assertTrue(farthest < 65, run + "should stay close, strayed " + farthest + " blocks away");
    }

    @Test
    void pursuitDivesOnATargetAhead() {
        assertPursuitHits(0, 60);
    }

    @Test
    void pursuitTurnsStraightInOnATargetOffToTheSide() {
        // 120 degrees off the nose, and right behind
        assertPursuitHits(-50, -30);
        assertPursuitHits(0, -40);
    }

    @Test
    void pursuitSpiralsDownOnATargetTooSteepToDive() {
        assertPursuitHits(0, 8);
        assertPursuitHits(5, 0);
    }

    @Test
    void createLoiterRoutePlacesTangentOrbitAtCurrentHeight() {
        FixedWingFlight.Params gunship = new FixedWingFlight.Params(0.95, 0.05, 0.95);
        FixedWingFlight.State state = launched();
        state.position.set(100, ORIGIN_Y + 90, 200);
        state.heading = 0; // +Z, starboard is -X
        state.speed = 0.85;

        Route generated = RouteAutopilot.createLoiterRoute(state, ORIGIN_Y, 70, gunship, null);
        assertTrue(generated.endsInOrbit());
        assertEquals(70, generated.getLoiterRadius(), 1e-6);
        Waypoint center = generated.get(0);
        assertEquals(30, center.x, 1e-6);
        assertEquals(200, center.z, 1e-6);
        assertEquals(90, center.altitude, 1e-6);

        double fixedFraction = 0.55 / gunship.maxSpeed;
        RouteAutopilot.Situation sit = new RouteAutopilot.Situation(ORIGIN_Y, 0, true, 1.0, 0.15, false, Double.NaN, null, true, fixedFraction);
        for (int tick = 0; tick < 600; tick++) {
            RouteAutopilot.Command command = RouteAutopilot.guide(state, generated, generated.size(), sit, gunship);
            assertEquals(RouteAutopilot.Phase.LOITER, command.phase);
            FixedWingFlight.step(state, command.controls, gunship);
        }
        double distance = Math.hypot(state.position.x - center.x, state.position.z - center.z);
        assertTrue(distance > 58 && distance < 82, "orbit should stay near radius 70, was " + distance);
        assertEquals(ORIGIN_Y + 90, state.position.y, 2.0);
        assertEquals(0.55, state.speed, 0.04);
    }

    @Test
    void fixedSpeedFractionOverridesWaypointSpeedInGunneryMode() {
        FixedWingFlight.Params gunship = new FixedWingFlight.Params(0.95, 0.05, 0.95);
        FixedWingFlight.State state = launched();
        state.position.set(0, ORIGIN_Y + 80, 0);
        state.speed = 0.95;
        Route fastRoute = new Route(Collections.singletonList(new Waypoint(0, 3000, 80, Route.Speed.FAST)), TerminalAction.LOITER, 70);
        double fixedFraction = 0.55 / gunship.maxSpeed;
        RouteAutopilot.Situation sit = new RouteAutopilot.Situation(ORIGIN_Y, 0, true, 1.0, 0.15, false, Double.NaN, null, true, fixedFraction);

        for (int tick = 0; tick < 400; tick++) {
            RouteAutopilot.Command command = RouteAutopilot.guide(state, fastRoute, 0, sit, gunship);
            FixedWingFlight.step(state, command.controls, gunship);
        }
        assertEquals(0.55, state.speed, 0.04);
    }
}
