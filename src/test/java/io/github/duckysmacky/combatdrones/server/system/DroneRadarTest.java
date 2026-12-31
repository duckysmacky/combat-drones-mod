package io.github.duckysmacky.combatdrones.server.system;

import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.network.toclient.RadarScanPacket.Affiliation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DroneRadarTest {
    private static VehicleType load(String id) throws IOException {
        try (Reader reader = Files.newBufferedReader(Paths.get("src/main/resources/assets/combat_drones/vehicles", id + ".json"))) {
            return VehicleType.parse(id, reader);
        }
    }

    @Test
    void radarImmunityHidesOnlyFromEnemies() throws IOException {
        VehicleType immune = load("stealth_bomber");

        assertTrue(DroneRadar.hiddenByImmunity(immune, Affiliation.ENEMY));
        assertFalse(DroneRadar.hiddenByImmunity(immune, Affiliation.TEAM));
        assertFalse(DroneRadar.hiddenByImmunity(immune, Affiliation.OWN));
        assertFalse(DroneRadar.hiddenByImmunity(load("viper"), Affiliation.ENEMY));
    }
}
