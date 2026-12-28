package io.github.duckysmacky.combatdrones.client.gui.hud;

import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FeedMappingTest {
    private static final Path VEHICLES = Paths.get("src/main/resources/assets/combat_drones/vehicles");

    private static VehicleType load(String id) throws IOException {
        try (Reader reader = Files.newBufferedReader(VEHICLES.resolve(id + ".json"))) {
            return VehicleType.parse(id, reader);
        }
    }

    @Test
    void everyBundledVehicleMapsToExpectedFeed() throws IOException {
        String[][] expected = {
                {"racer_drone", "ANALOG"},
                {"standard_drone", "ANALOG"},
                {"recon_drone", "ANALOG"},
                {"fiber_drone", "ANALOG"},
                {"dji_drone", "DIGITAL"},
                {"loitering_light", "SEEKER"},
                {"loitering_heavy", "NOSECAM"},
                {"striker", "FLIGHT"},
                {"spitfire", "FLIGHT"},
                {"viper", "FIGHTER"},
                {"gunship", "GUNNER"},
                {"recon_uav", "RECON"},
                {"stealth_bomber", "BOMBER"},
                {"cargo_plane", "BOMBER"},
                {"cruise_missile", "MISSILE"}
        };
        for (String[] entry : expected) {
            assertEquals(Feed.valueOf(entry[1]), Feed.of(load(entry[0])), entry[0]);
        }
    }
}
