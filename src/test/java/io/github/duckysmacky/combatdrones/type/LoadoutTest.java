package io.github.duckysmacky.combatdrones.type;

import org.junit.jupiter.api.Test;

import java.io.StringReader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoadoutTest {
    private static final DroneType ROCKET_PLANE = DroneType.parse("rocket_plane", new StringReader("{"
            + "\"category\": \"RAMP_AUTOPILOT\", \"maxSpeed\": 0.9, \"acceleration\": 0.05, \"batteryOrFuelCapacity\": 6000,"
            + "\"drainRatePerTick\": 1, \"maxHP\": 100, \"defaultCruiseAltitude\": 40, \"controlScheme\": \"STICK\","
            + "\"weaponType\": \"ROCKET_POD\", \"payloadCapacity\": 192}"));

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
        DroneType bomber = DroneType.parse("stealth_bomber", new StringReader("{"
                + "\"category\": \"RAMP_AUTOPILOT\", \"maxSpeed\": 0.8, \"acceleration\": 0.04, \"batteryOrFuelCapacity\": 7200,"
                + "\"drainRatePerTick\": 1, \"maxHP\": 200, \"defaultCruiseAltitude\": 80, \"controlScheme\": \"STICK\","
                + "\"weaponType\": \"BOMB_BAY\", \"payloadCapacity\": 64}"));
        Loadout loadout = new Loadout();
        assertEquals(64, loadout.capacity(bomber, 0));
        loadout.setBombKind(AerialBombType.MEDIUM);
        assertEquals(32, loadout.capacity(bomber, 0));
        loadout.setBombKind(AerialBombType.LARGE);
        loadout.setAmmo(0, 40);
        assertEquals(16, loadout.clampTo(bomber).getAmmo(0));
    }

    private static String gunship(String secondary) {
        return "{\"category\": \"RAMP_AUTOPILOT\", \"maxSpeed\": 0.6, \"acceleration\": 0.03, \"batteryOrFuelCapacity\": 7200,"
                + "\"drainRatePerTick\": 1, \"maxHP\": 250, \"defaultCruiseAltitude\": 80, \"controlScheme\": \"GUNNER\","
                + "\"weaponType\": \"CANNON\", \"payloadCapacity\": 64" + secondary + "}";
    }

    @Test
    void secondaryStationHasItsOwnMagazine() {
        DroneType type = DroneType.parse("gunship", new StringReader(gunship(", \"secondaryWeapon\": \"ROCKET_POD\", \"secondaryCapacity\": 96")));
        Loadout loadout = new Loadout();
        loadout.setRocketKind(RocketType.HEAVY);
        assertEquals(64, loadout.capacity(type, 0));
        assertEquals(12, loadout.capacity(type, 1));
        assertEquals(1, type.stationOf(DroneType.WeaponType.ROCKET_POD));
        assertEquals(-1, type.stationOf(DroneType.WeaponType.GUN_MOUNT));
        assertTrue(type.getControlScheme().isFlyable());
    }

    @Test
    void secondaryWeaponNeedsACapacityAndMustDiffer() {
        assertThrows(IllegalArgumentException.class,
                () -> DroneType.parse("gunship", new StringReader(gunship(", \"secondaryWeapon\": \"ROCKET_POD\""))));
        assertThrows(IllegalArgumentException.class,
                () -> DroneType.parse("gunship", new StringReader(gunship(", \"secondaryWeapon\": \"CANNON\", \"secondaryCapacity\": 8"))));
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
        String bomber = "{"
                + "\"category\": \"RAMP_AUTOPILOT\", \"maxSpeed\": 0.8, \"acceleration\": 0.04, \"batteryOrFuelCapacity\": 7200,"
                + "\"drainRatePerTick\": 1, \"maxHP\": 200, \"defaultCruiseAltitude\": 80, \"controlScheme\": \"STICK\","
                + "\"weaponType\": \"BOMB_BAY\", \"payloadCapacity\": 48";
        DroneType bomberWithFlares = DroneType.parse("test_bomber", new StringReader(bomber + ", \"flareCapacity\": 5}"));
        Loadout loadout = new Loadout();
        assertEquals(Loadout.FLARES, bomberWithFlares.stationOf(DroneType.WeaponType.FLARE_POD));
        assertEquals(5, loadout.capacity(bomberWithFlares, Loadout.FLARES));
        assertTrue(bomberWithFlares.getWeapon(Loadout.FLARES).isCountermeasure());

        assertThrows(IllegalArgumentException.class, () -> DroneType.parse("test_bomber",
                new StringReader(bomber + ", \"secondaryWeapon\": \"FLARE_POD\", \"secondaryCapacity\": 5}")));
    }

    private static DroneType freighter(int crates, String extra) {
        return DroneType.parse("cargo_plane", new StringReader("{"
                + "\"category\": \"RAMP_AUTOPILOT\", \"maxSpeed\": 1, \"acceleration\": 0.04, \"batteryOrFuelCapacity\": 7200,"
                + "\"drainRatePerTick\": 1, \"maxHP\": 300, \"defaultCruiseAltitude\": 80, \"controlScheme\": \"STICK\","
                + "\"weaponType\": \"CARGO_BAY\", \"payloadCapacity\": " + crates + extra + "}"));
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
        loadout.clampTo(freighter(1, ""));
        assertEquals(3, loadout.getAmmo(0));
        assertEquals(3, loadout.getCrates().size());

        Loadout phantom = new Loadout();
        phantom.setAmmo(0, 5);
        assertEquals(0, phantom.clampTo(freighter(8, "")).getAmmo(0), "a count without crates");
    }

    @Test
    void cargoBayIsThePrimaryStationWithALimitedSize() {
        assertEquals(8, freighter(8, "").getCrateCapacity());
        assertEquals(0, ROCKET_PLANE.getCrateCapacity());
        assertTrue(freighter(8, "").hasDropBay() && freighter(8, "").hasDualModes());
        assertFalse(freighter(8, "").isBomber() || ROCKET_PLANE.hasDropBay());
        assertThrows(IllegalArgumentException.class, () -> freighter(0, ""));
        assertThrows(IllegalArgumentException.class, () -> freighter(DroneType.MAX_CRATES + 1, ""));
        assertThrows(IllegalArgumentException.class, () -> DroneType.parse("gunship",
                new StringReader(gunship(", \"secondaryWeapon\": \"CARGO_BAY\", \"secondaryCapacity\": 8"))));
    }
}
