package io.github.duckysmacky.combatdrones.common.config;

import io.github.duckysmacky.combatdrones.common.data.AerialBombType;
import io.github.duckysmacky.combatdrones.common.data.DropBombType;
import io.github.duckysmacky.combatdrones.common.data.RocketType;

/** Projectile and munition properties under {@code [ammunition.<id>]}. Cooldowns live on the vehicle. */
public final class AmmunitionConfig {
    // ammunition.rifle_round
    public static int rifleRoundsPerItem = 16;
    public static double rifleRoundDamage = 8.0;

    // ammunition.cannon_shell
    public static double cannonShellDamage = 17.0;
    public static double cannonShellBlastPower = 1.0;
    public static double cannonShellSpeed = 8.0;

    // ammunition.howitzer_shell
    public static double howitzerShellDamage = 30.0;
    public static double howitzerShellBlastPower = 8.25;
    public static double howitzerShellSpeed = 6.0;

    // ammunition.air_missile
    public static double airMissileDamage = 45.0;
    public static double airMissileBlastPower = 1.25;
    public static double airMissileSpeed = 3.5;
    public static double airMissileTurnDegreesPerTick = 11.0;
    public static double airMissileFuelSeconds = 8.0;

    // ammunition.stinger_missile
    public static double stingerDamage = 100.0;
    public static double stingerBlastPower = 1.5;
    public static double stingerMissileSpeed = 3.0;
    public static double stingerTurnDegreesPerTick = 12.0;
    public static double stingerFuelSeconds = 10.0;

    // ammunition.sam_missile
    public static double samDamage = 80.0;
    public static double samBlastPower = 2.0;
    public static double samMissileSpeed = 2.0;
    public static double samTurnDegreesPerTick = 15.0;
    public static double samFuelSeconds = 10.0;

    // ammunition.artillery_rocket
    public static double artilleryRocketSpeed = 4.0;
    public static double artilleryBlastPower = 6.0;

    // ammunition.flare
    public static double flareLifetimeSeconds = 7.0;
    public static double flareDecoyRadius = 28.0;
    public static double flareDecoyChance = 0.25;
    public static boolean flareBreakLock = true;

    private AmmunitionConfig() {
    }

    static void load(ConfigHelper.Defaults defaults) {
        for (DropBombType bomb : DropBombType.values()) {
            String table = "ammunition.drop_bomb." + bomb.key();
            bomb.set((int) defaults.number(table + ".bayUnits", bomb.getDefaultBayUnits(), 1, 16, null),
                    defaults.number(table + ".blastPower", bomb.getDefaultBlastPower(), 0, 20, null),
                    defaults.number(table + ".weightPerBomb", bomb.getDefaultWeight(), 0, 0.5, null));
        }

        for (AerialBombType bomb : AerialBombType.values()) {
            String table = "ammunition.aerial_bomb." + bomb.key();
            bomb.set((int) defaults.number(table + ".bayUnits", bomb.getDefaultBayUnits(), 1, 16, null),
                    defaults.number(table + ".blastPower", bomb.getDefaultBlastPower(), 0, 20, null));
        }

        for (RocketType rocket : RocketType.values()) {
            String table = "ammunition.rocket." + rocket.key();
            rocket.set((int) defaults.number(table + ".bayUnits", rocket.getDefaultBayUnits(), 1, 16, null),
                    defaults.number(table + ".blastPower", rocket.getDefaultBlastPower(), 0, 20, null));
        }

        rifleRoundsPerItem = (int) defaults.number("ammunition.rifle_round.roundsPerItem", rifleRoundsPerItem, 1, 256,
                "Rounds one Rifle Rounds item loads.");
        rifleRoundDamage = defaults.number("ammunition.rifle_round.damage", rifleRoundDamage, 0, 40,
                "Damage per gun round (half-hearts).");

        cannonShellDamage = defaults.number("ammunition.cannon_shell.damage", cannonShellDamage, 0, 40,
                "Direct hit damage (half-hearts) on top of blast.");
        cannonShellBlastPower = defaults.number("ammunition.cannon_shell.blastPower", cannonShellBlastPower, 0, 10,
                "Cannon shell blast power (vanilla TNT = 4).");
        cannonShellSpeed = defaults.number("ammunition.cannon_shell.speed", cannonShellSpeed, 0.5, 20,
                "Cannon shell speed, in blocks/tick.");

        howitzerShellDamage = defaults.number("ammunition.howitzer_shell.damage", howitzerShellDamage, 0, 100,
                "Direct hit damage (half-hearts) on top of blast.");
        howitzerShellBlastPower = defaults.number("ammunition.howitzer_shell.blastPower", howitzerShellBlastPower, 0, 20,
                "Howitzer shell blast power (vanilla TNT = 4).");
        howitzerShellSpeed = defaults.number("ammunition.howitzer_shell.speed", howitzerShellSpeed, 0.5, 20,
                "Howitzer shell speed, in blocks/tick.");

        airMissileDamage = defaults.number("ammunition.air_missile.damage", airMissileDamage, 0, 1000,
                "Direct damage to aircraft, SAM launchers and active EMP stations.");
        airMissileBlastPower = defaults.number("ammunition.air_missile.blastPower", airMissileBlastPower, 0, 10,
                "Sidewinder blast power (vanilla TNT = 4).");
        airMissileSpeed = defaults.number("ammunition.air_missile.speed", airMissileSpeed, 0.5, 10,
                "Sidewinder speed, in blocks/tick.");
        airMissileTurnDegreesPerTick = defaults.number("ammunition.air_missile.turnDegreesPerTick", airMissileTurnDegreesPerTick, 1, 90,
                "Turn rate after locked target, in degrees/tick.");
        airMissileFuelSeconds = defaults.number("ammunition.air_missile.fuelSeconds", airMissileFuelSeconds, 1, 60,
                "Flight endurance before self-destruct, in seconds.");

        stingerDamage = defaults.number("ammunition.stinger_missile.damage", stingerDamage, 0, 1000,
                "Direct damage to aircraft on top of blast.");
        stingerBlastPower = defaults.number("ammunition.stinger_missile.blastPower", stingerBlastPower, 0, 10,
                "Stinger blast power (vanilla TNT = 4).");
        stingerMissileSpeed = defaults.number("ammunition.stinger_missile.speed", stingerMissileSpeed, 0.5, 10,
                "Stinger missile speed, in blocks/tick.");
        stingerTurnDegreesPerTick = defaults.number("ammunition.stinger_missile.turnDegreesPerTick", stingerTurnDegreesPerTick, 1, 90,
                "Turn rate after locked target, in degrees/tick.");
        stingerFuelSeconds = defaults.number("ammunition.stinger_missile.fuelSeconds", stingerFuelSeconds, 1, 60,
                "Flight endurance before self-destruct, in seconds.");

        samDamage = defaults.number("ammunition.sam_missile.damage", samDamage, 0, 1000,
                "Direct damage to aircraft on top of blast.");
        samBlastPower = defaults.number("ammunition.sam_missile.blastPower", samBlastPower, 0, 10,
                "SAM interceptor blast power (vanilla TNT = 4).");
        samMissileSpeed = defaults.number("ammunition.sam_missile.speed", samMissileSpeed, 0.5, 10,
                "SAM interceptor speed, in blocks/tick.");
        samTurnDegreesPerTick = defaults.number("ammunition.sam_missile.turnDegreesPerTick", samTurnDegreesPerTick, 1, 90,
                "Turn rate after locked target, in degrees/tick.");
        samFuelSeconds = defaults.number("ammunition.sam_missile.fuelSeconds", samFuelSeconds, 1, 60,
                "Flight endurance before self-destruct, in seconds.");

        artilleryRocketSpeed = defaults.number("ammunition.artillery_rocket.speed", artilleryRocketSpeed, 1, 8,
                "Launch speed of an MLRS rocket, in blocks/tick.");
        artilleryBlastPower = defaults.number("ammunition.artillery_rocket.blastPower", artilleryBlastPower, 0, 12,
                "Blast power of each MLRS rocket (vanilla TNT = 4).");

        flareLifetimeSeconds = defaults.number("ammunition.flare.lifetimeSeconds", flareLifetimeSeconds, 0.5, 20,
                "How long each burning flare decoy stays active, in seconds.");
        flareDecoyRadius = defaults.number("ammunition.flare.decoyRadius", flareDecoyRadius, 4, 64,
                "Distance in blocks within which a flare lures incoming homing missiles.");
        flareDecoyChance = defaults.number("ammunition.flare.decoyChance", flareDecoyChance, 0, 1,
                "Chance each flare decoys a passing homing missile.");
        flareBreakLock = defaults.get("ammunition.flare.breakLock", flareBreakLock,
                "Popping flares breaks active missile seeker locks.");
    }

    static void addComments(ConfigHelper.Defaults defaults) {
        defaults.comment("ammunition", "Projectile and munition stats (damage, blast, speed, guidance, bay size).");
    }
}
