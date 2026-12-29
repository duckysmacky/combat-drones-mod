package io.github.duckysmacky.combatdrones.common.config;

/** Placed station settings under {@code [stations.<id>]}. */
public final class StationsConfig {
    // stations.launch_ramp
    public static double launchRampHealth = 20.0;

    // stations.runway
    public static double runwayHealth = 20.0;
    public static double runwaySpoolUpSeconds = 3.0;
    public static double runwayLiftoffSpeed = 0.5;
    public static double runwayClimbOutHeight = 8.0;

    // stations.missile_pad
    public static double missilePadHealth = 20.0;

    // stations.emp_station (health/radius/charge only; effect lives in states.emped)
    public static double stationHealth = 40.0;
    public static double stationRadius = 24.0;
    public static double stationDischargePerSecond = 4.0;
    public static double stationRechargePerSecond = 2.0;

    // stations.sam_launcher
    public static double samHealth = 40.0;
    public static int samCapacity = 4;
    public static double samRadarRange = 96.0;
    public static double samMinRange = 6.0;
    public static double samMinAltitude = 10.0;
    public static double samLockSeconds = 5.0;
    public static double samSalvoSeconds = 10.0;
    public static double samSlewDegreesPerTick = 8.0;
    public static String samSpares = "team";

    // stations.mlrs
    public static double artilleryHealth = 60.0;
    public static int artilleryTubes = 12;
    public static double artilleryMinRange = 48.0;
    public static double artillerySpread = 14.0;
    public static double artilleryLayingSeconds = 3.0;
    public static int artilleryRippleTicks = 6;

    private StationsConfig() {
    }

    static void load(ConfigHelper.Defaults defaults) {
        launchRampHealth = defaults.number("stations.launch_ramp.health", launchRampHealth, 1, 1000,
                "Munition Ramp maximum health in HP (half-hearts).");

        runwayHealth = defaults.number("stations.runway.health", runwayHealth, 1, 1000,
                "Maximum health in HP of both Light and Heavy Runways.");
        runwaySpoolUpSeconds = defaults.number("stations.runway.spoolUpSeconds", runwaySpoolUpSeconds, 0, 30,
                "Seconds a plane spools up before rolling.");
        runwayLiftoffSpeed = defaults.number("stations.runway.liftoffSpeed", runwayLiftoffSpeed, 0.45, 1,
                "Liftoff speed as a share of top speed.");
        runwayClimbOutHeight = defaults.number("stations.runway.climbOutHeight", runwayClimbOutHeight, 2, 64,
                "Initial climb height above the runway before turning onto the route, in blocks.");

        missilePadHealth = defaults.number("stations.missile_pad.health", missilePadHealth, 1, 1000,
                "Missile Launch Pad maximum health in HP (half-hearts).");

        stationHealth = defaults.number("stations.emp_station.health", stationHealth, 1, 1000,
                "EMP Field Station maximum health in HP (half-hearts).");
        stationRadius = defaults.number("stations.emp_station.radius", stationRadius, 1, 32,
                "Radius of the station EMP field, in blocks.");
        stationDischargePerSecond = defaults.number("stations.emp_station.dischargePerSecond", stationDischargePerSecond, 0, 100,
                "Charge (of 100) drained per second while active.");
        stationRechargePerSecond = defaults.number("stations.emp_station.rechargePerSecond", stationRechargePerSecond, 0, 100,
                "Charge (of 100) recovered per second while off.");

        samHealth = defaults.number("stations.sam_launcher.health", samHealth, 1, 1000,
                "SAM Launcher maximum health in HP (half-hearts).");
        samCapacity = (int) defaults.number("stations.sam_launcher.capacity", samCapacity, 1, 4,
                "Interceptor Missiles the launcher holds.");
        samRadarRange = defaults.number("stations.sam_launcher.radarRange", samRadarRange, 16, 256,
                "Radar detection range, in blocks.");
        samMinRange = defaults.number("stations.sam_launcher.minRange", samMinRange, 0, 64,
                "Minimum engagement range, in blocks.");
        samMinAltitude = defaults.number("stations.sam_launcher.minAltitude", samMinAltitude, 0, 64,
                "Ground clutter threshold above terrain, in blocks.");
        samLockSeconds = defaults.number("stations.sam_launcher.lockSeconds", samLockSeconds, 0, 30,
                "Lock duration required before launching, in seconds.");
        samSalvoSeconds = defaults.number("stations.sam_launcher.salvoSeconds", samSalvoSeconds, 0, 60,
                "Minimum interval between launches, in seconds.");
        samSlewDegreesPerTick = defaults.number("stations.sam_launcher.slewDegreesPerTick", samSlewDegreesPerTick, 1, 90,
                "Turret traverse/elevation rate, in degrees/tick.");
        samSpares = defaults.choice("stations.sam_launcher.spares", samSpares, ConfigHelper.SPARES,
                "Whose aircraft the SAM launcher leaves alone: none, owner, or team.");

        artilleryHealth = defaults.number("stations.mlrs.health", artilleryHealth, 1, 1000,
                "MLRS Launcher maximum health in HP (half-hearts).");
        artilleryTubes = (int) defaults.number("stations.mlrs.tubes", artilleryTubes, 1, 12,
                "Rockets an MLRS Launcher holds per salvo.");
        artilleryMinRange = defaults.number("stations.mlrs.minRange", artilleryMinRange, 8, 256,
                "Closest valid fire-mission target, in blocks.");
        artillerySpread = defaults.number("stations.mlrs.spread", artillerySpread, 0, 64,
                "Dispersion radius around the target, in blocks.");
        artilleryLayingSeconds = defaults.number("stations.mlrs.layingSeconds", artilleryLayingSeconds, 0, 20,
                "Traverse/elevation delay before firing, in seconds.");
        artilleryRippleTicks = (int) defaults.number("stations.mlrs.rippleTicks", artilleryRippleTicks, 1, 40,
                "Ticks between rockets in a salvo.");
    }

    static void addComments(ConfigHelper.Defaults defaults) {
        defaults.comment("stations", "Placed launchers, runways, pads and emitters. EMP effects are configured once under [states.emped].");
    }
}
