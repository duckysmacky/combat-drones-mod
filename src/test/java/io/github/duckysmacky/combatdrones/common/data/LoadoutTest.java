package io.github.duckysmacky.combatdrones.common.data;

import org.junit.jupiter.api.Test;

import java.io.StringReader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoadoutTest {
    private static final VehicleType ROCKET_PLANE = VehicleType.parse("striker", new StringReader("{"
            + "\"traits\": {\"category\": \"PLANE\", \"control\": \"STICK\", \"planner\": true, \"hud\": {\"flight\": \"FLIGHT\"}, \"weapons\": [\"ROCKET_POD\"]},"
            + "\"stats\": {\"maxSpeed\": 0.9, \"acceleration\": 0.05, \"batteryOrFuelCapacity\": 6000,"
            + "\"drainRatePerTick\": 1, \"maxHP\": 100, \"defaultCruiseAltitude\": 40,"
            + "\"weapons\": {\"rocket_pod\": {\"capacity\": 192, \"cooldownTicks\": 15}}}}"));

    @Test
    void rocketPodCapacityDependsOnTheLoadedSize() {
        Loadout loadout = new Loadout();
        assertEquals(64, loadout.capacity(ROCKET_PLANE, 0));
        loadout.setRocketKind(RocketType.HEAVY);
        assertEquals(24, loadout.capacity(ROCKET_PLANE, 0));
        assertEquals(0, loadout.capacity(ROCKET_PLANE, 1), "no secondary weapon");
    }

    @Test
    void bombBayCapacityDependsOnTheLoadedSize() {
        VehicleType bomber = VehicleType.parse("stealth_bomber", new StringReader("{"
                + "\"traits\": {\"category\": \"PLANE\", \"control\": \"STICK\", \"planner\": true, \"focus\": \"DROP\", \"hud\": {\"flight\": \"BOMBER\", \"focus\": \"BOMBSIGHT\"}, \"weapons\": [\"BOMB_BAY\"]},"
                + "\"stats\": {\"maxSpeed\": 0.8, \"acceleration\": 0.04, \"batteryOrFuelCapacity\": 7200,"
                + "\"drainRatePerTick\": 1, \"maxHP\": 200, \"defaultCruiseAltitude\": 80,"
                + "\"weapons\": {\"bomb_bay\": {\"capacity\": 64, \"smallCooldownTicks\": 5, \"mediumCooldownTicks\": 20, \"largeCooldownTicks\": 40, \"smallCarpetIntervalTicks\": 4, \"mediumCarpetIntervalTicks\": 10, \"largeCarpetIntervalTicks\": 20}}}}"));
        Loadout loadout = new Loadout();
        assertEquals(64, loadout.capacity(bomber, 0));
        loadout.setBombKind(AerialBombType.MEDIUM);
        assertEquals(32, loadout.capacity(bomber, 0));
        loadout.setBombKind(AerialBombType.LARGE);
        loadout.setAmmo(0, 40);
        assertEquals(16, loadout.clampTo(bomber).getAmmo(0));
    }

    private static String gunship(String weaponsTrait, String weaponsStats) {
        return "{\"traits\": {\"category\": \"PLANE\", \"control\": \"STICK\", \"planner\": true, \"focus\": \"GUNNER\", \"hud\": {\"flight\": \"GUNSHIP_FLIGHT\", \"focus\": \"GUNNER\"}, \"weapons\": [" + weaponsTrait + "]},"
                + "\"stats\": {\"maxSpeed\": 0.6, \"acceleration\": 0.03, \"batteryOrFuelCapacity\": 7200,"
                + "\"drainRatePerTick\": 1, \"maxHP\": 250, \"defaultCruiseAltitude\": 80,"
                + "\"weapons\": {" + weaponsStats + "}}}";
    }

    @Test
    void secondaryStationHasItsOwnMagazine() {
        VehicleType type = VehicleType.parse("gunship", new StringReader(gunship(
                "\"CANNON\", \"ROCKET_POD\"",
                "\"cannon\": {\"capacity\": 64, \"cooldownTicks\": 15}, \"rocket_pod\": {\"capacity\": 96, \"cooldownTicks\": 40}")));
        Loadout loadout = new Loadout();
        loadout.setRocketKind(RocketType.HEAVY);
        assertEquals(64, loadout.capacity(type, 0));
        assertEquals(12, loadout.capacity(type, 1));
        assertEquals(1, type.stationOf(VehicleType.WeaponType.ROCKET_POD));
        assertEquals(-1, type.stationOf(VehicleType.WeaponType.GUN_MOUNT));
        assertNotNull(type.getControl());
    }

    @Test
    void secondaryWeaponNeedsACapacityAndMustDiffer() {
        assertThrows(IllegalArgumentException.class,
                () -> VehicleType.parse("gunship", new StringReader(gunship(
                        "\"CANNON\", \"ROCKET_POD\"",
                        "\"cannon\": {\"capacity\": 64, \"cooldownTicks\": 15}"))));
        assertThrows(IllegalArgumentException.class,
                () -> VehicleType.parse("gunship", new StringReader(gunship(
                        "\"CANNON\", \"CANNON\"",
                        "\"cannon\": {\"capacity\": 64, \"cooldownTicks\": 15}"))));
    }

    @Test
    void clampTrimsToWhatFits() {
        Loadout loadout = new Loadout();
        loadout.setRocketKind(RocketType.HEAVY);
        loadout.setAmmo(0, 30);
        loadout.setAmmo(1, 5);
        loadout.clampTo(ROCKET_PLANE);
        assertEquals(24, loadout.getAmmo(0));
        assertEquals(0, loadout.getAmmo(1));
    }

    @Test
    void flaresHaveTheirOwnStation() {
        VehicleType bomberWithFlares = VehicleType.parse("test_bomber", new StringReader("{"
                + "\"traits\": {\"category\": \"PLANE\", \"control\": \"STICK\", \"planner\": true, \"focus\": \"DROP\", \"hud\": {\"flight\": \"BOMBER\", \"focus\": \"BOMBSIGHT\"}, \"weapons\": [\"BOMB_BAY\"]},"
                + "\"stats\": {\"maxSpeed\": 0.8, \"acceleration\": 0.04, \"batteryOrFuelCapacity\": 7200,"
                + "\"drainRatePerTick\": 1, \"maxHP\": 200, \"defaultCruiseAltitude\": 80, \"flareCapacity\": 5,"
                + "\"weapons\": {\"bomb_bay\": {\"capacity\": 48, \"smallCooldownTicks\": 5, \"mediumCooldownTicks\": 20, \"largeCooldownTicks\": 40, \"smallCarpetIntervalTicks\": 4, \"mediumCarpetIntervalTicks\": 10, \"largeCarpetIntervalTicks\": 20}}}}"));
        Loadout loadout = new Loadout();
        assertEquals(Loadout.FLARES, bomberWithFlares.stationOf(VehicleType.WeaponType.FLARE_POD));
        assertEquals(5, loadout.capacity(bomberWithFlares, Loadout.FLARES));
        assertTrue(bomberWithFlares.getWeapon(Loadout.FLARES).isCountermeasure());

        assertThrows(IllegalArgumentException.class, () -> VehicleType.parse("test_bomber", new StringReader(gunship(
                "\"CANNON\", \"FLARE_POD\"",
                "\"cannon\": {\"capacity\": 48, \"cooldownTicks\": 15}, \"flare_pod\": {\"capacity\": 5, \"cooldownTicks\": 1}"))));
    }

    private static VehicleType freighter(int crates) {
        return VehicleType.parse("cargo_plane", new StringReader("{"
                + "\"traits\": {\"category\": \"PLANE\", \"control\": \"STICK\", \"planner\": true, \"focus\": \"DROP\", \"hud\": {\"flight\": \"BOMBER\", \"focus\": \"BOMBSIGHT\"}, \"weapons\": [\"CARGO_BAY\"]},"
                + "\"stats\": {\"maxSpeed\": 1, \"acceleration\": 0.04, \"batteryOrFuelCapacity\": 7200,"
                + "\"drainRatePerTick\": 1, \"maxHP\": 300, \"defaultCruiseAltitude\": 80,"
                + "\"weapons\": {\"cargo_bay\": {\"capacity\": " + crates + ", \"dropIntervalTicks\": 20}}}}"));
    }

    @Test
    void cargoBayCountsItsCratesInOrder() {
        CargoCrate first = new CargoCrate();
        CargoCrate second = new CargoCrate();
        CargoCrate third = new CargoCrate();
        Loadout loadout = new Loadout();
        loadout.addCrate(first);
        loadout.addCrate(second);
        loadout.addCrate(third);
        assertEquals(3, loadout.getAmmo(0));

        loadout.swapCrates(0, 1);
        assertSame(second, loadout.takeCrate(0));
        assertEquals(2, loadout.getAmmo(0));
        assertSame(first, loadout.getCrates().get(0));
        assertSame(third, loadout.getCrates().get(1));
    }

    @Test
    void cratesOverTheLimitStayAboard() {
        Loadout loadout = new Loadout();
        for (int crate = 0; crate < 3; crate++) {
            loadout.addCrate(new CargoCrate());
        }
        loadout.clampTo(freighter(1));
        assertEquals(3, loadout.getAmmo(0));
        assertEquals(3, loadout.getCrates().size());

        Loadout phantom = new Loadout();
        phantom.setAmmo(0, 5);
        assertEquals(0, phantom.clampTo(freighter(8)).getAmmo(0), "a count without crates");
    }

    @Test
    void cargoBayIsThePrimaryStationWithALimitedSize() {
        assertEquals(8, freighter(8).getCrateCapacity());
        assertEquals(0, ROCKET_PLANE.getCrateCapacity());
        assertTrue(freighter(8).hasDropBay() && freighter(8).hasDualModes());
        assertFalse(freighter(8).isBomber() || ROCKET_PLANE.hasDropBay());
        assertThrows(IllegalArgumentException.class, () -> freighter(0));
        assertThrows(IllegalArgumentException.class, () -> freighter(VehicleType.MAX_CRATES + 1));
        assertThrows(IllegalArgumentException.class, () -> VehicleType.parse("gunship", new StringReader(gunship(
                "\"CANNON\", \"CARGO_BAY\"",
                "\"cannon\": {\"capacity\": 64, \"cooldownTicks\": 15}, \"cargo_bay\": {\"capacity\": 8, \"dropIntervalTicks\": 20}"))));
    }
}
