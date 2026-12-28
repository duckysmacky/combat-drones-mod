package io.github.duckysmacky.combatdrones.common.entity.station;

import io.github.duckysmacky.combatdrones.common.data.FuelType;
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

class LaunchStationAcceptanceTest {
    private static final Path VEHICLES = Paths.get("src/main/resources/assets/combat_drones/vehicles");

    private static VehicleType load(String id) throws IOException {
        try (Reader reader = Files.newBufferedReader(VEHICLES.resolve(id + ".json"))) {
            return VehicleType.parse(id, reader);
        }
    }

    @Test
    void rampKindsAndFuelMatchEveryBundledVehicle() throws IOException {
        String[] munitions = {"loitering_light", "loitering_heavy"};
        for (String id : munitions) {
            VehicleType type = load(id);
            assertEquals(EntityLaunchRamp.Kind.MUNITION, EntityLaunchRamp.Kind.forUnit(type), id);
            assertTrue(EntityLaunchRamp.Kind.MUNITION.accepts(type), id);
            assertFalse(EntityLaunchRamp.Kind.LIGHT_RUNWAY.accepts(type), id);
            assertFalse(EntityLaunchRamp.Kind.HEAVY_RUNWAY.accepts(type), id);
            assertEquals(FuelType.AVGAS, FuelType.forUnit(type), id);
        }

        String[] lightPlanes = {"striker", "spitfire", "recon_uav"};
        for (String id : lightPlanes) {
            VehicleType type = load(id);
            assertEquals(EntityLaunchRamp.Kind.LIGHT_RUNWAY, EntityLaunchRamp.Kind.forUnit(type), id);
            assertFalse(EntityLaunchRamp.Kind.MUNITION.accepts(type), id);
            assertTrue(EntityLaunchRamp.Kind.LIGHT_RUNWAY.accepts(type), id);
            assertTrue(EntityLaunchRamp.Kind.HEAVY_RUNWAY.accepts(type), id);
            assertEquals(FuelType.JET_A1, FuelType.forUnit(type), id);
        }

        String[] heavyPlanes = {"gunship", "stealth_bomber", "cargo_plane", "viper"};
        for (String id : heavyPlanes) {
            VehicleType type = load(id);
            assertEquals(EntityLaunchRamp.Kind.HEAVY_RUNWAY, EntityLaunchRamp.Kind.forUnit(type), id);
            assertFalse(EntityLaunchRamp.Kind.MUNITION.accepts(type), id);
            assertFalse(EntityLaunchRamp.Kind.LIGHT_RUNWAY.accepts(type), id);
            assertTrue(EntityLaunchRamp.Kind.HEAVY_RUNWAY.accepts(type), id);
            assertEquals(FuelType.JP8, FuelType.forUnit(type), id);
        }

        assertEquals(FuelType.JP10, FuelType.forUnit(load("cruise_missile")));
    }
}
