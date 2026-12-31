package io.github.duckysmacky.combatdrones.client.gui.hud;

import io.github.duckysmacky.combatdrones.common.data.AerialBombType;
import io.github.duckysmacky.combatdrones.common.data.BatteryPack;
import io.github.duckysmacky.combatdrones.common.data.DropBombType;
import io.github.duckysmacky.combatdrones.common.data.RocketType;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.physics.HandFlownFlight;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

class FeedTranslationsTest {
    private static final String HUD = "hud.combat_drones.";

    @Test
    void everyFeedKeyHasAnEnglishTranslation() throws IOException {
        Properties english = new Properties();
        try (Reader reader = Files.newBufferedReader(Paths.get("src/main/resources/assets/combat_drones/lang/en_us.lang"))) {
            english.load(reader);
        }
        Set<String> keys = new TreeSet<>();
        Pattern literal = Pattern.compile("\"((?:hud|gui)\\.[a-zA-Z0-9_.-]+)\"");
        Path hud = Paths.get("src/main/java/io/github/duckysmacky/combatdrones/client/gui/hud");
        try (DirectoryStream<Path> sources = Files.newDirectoryStream(hud, "*.java")) {
            for (Path source : sources) {
                for (String line : Files.readAllLines(source)) {
                    Matcher match = literal.matcher(line);
                    while (match.find()) {
                        keys.add(match.group(1));
                    }
                }
            }
        }
        assertTrue(keys.contains(HUD + "weapon.flares"));
        keys.removeAll(Arrays.asList(HUD + "mode.", HUD + "mode_switch.to_", HUD + "gunship.", HUD + "ammo.", HUD + "pack.", HUD + "bomb."));
        for (String suffix : Arrays.asList("mode.view", "mode.gunner", "mode.designate", "mode.free", "mode.assisted",
                "mode.flight_free", "mode.flight_assist", "mode.bombsight", "mode.drop_sight", "gunship.empty", "gunship.reload",
                "gunship.ready", "lock_tracked.recon_drone", "lock_warning.sub.recon_drone")) {
            keys.add(HUD + suffix);
        }
        for (HandFlownFlight.Mode mode : HandFlownFlight.Mode.values()) {
            keys.add(HUD + "mode." + mode.name().toLowerCase(Locale.ROOT));
        }
        for (BatteryPack pack : BatteryPack.values()) {
            keys.add(HUD + "pack." + pack.key());
        }
        for (DropBombType bomb : DropBombType.values()) {
            keys.add(HUD + "bomb." + bomb.key());
        }
        for (VehicleType.WeaponType weapon : VehicleType.WeaponType.values()) {
            String ammo = HUD + "ammo." + weapon.key();
            if (weapon == VehicleType.WeaponType.ROCKET_POD) {
                for (RocketType rocket : RocketType.values()) {
                    keys.add(ammo + "." + rocket.key());
                }
            } else if (weapon == VehicleType.WeaponType.BOMB_BAY) {
                for (AerialBombType bomb : AerialBombType.values()) {
                    keys.add(ammo + "." + bomb.key());
                }
            } else if (weapon != VehicleType.WeaponType.NONE) {
                keys.add(ammo);
            }
        }
        try (DirectoryStream<Path> vehicles = Files.newDirectoryStream(Paths.get("src/main/resources/assets/combat_drones/vehicles"), "*.json")) {
            for (Path vehicle : vehicles) {
                try (Reader reader = Files.newBufferedReader(vehicle)) {
                    VehicleType type = VehicleType.parse(vehicle.getFileName().toString().replace(".json", ""), reader);
                    if (type.hasDualModes()) {
                        keys.add(HUD + "mode_switch.to_" + type.primaryModeKey());
                        keys.add(HUD + "mode_switch.to_" + type.secondaryModeKey());
                    }
                }
            }
        }
        keys.removeIf(key -> !english.getProperty(key, "").trim().isEmpty());
        assertTrue(keys.isEmpty(), "Missing en_us.lang keys " + keys);
    }
}
