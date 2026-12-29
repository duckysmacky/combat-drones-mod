package io.github.duckysmacky.combatdrones.common.config;

import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.physics.DownedFall;

/** Shot-down and EMP-disabled vehicle state settings under {@code [states.shot_down]} and {@code [states.emped]}. */
public final class StatesConfig {
    // [states.shot_down]
    public static boolean shotDownPlanes = true;
    public static boolean shotDownDrones = false;
    public static boolean shotDownMunitions = false;
    public static double shotDownFallingHP = 40.0;
    public static double shotDownGraceSeconds = 0.5;
    public static double shotDownDrag = 0.08;
    public static double shotDownFallAcceleration = 4.0;
    public static double shotDownMaxFallSpeed = 25.0;
    public static double shotDownRollDegreesPerSecond = 90.0;
    public static double shotDownTurnDegreesPerSecond = 12.0;

    // [states.emped] - unified EMP effect for station, blast and gun
    public static boolean empedPlanes = true;
    public static boolean empedDrones = true;
    public static boolean empedMunitions = true;
    public static boolean empedMissiles = true;
    public static double empedDrag = 0.1;
    public static double empedFallAcceleration = 3.0;
    public static double empedMaxFallSpeed = 12.0;
    public static double empedCrashBlastPower = 5.0;
    public static String empedOnContact = "disable";
    public static double empedDisableSeconds = 5.0;
    public static double empedDestroyBlastPower = 5.0;
    public static String empedSpares = "team";

    private StatesConfig() {
    }

    public static boolean isShotDownEnabled(VehicleType.Category category) {
        switch (category) {
            case PLANE:
                return shotDownPlanes;
            case DRONE:
                return shotDownDrones;
            case MUNITION:
                return shotDownMunitions;
            default:
                return false;
        }
    }

    public static boolean isEmpedEnabled(VehicleType.Category category) {
        switch (category) {
            case PLANE:
                return empedPlanes;
            case DRONE:
                return empedDrones;
            case MUNITION:
                return empedMunitions;
            default:
                return empedMissiles;
        }
    }

    public static DownedFall.Params shotDownFall() {
        return DownedFall.Params.perSecond(shotDownDrag, shotDownFallAcceleration, shotDownMaxFallSpeed,
                shotDownRollDegreesPerSecond, shotDownTurnDegreesPerSecond);
    }

    public static DownedFall.Params empedFall() {
        return DownedFall.Params.perSecond(empedDrag, empedFallAcceleration, empedMaxFallSpeed, 0, 0);
    }

    public static double[] syncedFall() {
        return new double[]{shotDownDrag, shotDownFallAcceleration, shotDownMaxFallSpeed, shotDownRollDegreesPerSecond,
                shotDownTurnDegreesPerSecond, empedDrag, empedFallAcceleration, empedMaxFallSpeed};
    }

    public static void applySyncedFall(double[] fall) {
        shotDownDrag = ConfigHelper.clamp(fall[0], 0, 0.99);
        shotDownFallAcceleration = ConfigHelper.clamp(fall[1], 0.5, 40);
        shotDownMaxFallSpeed = ConfigHelper.clamp(fall[2], 2, 80);
        shotDownRollDegreesPerSecond = ConfigHelper.clamp(fall[3], 0, 1440);
        shotDownTurnDegreesPerSecond = ConfigHelper.clamp(fall[4], 0, 180);
        empedDrag = ConfigHelper.clamp(fall[5], 0, 0.99);
        empedFallAcceleration = ConfigHelper.clamp(fall[6], 0.5, 40);
        empedMaxFallSpeed = ConfigHelper.clamp(fall[7], 2, 80);
    }

    static void load(ConfigHelper.Defaults defaults) {
        shotDownPlanes = defaults.get("states.shot_down.planes", shotDownPlanes,
                "Planes shot to 0 HP go down burning instead of exploding at once.");
        shotDownDrones = defaults.get("states.shot_down.drones", shotDownDrones,
                "The same for hand-flown drones.");
        shotDownMunitions = defaults.get("states.shot_down.munitions", shotDownMunitions,
                "The same for loitering munitions.");
        shotDownFallingHP = defaults.number("states.shot_down.fallingHP", shotDownFallingHP, 1, 1000,
                "Health a vehicle going down has left.");
        shotDownGraceSeconds = defaults.number("states.shot_down.graceSeconds", shotDownGraceSeconds, 0, 5,
                "Seconds a vehicle that just went down ignores further damage.");
        shotDownDrag = defaults.number("states.shot_down.drag", shotDownDrag, 0, 0.99,
                "Share of forward speed a vehicle going down loses per second.");
        shotDownFallAcceleration = defaults.number("states.shot_down.fallAcceleration", shotDownFallAcceleration, 0.5, 40,
                "Downward acceleration of a vehicle going down, in blocks/s^2.");
        shotDownMaxFallSpeed = defaults.number("states.shot_down.maxFallSpeed", shotDownMaxFallSpeed, 2, 80,
                "Maximum fall speed of a vehicle going down, in blocks/s.");
        shotDownRollDegreesPerSecond = defaults.number("states.shot_down.rollDegreesPerSecond", shotDownRollDegreesPerSecond, 0, 1440,
                "Roll rate of a plane going down, in degrees/s.");
        shotDownTurnDegreesPerSecond = defaults.number("states.shot_down.turnDegreesPerSecond", shotDownTurnDegreesPerSecond, 0, 180,
                "Spiral turn rate of a vehicle going down, in degrees/s.");

        empedPlanes = defaults.get("states.emped.planes", empedPlanes,
                "Planes hit by a disable-mode EMP glide down out of control and recover when it wears off.");
        empedDrones = defaults.get("states.emped.drones", empedDrones, "The same for hand-flown drones.");
        empedMunitions = defaults.get("states.emped.munitions", empedMunitions, "The same for loitering munitions.");
        empedMissiles = defaults.get("states.emped.missiles", empedMissiles, "The same for cruise missiles.");
        empedDrag = defaults.number("states.emped.drag", empedDrag, 0, 0.99,
                "Share of forward speed an EMP-disabled vehicle loses per second.");
        empedFallAcceleration = defaults.number("states.emped.fallAcceleration", empedFallAcceleration, 0.5, 40,
                "Downward acceleration of an EMP-disabled vehicle, in blocks/s^2.");
        empedMaxFallSpeed = defaults.number("states.emped.maxFallSpeed", empedMaxFallSpeed, 2, 80,
                "Maximum fall speed of an EMP-disabled vehicle, in blocks/s.");
        empedCrashBlastPower = defaults.number("states.emped.crashBlastPower", empedCrashBlastPower, 0, 10,
                "Blast of an EMP-disabled vehicle hitting anything (vanilla TNT = 4).");
        empedOnContact = defaults.choice("states.emped.onContact", empedOnContact, ConfigHelper.ON_CONTACT,
                "Effect of EMP fields (station, blast and gun) on flying vehicles: disable or destroy.");
        empedDisableSeconds = defaults.number("states.emped.disableSeconds", empedDisableSeconds, 0.5, 120,
                "Duration an EMP-disabled vehicle stays disabled, in seconds.");
        empedDestroyBlastPower = defaults.number("states.emped.destroyBlastPower", empedDestroyBlastPower, 0, 10,
                "Blast power of a vehicle destroyed by an EMP field (vanilla TNT = 4).");
        empedSpares = defaults.choice("states.emped.spares", empedSpares, ConfigHelper.SPARES,
                "Whose vehicles EMP fields leave alone: none, owner, or team (owner and scoreboard teammates).");
    }

    static void addComments(ConfigHelper.Defaults defaults) {
        defaults.comment("states", "What happens to vehicles that are shot down or hit by an EMP.");
        defaults.comment("states.shot_down", "Shot down (0 HP): loses control and falls burning.");
        defaults.comment("states.emped", "Unified EMP effect shared by the EMP station, EMP blast and EMP gun.");
    }
}
