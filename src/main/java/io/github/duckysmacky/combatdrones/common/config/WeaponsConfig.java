package io.github.duckysmacky.combatdrones.common.config;

/** Vehicle weapon behaviour under {@code [weapons.<id>]}. Cooldowns live on each vehicle. */
public final class WeaponsConfig {
    // weapons.gun_mount
    public static double gunSpread = 1.5;
    public static double gunRange = 96.0;
    public static double gunHitMargin = 0.5;

    // weapons.rocket_pod
    public static double rocketSpeed = 3.0;

    // weapons.cannon
    public static double cannonSpread = 0.3;

    // weapons.howitzer
    public static double howitzerSpread = 0.2;

    // weapons.air_missile
    public static double airMissileLockRange = 160.0;
    public static double airMissileLockSeconds = 3.5;
    public static double airMissileLockConeDegrees = 14.0;
    public static boolean airMissileAllowDumbFire = false;
    public static String airMissileSpares = "team";
    public static boolean airMissileWarnTarget = true;

    // weapons.flare_pod
    public static int flareBurstCount = 2;
    public static double flareBurstDurationSeconds = 3.0;
    public static int flareBurstIntervalTicks = 6;
    public static double flareCooldownSeconds = 20.0;

    private WeaponsConfig() {
    }

    static void load(ConfigHelper.Defaults defaults) {
        gunSpread = defaults.number("weapons.gun_mount.spread", gunSpread, 0, 10,
                "Random aim error per gun round, in degrees.");
        gunRange = defaults.number("weapons.gun_mount.range", gunRange, 8, 256,
                "Gun range, in blocks.");
        gunHitMargin = defaults.number("weapons.gun_mount.hitMargin", gunHitMargin, 0, 2,
                "Blocks added around targets' hitboxes for gun rounds.");

        rocketSpeed = defaults.number("weapons.rocket_pod.speed", rocketSpeed, 0.5, 10,
                "Rocket speed on top of the plane's own, in blocks/tick.");

        cannonSpread = defaults.number("weapons.cannon.spread", cannonSpread, 0, 10,
                "Random aim error per cannon shell, in degrees.");

        howitzerSpread = defaults.number("weapons.howitzer.spread", howitzerSpread, 0, 10,
                "Random aim error per howitzer shell, in degrees.");

        airMissileLockRange = defaults.number("weapons.air_missile.lockRange", airMissileLockRange, 16, 384,
                "How far the fighter seeker can acquire targets, in blocks.");
        airMissileLockSeconds = defaults.number("weapons.air_missile.lockSeconds", airMissileLockSeconds, 0.25, 15,
                "Time inside the seeker ring to lock on, in seconds.");
        airMissileLockConeDegrees = defaults.number("weapons.air_missile.lockConeDegrees", airMissileLockConeDegrees, 2, 35,
                "Half-angle of the forward seeker cone, in degrees.");
        airMissileAllowDumbFire = defaults.get("weapons.air_missile.allowDumbFire", airMissileAllowDumbFire,
                "Allow launching Sidewinder missiles without a lock.");
        airMissileSpares = defaults.choice("weapons.air_missile.spares", airMissileSpares, ConfigHelper.SPARES,
                "Whose aircraft and emitters the seeker refuses to lock onto: none, owner, or team.");
        airMissileWarnTarget = defaults.get("weapons.air_missile.warnTarget", airMissileWarnTarget,
                "Warn the owner of an aircraft being locked onto or chased by a Sidewinder missile.");

        flareBurstCount = (int) defaults.number("weapons.flare_pod.burstCount", flareBurstCount, 1, 8,
                "Flares ejected per pulse during a flare burst.");
        flareBurstDurationSeconds = defaults.number("weapons.flare_pod.burstDurationSeconds", flareBurstDurationSeconds, 0.25, 10,
                "Duration one Flare Cartridge dispenses bursts, in seconds.");
        flareBurstIntervalTicks = (int) defaults.number("weapons.flare_pod.burstIntervalTicks", flareBurstIntervalTicks, 2, 40,
                "Ticks between consecutive flare pulses during a burst.");
        flareCooldownSeconds = defaults.number("weapons.flare_pod.cooldownSeconds", flareCooldownSeconds, 0.25, 120,
                "Cooldown between flare salvos, in seconds.");
    }

    static void addComments(ConfigHelper.Defaults defaults) {
        defaults.comment("weapons", "Vehicle weapon behaviour (spread, range, lock-on). Cooldowns live under [vehicles.<id>.weapons.<id>].");
    }
}
