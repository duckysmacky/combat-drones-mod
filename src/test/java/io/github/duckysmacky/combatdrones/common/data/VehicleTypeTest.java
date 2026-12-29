package io.github.duckysmacky.combatdrones.common.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.duckysmacky.combatdrones.common.physics.HandFlownFlight;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VehicleTypeTest {
    private static final String RACER = "{\n"
            + "  \"traits\": {\n"
            + "    \"category\": \"DRONE\",\n"
            + "    \"control\": \"TILT\",\n"
            + "    \"flightModes\": [\"ACRO\", \"ANGLE\", \"HOVER\"],\n"
            + "    \"planner\": false,\n"
            + "    \"hud\": { \"flight\": \"ANALOG\" },\n"
            + "    \"impactDetonates\": true\n"
            + "  },\n"
            + "  \"stats\": {\n"
            + "    \"maxSpeed\": 1.5, \"acceleration\": 0.1,\n"
            + "    \"batteryOrFuelCapacity\": 2400, \"drainRatePerTick\": 1,\n"
            + "    \"blastPower\": 2, \"maxHP\": 4, \"signalRange\": 96\n"
            + "  }\n"
            + "}";

    private static VehicleType parse(String json) {
        return VehicleType.parse("test", new StringReader(json));
    }

    private static VehicleType loadBundled(String id) throws IOException {
        try (Reader reader = Files.newBufferedReader(Paths.get("src/main/resources/assets/combat_drones/vehicles/" + id + ".json"))) {
            return VehicleType.parse(id, reader);
        }
    }

    @Test
    void bundledTypesParseAndHaveModels() throws IOException {
        Path assets = Paths.get("src/main/resources/assets/combat_drones");
        JsonObject sounds = new JsonParser().parse(new String(Files.readAllBytes(assets.resolve("sounds.json")), StandardCharsets.UTF_8)).getAsJsonObject();
        List<Path> files;
        try (Stream<Path> listing = Files.list(assets.resolve("vehicles"))) {
            files = listing.filter(path -> path.toString().endsWith(".json")).collect(Collectors.toList());
        }
        assertEquals(15, files.size());
        for (Path file : files) {
            String id = file.getFileName().toString().replace(".json", "");
            try (Reader reader = Files.newBufferedReader(file)) {
                VehicleType type = VehicleType.parse(id, reader);
                assertTrue(type.getHitboxWidth() > 0, id);
                assertEquals(!"fiber_drone".equals(id), type.isAffectedByEmp(), id);
                assertEquals("stealth_bomber".equals(id), type.hasRadarStealth(), id);
                assertEquals(type.hasRadarStealth(), VehicleType.parse(id, new StringReader(type.toJson())).hasRadarStealth(), id);
                assertTrue(type.getSound() != null, id + " has no engine sound");
                for (String event : type.getSound().getEvents()) {
                    assertTrue(sounds.has(event), id + ": no sound event " + event);
                }
                for (String event : new String[]{type.getSound().getDive(), type.getSound().getTerminal()}) {
                    assertTrue(event == null || sounds.has(event), id + ": no sound event " + event);
                }
            }
            assertTrue(Files.exists(assets.resolve("geo/" + id + ".geo.json")), id + " has no geo model");
            assertTrue(Files.exists(assets.resolve("textures/entity/" + id + ".png")), id + " has no texture");
        }
    }

    @Test
    void bundledTypesHaveTheirKind() throws IOException {
        String[][] expected = {{"striker", "PLANE"}, {"spitfire", "PLANE"}, {"viper", "PLANE"}, {"gunship", "PLANE"},
                {"stealth_bomber", "PLANE"}, {"cargo_plane", "PLANE"}, {"recon_uav", "PLANE"}, {"loitering_light", "MUNITION"},
                {"loitering_heavy", "MUNITION"}, {"racer_drone", "DRONE"}, {"standard_drone", "DRONE"}, {"recon_drone", "DRONE"},
                {"fiber_drone", "DRONE"}, {"dji_drone", "DRONE"}, {"cruise_missile", "MISSILE"}};
        for (String[] entry : expected) {
            assertEquals(VehicleType.Category.valueOf(entry[1]), loadBundled(entry[0]).getCategory(), entry[0]);
        }
    }

    @Test
    void parsesTraitsAndStats() {
        VehicleType type = parse(RACER);
        assertEquals("test", type.getId());
        assertEquals(VehicleType.Category.DRONE, type.getCategory());
        assertEquals(VehicleType.Control.TILT, type.getControl());
        assertEquals(3, type.getFlightModes().size());
        assertTrue(type.getFlightModes().contains(HandFlownFlight.Mode.ACRO));
        assertFalse(type.hasPlanner());
        assertNull(type.getFocus());
        assertEquals("ANALOG", type.getHud().flight);
        assertEquals(VehicleType.WeaponType.NONE, type.getWeaponType());
        assertTrue(type.isImpactDetonates());
        assertTrue(type.isArmed());
        assertFalse(type.isHeavyRunway());
    }

    @Test
    void bundledHeavyRunwayTypes() throws IOException {
        for (String id : new String[]{"gunship", "stealth_bomber", "cargo_plane", "striker", "spitfire", "viper", "recon_uav"}) {
            assertEquals(id.equals("gunship") || id.equals("stealth_bomber") || id.equals("cargo_plane") || id.equals("viper"),
                    loadBundled(id).isHeavyRunway(), id);
        }
    }

    @Test
    void fighterJetHasMultiStationLoadoutAndAfterburner() throws IOException {
        VehicleType viper = loadBundled("viper");
        assertTrue(viper.isHeavyRunway());
        assertTrue(viper.hasAfterburner());
        assertEquals(VehicleType.WeaponType.AIR_MISSILE, viper.getWeapon(0));
        assertEquals(VehicleType.WeaponType.GUN_MOUNT, viper.getWeapon(1));
        assertEquals(VehicleType.WeaponType.FLARE_POD, viper.getWeapon(Loadout.FLARES));
        assertEquals(5, viper.getStationCapacity(Loadout.FLARES));
        assertFalse(viper.getWeapon(0).isCountermeasure());
        assertEquals(FuelType.JP8, FuelType.forUnit(viper));
    }

    @Test
    void nestedWeaponStatsOverrideAndRevalidate() throws IOException {
        VehicleType striker = loadBundled("striker");
        assertTrue(striker.numericStats().containsKey("weapons.rocket_pod.cooldownTicks"));
        assertEquals(15.0, striker.numericStats().get("weapons.rocket_pod.cooldownTicks").doubleValue(), 1e-9);
        VehicleType tuned = striker.withStats(Collections.singletonMap("weapons.rocket_pod.cooldownTicks", 25.0));
        assertEquals(25.0, tuned.getWeaponCooldownTicks(0, new Loadout()), 1e-9);
        assertThrows(IllegalArgumentException.class, () -> striker.withStats(Collections.singletonMap("weapons.rocket_pod.cooldownTicks", -5.0)));

        VehicleType bomber = loadBundled("stealth_bomber");
        assertTrue(bomber.numericStats().containsKey("weapons.bomb_bay.smallCarpetIntervalTicks"));
        Map<String, Number> overrides = new LinkedHashMap<>();
        overrides.put("weapons.bomb_bay.smallCarpetIntervalTicks", 8.0);
        VehicleType tunedBomber = bomber.withStats(overrides);
        assertEquals(8.0, tunedBomber.getCarpetIntervalTicks(new Loadout()), 1e-9);
        assertThrows(IllegalArgumentException.class, () -> bomber.withStats(Collections.singletonMap("weapons.bomb_bay.unknown", 1)));
    }

    @Test
    void rejectsMissingCategoryOrUnknownEnum() {
        assertThrows(IllegalArgumentException.class, () -> parse(RACER.replace("\"category\": \"DRONE\",", "")));
        assertThrows(IllegalArgumentException.class, () -> parse(RACER.replace("DRONE", "HAND_FLOWNN")));
    }

    @Test
    void soundBandsMustRiseToTheFullRange() {
        String banded = RACER.replace("\"impactDetonates\": true",
                "\"impactDetonates\": true, \"sound\": { \"crossfade\": 0.1, \"bands\": [{\"event\": \"a\", \"until\": 0.4}, BAND] }");
        VehicleType type = parse(banded.replace("BAND", "{\"event\": \"b\", \"until\": 1}"));
        assertArrayEquals(new String[]{"a", "b"}, type.getSound().getEvents());
        assertArrayEquals(new double[]{0.4, 1}, type.getSound().getUntils(), 1e-9);
        assertThrows(IllegalArgumentException.class, () -> parse(banded.replace("BAND", "{\"event\": \"b\", \"until\": 0.9}")));
        assertThrows(IllegalArgumentException.class, () -> parse(banded.replace("BAND", "{\"event\": \"b\", \"until\": 0.3}")));
        assertThrows(IllegalArgumentException.class, () -> parse(banded.replace("BAND", "{\"until\": 1}")));
        assertThrows(IllegalArgumentException.class, () -> parse(banded.replace("0.1", "0.5").replace("BAND", "{\"event\": \"b\", \"until\": 1}")));
    }

    @Test
    void rejectsNegativeStat() {
        assertThrows(IllegalArgumentException.class, () -> parse(RACER.replace("\"blastPower\": 2", "\"blastPower\": -1")));
    }

    @Test
    void rampTypeValidatesControlAndCruiseAltitude() {
        String ramp = RACER.replace("DRONE", "MUNITION")
                .replace("\"control\": \"TILT\"", "\"control\": \"STICK\"")
                .replace("\"planner\": false", "\"planner\": true")
                .replace("\"signalRange\": 96", "\"defaultCruiseAltitude\": 40");
        assertEquals(VehicleType.Control.STICK, parse(ramp).getControl());
        assertThrows(IllegalArgumentException.class, () -> parse(ramp.replace("\"STICK\"", "\"TILT\"")));
        assertThrows(IllegalArgumentException.class, () -> parse(RACER.replace("\"TILT\"", "\"STICK\"")));
    }

    @Test
    void cruiseMissileHasNoLiveControlAndNeedsWarhead() {
        String missile = RACER.replace("DRONE", "MISSILE")
                .replace("\"control\": \"TILT\",", "");
        assertNull(parse(missile).getControl());
        assertThrows(IllegalArgumentException.class, () -> parse(missile.replace("\"impactDetonates\": true", "\"impactDetonates\": false")));
        assertThrows(IllegalArgumentException.class, () -> parse(RACER.replace("DRONE", "MISSILE")));
    }

    @Test
    void unarmedTypeCantCarryBlast() {
        assertThrows(IllegalArgumentException.class, () -> parse(RACER.replace("\"impactDetonates\": true", "\"armed\": false, \"impactDetonates\": true")));
    }

    @Test
    void jsonRoundTripKeepsStatsAndTraits() {
        VehicleType original = parse(RACER);
        VehicleType copy = VehicleType.parse("test", new StringReader(original.toJson()));
        assertEquals(original.getMaxSpeed(), copy.getMaxSpeed());
        assertEquals(original.getSignalRange(), copy.getSignalRange());
        assertEquals(original.isImpactDetonates(), copy.isImpactDetonates());
        assertEquals(original.getControl(), copy.getControl());
        assertEquals(original.getHud().flight, copy.getHud().flight);
    }

    @Test
    void statOverridesApplyAndRevalidate() {
        VehicleType tuned = parse(RACER).withStats(Collections.singletonMap("maxHP", 12));
        assertEquals(12, tuned.getMaxHP());
        assertEquals(1.5, tuned.getMaxSpeed());
        assertThrows(IllegalArgumentException.class, () -> parse(RACER).withStats(Collections.singletonMap("maxHP", -1)));
        assertThrows(IllegalArgumentException.class, () -> parse(RACER).withStats(Collections.singletonMap("category", 1)));
        assertThrows(IllegalArgumentException.class, () -> parse(RACER).withStats(Collections.singletonMap("noSuchStat", 1)));
    }

    @Test
    void fiberReplacesSignalRange() {
        VehicleType fiber = parse(RACER.replace("\"signalRange\": 96", "\"fiberLength\": 640"));
        assertTrue(fiber.isFiberOptic());
        assertTrue(fiber.numericStats().containsKey("fiberLength"));
        assertFalse(fiber.numericStats().containsKey("signalRange"));
        assertThrows(IllegalArgumentException.class, () -> parse(RACER.replace(", \"signalRange\": 96", "")));
    }

    @Test
    void payloadSlotsNeedAPayloadKind() {
        assertThrows(IllegalArgumentException.class, () -> parse(RACER.replace("\"maxHP\": 4", "\"maxHP\": 4, \"payloadCapacity\": 1")));
        VehicleType withBombs = parse(RACER.replace("\"impactDetonates\": true", "\"impactDetonates\": true, \"payload\": \"BOMB\"")
                .replace("\"maxHP\": 4", "\"maxHP\": 4, \"payloadCapacity\": 1"));
        assertEquals(VehicleType.PayloadKind.BOMB, withBombs.getPayload());
    }

    @Test
    void rejectsMalformedJson() {
        assertThrows(IllegalArgumentException.class, () -> parse("{ \"traits\": "));
    }
}
