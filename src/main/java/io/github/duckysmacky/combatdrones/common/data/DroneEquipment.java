package io.github.duckysmacky.combatdrones.common.data;

import net.minecraft.nbt.NBTTagCompound;

import javax.annotation.Nullable;

/** Battery and payload carried by a hand-flown drone. */
public final class DroneEquipment {
    public static final String ITEM_TAG = "Equipment";

    @Nullable public final BatteryPack battery;
    public final double charge;
    public final int payloadCount;
    @Nullable public final DropBombType bomb;

    public DroneEquipment(@Nullable BatteryPack battery, double charge, int payloadCount, @Nullable DropBombType bomb) {
        this.battery = battery;
        this.charge = charge;
        this.payloadCount = payloadCount;
        this.bomb = bomb;
    }

    public double chargeFraction(VehicleType type) {
        double capacity = battery == null ? 0 : battery.capacityFor(type);
        return capacity > 0 ? Math.max(0, Math.min(1, charge / capacity)) : 0;
    }

    public void write(NBTTagCompound tag) {
        tag.setInteger("Battery", battery == null ? -1 : battery.ordinal());
        tag.setDouble("Charge", charge);
        tag.setInteger("Payload", payloadCount);
        tag.setInteger("PayloadBomb", bomb == null ? -1 : bomb.ordinal());
    }

    public static DroneEquipment read(@Nullable NBTTagCompound tag, @Nullable VehicleType type) {
        if (tag == null) {
            return new DroneEquipment(null, 0, 0, null);
        }
        BatteryPack battery = tag.hasKey("Battery") ? BatteryPack.byIndex(tag.getInteger("Battery")) : null;
        int count = tag.getInteger("Payload");
        DropBombType bomb = tag.hasKey("PayloadBomb") ? DropBombType.byIndex(tag.getInteger("PayloadBomb")) : null;
        int capacity = type == null ? 0xFF : payloadCapacity(type, bomb);
        return new DroneEquipment(battery, tag.getDouble("Charge"), Math.max(0, Math.min(count, capacity)), bomb);
    }

    /** How many of the loaded (or given) payload fit: grenade slots, or bombs of that size in the bomb bay. */
    public static int payloadCapacity(VehicleType type, @Nullable DropBombType bomb) {
        if (type.getPayload() == VehicleType.PayloadKind.BOMB) {
            return bomb == null ? 0 : bomb.capacityIn(type.getPayloadCapacity());
        }
        return type.getPayloadCapacity();
    }
}
