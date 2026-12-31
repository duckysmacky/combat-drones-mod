package io.github.duckysmacky.combatdrones.common.config;

import io.github.duckysmacky.combatdrones.common.data.BatteryPack;

/** Handheld gear, batteries and cargo crate settings under {@code [items.<id>]}. */
public final class ItemsConfig {
    // items.pilot_detector
    public static double detectorRange = 32.0;
    public static int detectorCharges = 1;
    public static double detectorReloadSeconds = 30.0;
    public static double detectorDotSeconds = 15.0;
    public static boolean detectorDotsForAllies = false;
    public static double detectorPingIntervalSeconds = 0.0;

    // items.drone_radar
    public static int radarSize = 2048;
    public static double radarScanSeconds = 2.0;
    public static double radarMinPlaneAltitude = 10.0;

    // items.repair_tool
    public static double repairPercentPerSecond = 8.0;
    public static double repairHeatSeconds = 8.0;
    public static double repairCoolSeconds = 4.0;
    public static double repairOverheatCooldownSeconds = 7.0;
    public static double repairDurabilitySeconds = 150.0;
    public static double repairReach = 4.0;

    // items.stinger
    public static double stingerLockRange = 64.0;
    public static double stingerLockSeconds = 6.0;
    public static double stingerLockConeDegrees = 6.0;
    public static double stingerReloadSeconds = 3.0;
    public static boolean stingerAllowDumbFire = false;
    public static String stingerSpares = "team";
    public static boolean stingerWarnTarget = true;

    // items.emp_blast (size, charges and charge-up only; effect lives in states.emped)
    public static double blastRadius = 18.0;
    public static int blastCharges = 1;
    public static double blastReloadSeconds = 180.0;
    public static boolean blastBuildUp = true;
    public static double blastBuildUpSeconds = 1.0;
    public static double blastExpandSeconds = 2.0;

    // items.emp_gun (size, charge and projectile only; effect lives in states.emped)
    public static double gunRadius = 12.0;
    public static String gunFieldMode = "travelling";
    public static double gunTravellingExpandSeconds = 2.5;
    public static double gunBurstExpandSeconds = 0.5;
    public static double gunChargeSeconds = 3.0;
    public static double gunChargeSlowdown = 0.5;
    public static double gunProjectileSpeed = 1.25;
    public static double gunMaxRange = 128.0;
    public static double gunReloadSeconds = 3.0;

    // items.cargo_crate
    public static double crateHealth = 20.0;

    private ItemsConfig() {
    }

    public static double[] syncedRepair() {
        return new double[]{repairHeatSeconds, repairCoolSeconds, repairOverheatCooldownSeconds, repairDurabilitySeconds};
    }

    public static void applySyncedRepair(double[] repair) {
        repairHeatSeconds = ConfigHelper.clamp(repair[0], 1, 120);
        repairCoolSeconds = ConfigHelper.clamp(repair[1], 0.5, 120);
        repairOverheatCooldownSeconds = ConfigHelper.clamp(repair[2], 0.5, 120);
        repairDurabilitySeconds = ConfigHelper.clamp(repair[3], 5, 3600);
    }

    static void load(ConfigHelper.Defaults defaults) {
        for (BatteryPack pack : BatteryPack.values()) {
            String table = "items.batteries." + pack.key();
            pack.setMultipliers(
                    defaults.number(table + ".capacityMultiplier", pack.getDefaultCapacityMultiplier(), 0.1, 10, null),
                    defaults.number(table + ".performanceMultiplier", pack.getDefaultPerformanceMultiplier(), 0.1, 2, null));
        }

        detectorRange = defaults.number("items.pilot_detector.range", detectorRange, 4, 256,
                "How far a scan reaches, in blocks.");
        detectorCharges = (int) defaults.number("items.pilot_detector.charges", detectorCharges, 1, 20,
                "Scans the detector holds.");
        detectorReloadSeconds = defaults.number("items.pilot_detector.reloadSeconds", detectorReloadSeconds, 0, 3600,
                "Seconds to recharge one spent scan.");
        detectorDotSeconds = defaults.number("items.pilot_detector.dotSeconds", detectorDotSeconds, 1, 600,
                "How long a found pilot stays marked, in seconds.");
        detectorDotsForAllies = defaults.get("items.pilot_detector.dotsForAllies", detectorDotsForAllies,
                "Teammates also see the detector dots.");
        detectorPingIntervalSeconds = defaults.number("items.pilot_detector.pingIntervalSeconds", detectorPingIntervalSeconds, 0, 60,
                "How often detector dots update, in seconds (0 = live).");

        radarSize = (int) defaults.number("items.drone_radar.size", radarSize, 16, 4096,
                "Width of the square scanned around the holder, in blocks.");
        radarScanSeconds = defaults.number("items.drone_radar.scanSeconds", radarScanSeconds, 0.25, 30,
                "Seconds between scans while the radar map is open.");
        radarMinPlaneAltitude = defaults.number("items.drone_radar.minPlaneAltitude", radarMinPlaneAltitude, 0, 256,
                "Planes below this height above terrain stay off the radar.");

        repairPercentPerSecond = defaults.number("items.repair_tool.repairPercentPerSecond", repairPercentPerSecond, 0.5, 100,
                "Share of maxHP restored per second, in percent.");
        repairHeatSeconds = defaults.number("items.repair_tool.heatSeconds", repairHeatSeconds, 1, 120,
                "Seconds of continuous use before overheating.");
        repairCoolSeconds = defaults.number("items.repair_tool.coolSeconds", repairCoolSeconds, 0.5, 120,
                "Seconds to cool from full heat.");
        repairOverheatCooldownSeconds = defaults.number("items.repair_tool.overheatCooldownSeconds", repairOverheatCooldownSeconds, 0.5, 120,
                "Lockout duration after overheating, in seconds.");
        repairDurabilitySeconds = defaults.number("items.repair_tool.durabilitySeconds", repairDurabilitySeconds, 5, 3600,
                "Seconds of active repairing before the torch breaks.");
        repairReach = defaults.number("items.repair_tool.reach", repairReach, 1, 8,
                "Maximum repair reach, in blocks.");

        stingerLockRange = defaults.number("items.stinger.lockRange", stingerLockRange, 8, 256,
                "How far the Stinger can lock on, in blocks.");
        stingerLockSeconds = defaults.number("items.stinger.lockSeconds", stingerLockSeconds, 0.5, 30,
                "Seconds inside the seeker circle to lock on.");
        stingerLockConeDegrees = defaults.number("items.stinger.lockConeDegrees", stingerLockConeDegrees, 1, 20,
                "Seeker circle half-angle, in degrees.");
        stingerReloadSeconds = defaults.number("items.stinger.reloadSeconds", stingerReloadSeconds, 0, 60,
                "Reload duration, in seconds.");
        stingerAllowDumbFire = defaults.get("items.stinger.allowDumbFire", stingerAllowDumbFire,
                "Allow firing the Stinger without a lock.");
        stingerSpares = defaults.choice("items.stinger.spares", stingerSpares, ConfigHelper.SPARES,
                "Whose aircraft the Stinger refuses to lock onto: none, owner, or team.");
        stingerWarnTarget = defaults.get("items.stinger.warnTarget", stingerWarnTarget,
                "Warn targets being locked by a Stinger or SAM launcher.");

        blastRadius = defaults.number("items.emp_blast.radius", blastRadius, 1, 32,
                "Maximum radius of the EMP blast, in blocks.");
        blastCharges = (int) defaults.number("items.emp_blast.charges", blastCharges, 1, 20,
                "Blasts the gadget holds.");
        blastReloadSeconds = defaults.number("items.emp_blast.reloadSeconds", blastReloadSeconds, 0, 3600,
                "Seconds to recharge one spent blast.");
        blastBuildUp = defaults.get("items.emp_blast.buildUp", blastBuildUp,
                "Whether the gadget charges up before releasing the blast.");
        blastBuildUpSeconds = defaults.number("items.emp_blast.buildUpSeconds", blastBuildUpSeconds, 0.5, 3,
                "Duration of the charge-up, in seconds.");
        blastExpandSeconds = defaults.number("items.emp_blast.expandSeconds", blastExpandSeconds, 0.25, 10,
                "Seconds for the field to expand to full radius.");

        gunRadius = defaults.number("items.emp_gun.radius", gunRadius, 1, 32,
                "Radius of the EMP orb field, in blocks.");
        gunFieldMode = defaults.choice("items.emp_gun.fieldMode", gunFieldMode, ConfigHelper.FIELD_MODES,
                "travelling: field moves with orb; burst: core flies and bursts on impact or maxRange.");
        gunTravellingExpandSeconds = defaults.number("items.emp_gun.travellingExpandSeconds", gunTravellingExpandSeconds, 0, 10,
                "Seconds for travelling orb field to expand.");
        gunBurstExpandSeconds = defaults.number("items.emp_gun.burstExpandSeconds", gunBurstExpandSeconds, 0.1, 5,
                "Seconds for burst field to expand.");
        gunChargeSeconds = defaults.number("items.emp_gun.chargeSeconds", gunChargeSeconds, 0.25, 5,
                "Charge duration before firing, in seconds.");
        gunChargeSlowdown = defaults.number("items.emp_gun.chargeSlowdown", gunChargeSlowdown, 0, 1,
                "Walking speed reduction while charging (0..1).");
        gunProjectileSpeed = defaults.number("items.emp_gun.projectileSpeed", gunProjectileSpeed, 0.25, 5,
                "Orb speed, in blocks/tick.");
        gunMaxRange = defaults.number("items.emp_gun.maxRange", gunMaxRange, 8, 256,
                "Maximum orb range, in blocks.");
        gunReloadSeconds = defaults.number("items.emp_gun.reloadSeconds", gunReloadSeconds, 0, 60,
                "Reload time for an EMP Cell, in seconds.");

        crateHealth = defaults.number("items.cargo_crate.health", crateHealth, 1, 1000,
                "Cargo Crate maximum health in HP (half-hearts).");
    }

    static void addComments(ConfigHelper.Defaults defaults) {
        defaults.comment("items", "Handheld gear, battery packs and cargo crates. EMP effects are configured once under [states.emped].");
    }
}
