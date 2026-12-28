package io.github.duckysmacky.combatdrones.common.entity.vehicle;

import io.github.duckysmacky.combatdrones.common.config.ModConfig;
import io.github.duckysmacky.combatdrones.common.data.AerialBombType;
import io.github.duckysmacky.combatdrones.common.data.Loadout;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AircraftBehaviourTest {
    private static final Path VEHICLES = Paths.get("src/main/resources/assets/combat_drones/vehicles");

    private static VehicleType load(String id) throws IOException {
        try (Reader reader = Files.newBufferedReader(VEHICLES.resolve(id + ".json"))) {
            return VehicleType.parse(id, reader);
        }
    }

    @Test
    void dualModeAircraftKeepExactModesAndDefaults() throws IOException {
        VehicleType gunship = load("gunship");
        assertTrue(gunship.hasDualModes());
        assertTrue(gunship.defaultSecondaryOnAutoLaunch());
        assertEquals("gunner", gunship.secondaryModeKey());

        VehicleType recon = load("recon_uav");
        assertTrue(recon.hasDualModes());
        assertTrue(recon.defaultSecondaryOnAutoLaunch());
        assertEquals("scan", recon.secondaryModeKey());

        VehicleType bomber = load("stealth_bomber");
        assertTrue(bomber.hasDualModes());
        assertTrue(bomber.defaultSecondaryOnAutoLaunch());
        assertEquals("bombsight", bomber.secondaryModeKey());

        VehicleType cargo = load("cargo_plane");
        assertTrue(cargo.hasDualModes());
        assertTrue(cargo.defaultSecondaryOnAutoLaunch());
        assertEquals("drop_sight", cargo.secondaryModeKey());

        for (String id : new String[]{"striker", "spitfire", "viper", "loitering_light", "loitering_heavy"}) {
            VehicleType type = load(id);
            assertFalse(type.hasDualModes(), id);
            assertFalse(type.defaultSecondaryOnAutoLaunch(), id);
        }
    }

    @Test
    void weaponCooldownsAndStationsMatchCurrentValues() throws IOException {
        VehicleType striker = load("striker");
        double strikerRocketCd = striker.getRocketCooldownTicks() > 0 ? striker.getRocketCooldownTicks() : ModConfig.rocketCooldownTicks;
        assertEquals(15.0, strikerRocketCd, 1e-9);
        assertEquals(192, striker.getStationCapacity(0));

        VehicleType gunship = load("gunship");
        double gunshipRocketCd = gunship.getRocketCooldownTicks() > 0 ? gunship.getRocketCooldownTicks() : ModConfig.rocketCooldownTicks;
        assertEquals(40.0, gunshipRocketCd, 1e-9);
        assertEquals(VehicleType.WeaponType.CANNON, gunship.getWeapon(0));
        assertEquals(128, gunship.getStationCapacity(0));
        assertEquals(VehicleType.WeaponType.ROCKET_POD, gunship.getWeapon(1));
        assertEquals(96, gunship.getStationCapacity(1));
        assertEquals(VehicleType.WeaponType.HOWITZER, gunship.getWeapon(2));
        assertEquals(8, gunship.getStationCapacity(2));
        assertEquals(10, gunship.getStationCapacity(Loadout.FLARES));

        assertEquals(5.0, AerialBombType.SMALL.getCooldownTicks(), 1e-9);
        assertEquals(20.0, AerialBombType.MEDIUM.getCooldownTicks(), 1e-9);
        assertEquals(40.0, AerialBombType.LARGE.getCooldownTicks(), 1e-9);
        assertEquals(4.0, AerialBombType.SMALL.getCarpetIntervalTicks(), 1e-9);
        assertEquals(10.0, AerialBombType.MEDIUM.getCarpetIntervalTicks(), 1e-9);
        assertEquals(20.0, AerialBombType.LARGE.getCarpetIntervalTicks(), 1e-9);

        VehicleType bomber = load("stealth_bomber");
        Loadout small = new Loadout();
        small.setBombKind(AerialBombType.SMALL);
        assertEquals(4.0, EntityAircraft.carpetIntervalTicks(bomber, small), 1e-9);
        Loadout large = new Loadout();
        large.setBombKind(AerialBombType.LARGE);
        assertEquals(20.0, EntityAircraft.carpetIntervalTicks(bomber, large), 1e-9);

        VehicleType cargo = load("cargo_plane");
        assertEquals(ModConfig.crateDropIntervalTicks, EntityAircraft.carpetIntervalTicks(cargo, new Loadout()), 1e-9);
    }

    @Test
    void bomberAndViperSpecialFlags() throws IOException {
        VehicleType bomber = load("stealth_bomber");
        assertTrue(bomber.isBomber());
        assertTrue(bomber.hasRadarStealth());
        assertTrue(bomber.isHeavyRunway());

        VehicleType viper = load("viper");
        assertTrue(viper.hasAfterburner());
        assertTrue(viper.isHeavyRunway());
        assertFalse(viper.hasRadarStealth());
    }
}
