package io.github.duckysmacky.combatdrones.common.rules;

import io.github.duckysmacky.combatdrones.common.physics.Route;
import io.github.duckysmacky.combatdrones.common.physics.Route.TerminalAction;
import io.github.duckysmacky.combatdrones.common.physics.Route.Waypoint;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class RouteValidatorTest {
    private static final RouteValidator.Limits LIMITS = new RouteValidator.Limits(3, 5, 100, 500, 12, 160);
    private static final Set<TerminalAction> MUNITION = RouteValidator.allowedTerminals(true, false);

    private static String validate(TerminalAction terminal, Waypoint... waypoints) {
        return RouteValidator.validate(new Route(Arrays.asList(waypoints), terminal), 0, 0, LIMITS, MUNITION);
    }

    @Test
    void acceptsAReasonableRoute() {
        assertNull(validate(TerminalAction.DIVE, new Waypoint(100, 0, 30), new Waypoint(100, 100, 40)));
    }

    @Test
    void rejectsEmptyAndOversizedRoutes() {
        assertEquals("message.combat_drones.route.empty", RouteValidator.validate(Route.empty(TerminalAction.LOITER), 0, 0, LIMITS, MUNITION));
        // Straight back to land on a runway needs no waypoints
        assertNull(RouteValidator.validate(Route.empty(TerminalAction.RETURN), 0, 0, LIMITS, RouteValidator.allowedTerminals(true, true)));
        Waypoint point = new Waypoint(10, 10, 30);
        assertEquals("message.combat_drones.route.too_many_waypoints", validate(TerminalAction.LOITER, point, point, point, point));
    }

    @Test
    void rejectsBadAltitudeAndLength() {
        assertEquals("message.combat_drones.route.altitude", validate(TerminalAction.LOITER, new Waypoint(10, 10, 2)));
        assertEquals("message.combat_drones.route.altitude", validate(TerminalAction.LOITER, new Waypoint(10, 10, 150)));
        assertEquals("message.combat_drones.route.too_long", validate(TerminalAction.LOITER, new Waypoint(400, 0, 30), new Waypoint(0, 0, 30)));
        assertEquals("message.combat_drones.route.invalid", validate(TerminalAction.LOITER, new Waypoint(Double.NaN, 0, 30)));
    }

    @Test
    void terminalActionMustSuitTheUnit() {
        assertEquals("message.combat_drones.route.bad_terminal", validate(TerminalAction.LOOP, new Waypoint(10, 10, 30)));
        Set<TerminalAction> recon = RouteValidator.allowedTerminals(false, false);
        assertNull(RouteValidator.validate(new Route(Collections.singletonList(new Waypoint(10, 10, 30)), TerminalAction.LOOP), 0, 0, LIMITS, recon));
    }

    @Test
    void onlyPlanesAndReconLoopOrContinue() {
        for (TerminalAction action : Arrays.asList(TerminalAction.LOOP, TerminalAction.CONTINUE)) {
            assertEquals(false, MUNITION.contains(action));
            assertEquals(true, RouteValidator.allowedTerminals(true, true).contains(action));
            assertEquals(true, RouteValidator.allowedTerminals(false, false).contains(action));
        }
    }

    @Test
    void loopLengthCountsTheClosingLeg() {
        Route route = new Route(Arrays.asList(new Waypoint(30, 40, 20), new Waypoint(30, 0, 20)), TerminalAction.LOOP);
        assertEquals(90 + 40, route.length(0, 0), 1e-9);
        Route single = new Route(Collections.singletonList(new Waypoint(30, 40, 20)), TerminalAction.LOOP);
        assertEquals(50, single.length(0, 0), 1e-9);
    }

    @Test
    void loiterRadiusMustBeSensible() {
        Route tight = new Route(Collections.singletonList(new Waypoint(10, 10, 30)), TerminalAction.LOITER, 4);
        assertEquals("message.combat_drones.route.loiter_radius", RouteValidator.validate(tight, 0, 0, LIMITS, MUNITION));
        Route wide = new Route(Collections.singletonList(new Waypoint(10, 10, 30)), TerminalAction.LOITER, 200);
        assertEquals("message.combat_drones.route.loiter_radius", RouteValidator.validate(wide, 0, 0, LIMITS, MUNITION));
        // The bounds come from the limits (config), not constants
        RouteValidator.Limits roomy = new RouteValidator.Limits(3, 1, 100, 500, 2, 300);
        assertNull(RouteValidator.validate(tight, 0, 0, roomy, MUNITION));
        assertNull(RouteValidator.validate(wide, 0, 0, roomy, MUNITION));
        assertNull(validateWith(roomy, new Waypoint(10, 10, 2)));
    }

    private static String validateWith(RouteValidator.Limits limits, Waypoint waypoint) {
        return RouteValidator.validate(new Route(Collections.singletonList(waypoint), TerminalAction.LOITER), 0, 0, limits, MUNITION);
    }

    @Test
    void loiterMinimumsRaiseOnlyAnOrbit() {
        Route loiter = new Route(Arrays.asList(new Waypoint(0, 0, 30), new Waypoint(10, 10, 40)), TerminalAction.LOITER, 24)
                .withLoiterMinimums(60, 50);
        assertEquals(30, loiter.get(0).altitude, 1e-9);
        assertEquals(60, loiter.get(1).altitude, 1e-9);
        assertEquals(50, loiter.getLoiterRadius(), 1e-9);
        Route high = new Route(Collections.singletonList(new Waypoint(10, 10, 90)), TerminalAction.LOOP, 80).withLoiterMinimums(60, 50);
        assertEquals(90, high.get(0).altitude, 1e-9);
        assertEquals(80, high.getLoiterRadius(), 1e-9);
        Route loop = new Route(Arrays.asList(new Waypoint(0, 0, 30), new Waypoint(10, 10, 30)), TerminalAction.LOOP).withLoiterMinimums(60, 50);
        assertEquals(30, loop.get(1).altitude, 1e-9);
    }

    @Test
    void dropLimitClampsCarpetsAndStripsWhatCannotDrop() {
        Route route = new Route(Arrays.asList(new Waypoint(0, 0, 30).withDrop(0), new Waypoint(10, 10, 30).withDrop(500),
                new Waypoint(20, 20, 30).withDrop(Double.NaN), new Waypoint(30, 30, 30)), TerminalAction.LOITER);
        Route limited = route.withDropLimit(256);
        assertEquals(0, limited.get(0).dropLength, 1e-9);
        assertEquals(256, limited.get(1).dropLength, 1e-9);
        assertEquals(false, limited.get(2).isDrop());
        assertEquals(false, limited.get(3).isDrop());
        Route stripped = route.withDropLimit(Route.NO_DROP);
        assertEquals(false, stripped.get(0).isDrop());
        assertEquals(false, stripped.get(1).isDrop());
        // Edits keep the drop
        assertEquals(500, route.get(1).withAltitude(50).withSpeed(Route.Speed.SLOW).withPosition(1, 2).dropLength, 1e-9);
    }

    @Test
    void lengthIncludesTheLegFromLaunch() {
        Route route = new Route(Arrays.asList(new Waypoint(30, 40, 20), new Waypoint(30, 0, 20)), TerminalAction.LOITER);
        assertEquals(90, route.length(0, 0), 1e-9);
    }

    @Test
    void destroyNeedsANearbyTarget() {
        Route route = new Route(Collections.singletonList(new Waypoint(10, 10, 30)), TerminalAction.DESTROY);
        assertEquals("message.combat_drones.route.no_target", RouteValidator.validate(route, 0, 0, LIMITS, MUNITION));
        assertNull(RouteValidator.validate(route.withTarget(new Route.Target(50, 64, 50)), 0, 0, LIMITS, MUNITION));
        assertEquals("message.combat_drones.route.target_too_far",
                RouteValidator.validate(route.withTarget(new Route.Target(5000, 64, 0)), 0, 0, LIMITS, MUNITION));
        assertEquals("message.combat_drones.route.invalid",
                RouteValidator.validate(route.withTarget(new Route.Target(50, Double.NaN, 50)), 0, 0, LIMITS, MUNITION));
    }
}
