package io.github.duckysmacky.combatdrones.common.entity.base;

import io.github.duckysmacky.combatdrones.common.config.ItemsConfig;
import io.github.duckysmacky.combatdrones.common.config.StationsConfig;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Paths;
import net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlaceableHealthTest {
    @Test
    void defaultsAreTwentyHpExceptForTheEmpStation() throws IOException {
        assertEquals(20, StationsConfig.launchRampHealth);
        assertEquals(20, StationsConfig.runwayHealth);
        assertEquals(20, StationsConfig.missilePadHealth);
        assertEquals(40, StationsConfig.stationHealth);
        assertEquals(20, ItemsConfig.crateHealth);
        try (Reader reader = Files.newBufferedReader(Paths.get("src/main/resources/assets/combat_drones/vehicles/cargo_plane.json"))) {
            assertEquals(100, VehicleType.parse("cargo_plane", reader).getWreckHealth());
        }
    }

    @Test
    void hitsAccumulateAndTheFinishingHitDepletesHealth() {
        double health = OwnedEntity.afterDamage(1, 8, 20);
        assertEquals(12.0 / 20, health, 1.0E-12);
        health = OwnedEntity.afterDamage(health, 7, 20);
        assertEquals(5.0 / 20, health, 1.0E-12);
        assertEquals(0, OwnedEntity.afterDamage(health, 5, 20));
        assertEquals(0, OwnedEntity.afterDamage(1, 40, 20));
    }

    @Test
    void roundingFromItemHealthDoesNotPreventAnExactFinishingHit() {
        float pickedUpHealth = 12.0F / 20;
        assertEquals(0, OwnedEntity.afterDamage(pickedUpHealth, 12, 20));
    }

    @Test
    void oldSavesStartFullAndSavedDamageIsRestored() {
        NBTTagCompound saved = new NBTTagCompound();
        saved.setFloat("UnitHealth", 0.25F);
        assertEquals(1, OwnedEntity.readHealth(saved));

        saved.setDouble("Health", 0.75);
        assertEquals(0.75, OwnedEntity.readHealth(saved));
    }
}
