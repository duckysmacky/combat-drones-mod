package io.github.duckysmacky.combatdrones.client.gui.hud;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FeedMappingTest {
    private static final Path VEHICLES = Paths.get("src/main/resources/assets/combat_drones/vehicles");

    private static VehicleType load(String id) throws IOException {
        try (Reader reader = Files.newBufferedReader(VEHICLES.resolve(id + ".json"))) {
            return VehicleType.parse(id, reader);
        }
    }

    @Test
    void warningsFitAboveFlightInstrumentsAtMinimumGuiSize() {
        for (int count = 1; count <= 6; count++) {
            float scale = FlightDisplay.alertScale(320, 240, count);
            assertTrue(scale > 0 && scale * 460 <= 320 && scale * count * 38 <= 40.01F);
        }
        assertEquals(1F, FlightDisplay.alertScale(854, 480, 3));
    }

    @Test
    void planeFlightFeedsHaveNoCustomFlightShader() throws IOException {
        List<Feed> ungraded = Arrays.asList(Feed.STRIKER, Feed.SPITFIRE, Feed.FIGHTER, Feed.STEALTH, Feed.UAV_FLIGHT, Feed.CARGO);
        for (Feed feed : ungraded) {
            assertNull(feed.shader, feed.name());
        }
        assertEquals("gunship_flight", Feed.GUNSHIP_FLIGHT.shader);
        for (Feed feed : Feed.values()) {
            if (feed.shader == null) {
                continue;
            }
            Path post = VEHICLES.resolveSibling("shaders").resolve("post").resolve(feed.shader + ".json");
            try (Reader reader = Files.newBufferedReader(post)) {
                JsonObject pass = new JsonParser().parse(reader).getAsJsonObject().getAsJsonArray("passes").get(0).getAsJsonObject();
                assertEquals("combat_drones:feed", pass.get("name").getAsString(), feed.name());
            }
        }
    }

    @Test
    void cargoUsesTheTransportDisplayOnlyInFlight() throws IOException {
        VehicleType cargo = load("cargo_plane");
        assertTrue(FlightDisplay.supports(Feed.of(cargo)));
        assertEquals(VehicleType.WeaponType.CARGO_BAY, cargo.getWeapon(0));
        assertTrue(cargo.getCrateCapacity() > 0);
        assertEquals(Feed.BOMBSIGHT, Feed.of(cargo, true));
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
                {"striker", "STRIKER", "STRIKER"},
                {"spitfire", "SPITFIRE", "SPITFIRE"},
                {"viper", "FIGHTER", "FIGHTER"},
                {"gunship", "GUNSHIP_FLIGHT", "GUNNER"},
                {"recon_uav", "UAV_FLIGHT", "RECON"},
                {"stealth_bomber", "STEALTH", "BOMBSIGHT"},
                {"cargo_plane", "CARGO", "BOMBSIGHT"},
                {"cruise_missile", "MISSILE", "MISSILE"}
        };
        for (String[] entry : expected) {
            VehicleType type = load(entry[0]);
            assertEquals(Feed.valueOf(entry[1]), Feed.of(type, false), entry[0] + " flight");
            assertEquals(Feed.valueOf(entry[2]), Feed.of(type, true), entry[0] + " focus");
        }
    }
}
