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
    void everyBundledVehicleMapsToExpectedFlightAndFocusFeeds() throws IOException {
        String[][] expected = {
                {"racer_drone", "ANALOG", "ANALOG"},
                {"standard_drone", "ANALOG", "ANALOG"},
                {"recon_drone", "ANALOG", "ANALOG"},
                {"fiber_drone", "ANALOG", "ANALOG"},
                {"dji_drone", "DIGITAL", "DIGITAL"},
                {"loitering_light", "SEEKER", "SEEKER"},
                {"loitering_heavy", "NOSECAM", "NOSECAM"},
                {"striker", "FLIGHT", "FLIGHT"},
                {"spitfire", "FLIGHT", "FLIGHT"},
                {"viper", "FIGHTER", "FIGHTER"},
                {"gunship", "GUNSHIP_FLIGHT", "GUNNER"},
                {"recon_uav", "FLIGHT", "RECON"},
                {"stealth_bomber", "BOMBER", "BOMBSIGHT"},
                {"cargo_plane", "BOMBER", "BOMBSIGHT"},
                {"cruise_missile", "MISSILE", "MISSILE"}
        };
        for (String[] entry : expected) {
            VehicleType type = load(entry[0]);
            assertEquals(Feed.valueOf(entry[1]), Feed.of(type, false), entry[0] + " flight");
            assertEquals(Feed.valueOf(entry[2]), Feed.of(type, true), entry[0] + " focus");
        }
    }
}
