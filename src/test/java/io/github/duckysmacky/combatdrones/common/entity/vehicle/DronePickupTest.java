package io.github.duckysmacky.combatdrones.common.entity.vehicle;

import io.github.duckysmacky.combatdrones.common.data.BatteryPack;
import io.github.duckysmacky.combatdrones.common.data.DropBombType;
import io.github.duckysmacky.combatdrones.common.data.DroneEquipment;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.data.VehicleTypes;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class DronePickupTest {
    @Test
    void pickedUpDroneRestoresBatteryBombsAndDamage() throws Exception {
        Bootstrap.register();
        VehicleType type;
        try (Reader reader = new InputStreamReader(getClass().getResourceAsStream(
                "/assets/combat_drones/vehicles/dji_drone.json"), StandardCharsets.UTF_8)) {
            type = VehicleType.parse("dji_drone", reader);
        }
        Map<String, VehicleType> previous = VehicleTypes.snapshot();
        VehicleTypes.restore(Collections.singletonMap(type.getId(), type));
        try {
            EntityHandFlownDrone drone = new EntityHandFlownDrone(null, type, 0, 0, 0, 0);
            assertFalse(drone.pack(Items.STICK).hasTagCompound());

            NBTTagCompound saved = new NBTTagCompound();
            drone.writeEntityToNBT(saved);
            saved.setInteger("Battery", BatteryPack.HEAVY.ordinal());
            saved.setDouble("Charge", type.getBatteryOrFuelCapacity() * BatteryPack.HEAVY.getCapacityMultiplier() * 0.25);
            saved.setInteger("Payload", 2);
            saved.setInteger("PayloadBomb", DropBombType.MEDIUM.ordinal());
            drone.readEntityFromNBT(saved);
            drone.setHealthFraction(0.5F);

            ItemStack stored = new ItemStack(drone.pack(Items.STICK).writeToNBT(new NBTTagCompound()));
            DroneEquipment status = DroneEquipment.read(stored.getSubCompound(DroneEquipment.ITEM_TAG), type);
            assertEquals(BatteryPack.HEAVY, status.battery);
            assertEquals(0.25, status.chargeFraction(type), 1e-6);
            assertEquals(2, status.payloadCount);
            assertEquals(DropBombType.MEDIUM, status.bomb);

            EntityHandFlownDrone restored = new EntityHandFlownDrone(null, type, 0, 0, 0, 0);
            restored.restoreFromItem(stored);

            assertEquals(BatteryPack.HEAVY, restored.getBatteryPack());
            assertEquals(0.25, restored.getChargeFraction(), 1e-6);
            assertEquals(2, restored.getPayloadCount());
            assertEquals(DropBombType.MEDIUM, restored.getPayloadBomb());
            assertEquals(0.5F, restored.getHealthFraction(), 1e-6);
            assertFalse(restored.areMotorsOn());

            EntityHandFlownDrone fresh = new EntityHandFlownDrone(null, type, 0, 0, 0, 0);
            fresh.restoreFromItem(new ItemStack(Items.STICK));
            assertNull(fresh.getBatteryPack());
            assertEquals(0, fresh.getPayloadCount());
        } finally {
            VehicleTypes.restore(previous);
        }
    }
}
