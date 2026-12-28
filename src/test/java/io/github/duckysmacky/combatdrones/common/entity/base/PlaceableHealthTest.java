package io.github.duckysmacky.combatdrones.common.entity.base;

import io.github.duckysmacky.combatdrones.common.config.ModConfig;
import net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlaceableHealthTest {
    @Test
    void defaultsAreTwentyHpExceptForTheEmpStation() {
        assertEquals(20, ModConfig.launchRampHealth);
        assertEquals(20, ModConfig.runwayHealth);
        assertEquals(20, ModConfig.missilePadHealth);
        assertEquals(40, ModConfig.stationHealth);
        assertEquals(20, ModConfig.crateHealth);
        assertEquals(100, ModConfig.wreckHealth);
    }

    @Test
    void hitsAccumulateAndTheFinishingHitDepletesHealth() {
        double health = EntityDamageablePlaceable.afterDamage(1, 8, 20);
        assertEquals(12.0 / 20, health, 1.0E-12);
        health = EntityDamageablePlaceable.afterDamage(health, 7, 20);
        assertEquals(5.0 / 20, health, 1.0E-12);
        assertEquals(0, EntityDamageablePlaceable.afterDamage(health, 5, 20));
        assertEquals(0, EntityDamageablePlaceable.afterDamage(1, 40, 20));
    }

    @Test
    void roundingFromItemHealthDoesNotPreventAnExactFinishingHit() {
        float pickedUpHealth = 12.0F / 20;
        assertEquals(0, EntityDamageablePlaceable.afterDamage(pickedUpHealth, 12, 20));
    }

    @Test
    void oldSavesStartFullAndSavedDamageIsRestored() {
        NBTTagCompound saved = new NBTTagCompound();
        saved.setFloat("UnitHealth", 0.25F);
        assertEquals(1, EntityDamageablePlaceable.readHealth(saved));

        saved.setDouble("Health", 0.75);
        assertEquals(0.75, EntityDamageablePlaceable.readHealth(saved));
    }
}
