package io.github.duckysmacky.combatdrones.common.config;

import io.github.duckysmacky.combatdrones.common.rules.RouteValidator;

import java.util.Collections;
import java.util.List;

/** Global server rules under {@code [general]}. */
public final class GeneralConfig {
    public static boolean blockDamageEnabled = true;
    public static double droneDamageTakenMultiplier = 1.0;
    public static double launchGraceSeconds = 1.0;
    public static int maxWaypointsPerRoute = 16;
    public static double minRouteAltitude = 5.0;
    public static double maxRouteAltitude = 120.0;
    public static double minLoiterRadius = 12.0;
    public static double maxLoiterRadius = 160.0;
    public static double maxRouteLength = 3000.0;
    public static double maxCarpetLength = 256.0;
    public static double minLaunchFuel = 0.25;
    public static double lowFuelFraction = 0.15;
    public static double maxMarkDistance = 256.0;
    public static double designateRange = 512.0;
    public static boolean worldBorderCollision = false;
    public static boolean pilotHintEnabled = true;
    public static double pilotHintRange = 48.0;
    public static List<String> ignoredTeams = Collections.singletonList("ffa");

    private GeneralConfig() {
    }

    public static RouteValidator.Limits routeLimits() {
        return new RouteValidator.Limits(maxWaypointsPerRoute, minRouteAltitude, maxRouteAltitude,
                maxRouteLength, minLoiterRadius, maxLoiterRadius);
    }

    static void load(ConfigHelper.Defaults defaults) {
        blockDamageEnabled = defaults.get("general.blockDamageEnabled", blockDamageEnabled,
                "Whether drone and munition explosions break blocks.");
        maxWaypointsPerRoute = (int) defaults.number("general.maxWaypointsPerRoute", maxWaypointsPerRoute, 1, 64,
                "Most waypoints a Mission Planner route may have.");
        maxRouteAltitude = defaults.number("general.maxRouteAltitude", maxRouteAltitude, 10, 250,
                "Highest waypoint altitude, in blocks above the launch ramp.");
        minRouteAltitude = Math.min(maxRouteAltitude, defaults.number("general.minRouteAltitude", minRouteAltitude, 0, 250,
                "Lowest waypoint altitude, in blocks above the launch ramp (at most maxRouteAltitude). A unit type's "
                        + "minLoiterAltitude raises its orbit further."));
        minLoiterRadius = defaults.number("general.minLoiterRadius", minLoiterRadius, 1, 512,
                "Tightest loiter radius, in blocks. A unit type's minLoiterRadius can raise it for that type, never lower it.");
        maxLoiterRadius = Math.max(minLoiterRadius, defaults.number("general.maxLoiterRadius", maxLoiterRadius, 1, 512,
                "Widest loiter radius, in blocks (at least minLoiterRadius). Keep it above every unit type's minLoiterRadius, "
                        + "or that type's orbiting routes are refused."));
        maxRouteLength = defaults.number("general.maxRouteLength", maxRouteLength, 100, 20000,
                "Longest total route (from the ramp through every waypoint), in blocks.");
        maxCarpetLength = defaults.number("general.maxCarpetLength", maxCarpetLength, 16, 2000,
                "Longest carpet run (blocks) a bomber's drop point may be given in the Mission Planner.");
        minLaunchFuel = defaults.number("general.minLaunchFuel", minLaunchFuel, 0, 1,
                "Share of a full tank a ramp unit needs before it may launch.");
        lowFuelFraction = defaults.number("general.lowFuelFraction", lowFuelFraction, 0, 1,
                "Fuel share at which a loitering unit stops circling: munitions dive on their last waypoint, planes fly home and land.");
        maxMarkDistance = defaults.number("general.maxMarkDistance", maxMarkDistance, 16, 1024,
                "How far a target can be marked with the Mission Planner, in blocks.");
        designateRange = defaults.number("general.designateRange", designateRange, 16, 1024,
                "How far a point can be clicked from a click-designate munition's camera, in blocks.");
        worldBorderCollision = defaults.get("general.worldBorderCollision", worldBorderCollision,
                "Whether drones and ramp units collide with (and crash into) the world border. Off: they fly through it.");
        launchGraceSeconds = defaults.number("general.launchGraceSeconds", launchGraceSeconds, 0, 5,
                "Seconds after leaving a ramp (or lifting off a runway) during which a unit cannot crash or detonate on contact.");
        droneDamageTakenMultiplier = defaults.number("general.droneDamageTakenMultiplier", droneDamageTakenMultiplier, 0, 10,
                "Multiplies all damage drones take from attacks (weapons, arrows, melee). Lower = harder to shoot down.");
        pilotHintEnabled = defaults.get("general.pilotHintEnabled", pilotHintEnabled,
                "Pilots' stand-in bodies give off radio static and a blinking red TX light.");
        pilotHintRange = defaults.number("general.pilotHintRange", pilotHintRange, 8, 64,
                "How far away a pilot's radio static can be heard, in blocks.");
        ignoredTeams = defaults.list("general.ignoredTeams", ignoredTeams,
                "Scoreboard teams (case-insensitive) whose members are not treated as teammates.");
    }

    static void addComments(ConfigHelper.Defaults defaults) {
        defaults.comment("general", "Global balance settings. On a server these apply to everyone.");
    }
}
