package io.github.duckysmacky.combatdrones.type;

import net.minecraft.nbt.NBTTagCompound;

import javax.annotation.Nullable;

/** Battery and payload carried by a hand-flown drone. */
public final class DroneEquipment {
    public static final String ITEM_TAG = "Equipment";

    @Nullable public final BatteryPack battery;
    public final double charge;
    public final int payloadCount;
    @Nullable public final BombType bomb;

    public DroneEquipment(@Nullable BatteryPack battery, double charge, int payloadCount, @Nullable BombType bomb) {
        this.battery = battery;
        this.charge = charge;
        this.payloadCount = payloadCount;
        this.bomb = bomb;
    }

    public double chargeFraction(DroneType type) {
        double capacity = battery == null ? 0 : battery.capacityFor(type);
        return capacity > 0 ? Math.max(0, Math.min(1, charge / capacity)) : 0;
    }

    public void write(NBTTagCompound tag) {
        tag.setInteger("Battery", battery == null ? -1 : battery.ordinal());
        tag.setDouble("Charge", charge);
        tag.setInteger("Payload", payloadCount);
        tag.setInteger("PayloadBomb", bomb == null ? -1 : bomb.ordinal());
    }

    public static DroneEquipment read(@Nullable NBTTagCompound tag, @Nullable DroneType type) {
        if (tag == null) {
            return new DroneEquipment(null, 0, 0, null);
        }
        BatteryPack battery = tag.hasKey("Battery") ? BatteryPack.byIndex(tag.getInteger("Battery")) : null;
        // "Grenades" was the M2/M3 key, before bombs shared the slot
        int count = tag.hasKey("Payload") ? tag.getInteger("Payload") : tag.getInteger("Grenades");
        // Bombs loaded before bomb sizes existed were the medium ones
        BombType bomb = tag.hasKey("PayloadBomb") ? BombType.byIndex(tag.getInteger("PayloadBomb")) : BombType.MEDIUM;
        // A type can lose its slot (the Long-Range Racer became the payload-free Recon Drone)
        int capacity = type == null ? 0xFF : payloadCapacity(type, bomb);
        return new DroneEquipment(battery, tag.getDouble("Charge"), Math.max(0, Math.min(count, capacity)), bomb);
    }

    /** How many of the loaded (or given) payload fit: grenade slots, or bombs of that size in the bomb bay. */
    public static int payloadCapacity(DroneType type, @Nullable BombType bomb) {
        if (type.getPayload() == DroneType.PayloadKind.BOMB) {
            return bomb == null ? 0 : bomb.capacityIn(type.getPayloadCapacity());
        }
        return type.getPayloadCapacity();
    }
}
