package io.github.duckysmacky.combatdrones.common.network.toclient;

import io.github.duckysmacky.combatdrones.common.config.AmmunitionConfig;
import io.github.duckysmacky.combatdrones.common.config.GeneralConfig;
import io.github.duckysmacky.combatdrones.common.config.ItemsConfig;
import io.github.duckysmacky.combatdrones.common.config.StatesConfig;
import io.github.duckysmacky.combatdrones.common.config.StationsConfig;
import io.github.duckysmacky.combatdrones.common.config.WeaponsConfig;
import io.github.duckysmacky.combatdrones.common.data.AerialBombType;
import io.github.duckysmacky.combatdrones.common.data.BatteryPack;
import io.github.duckysmacky.combatdrones.common.data.DropBombType;
import io.github.duckysmacky.combatdrones.common.data.RocketType;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Server to client on login and config reload: every vehicle type as JSON keyed by ID (carrying all per-vehicle
 * stats), ammunition/battery tables, and the non-vehicle server settings needed by client prediction and tooltips.
 */
public class TypeSyncPacket implements IMessage {
    private final Map<String, String> typesJson = new LinkedHashMap<>();
    private final double[] packCapacity = new double[BatteryPack.values().length];
    private final double[] packPerformance = new double[BatteryPack.values().length];
    private final int[] bombBayUnits = new int[DropBombType.values().length];
    private final double[] bombBlast = new double[DropBombType.values().length];
    private final double[] bombWeight = new double[DropBombType.values().length];
    private final int[] rocketBayUnits = new int[RocketType.values().length];
    private final double[] rocketBlast = new double[RocketType.values().length];
    private final int[] aerialBayUnits = new int[AerialBombType.values().length];
    private final double[] aerialBlast = new double[AerialBombType.values().length];
    private boolean worldBorderCollision;
    private double[] fall = new double[8];
    private double[] repair = new double[4];
    private double launchRampHealth = StationsConfig.launchRampHealth;
    private double runwayHealth = StationsConfig.runwayHealth;
    private double detectorRange = ItemsConfig.detectorRange;
    private double artilleryBlast = AmmunitionConfig.artilleryBlastPower;
    private double airMissileLockCone = WeaponsConfig.airMissileLockConeDegrees;
    private double airMissileBlast = AmmunitionConfig.airMissileBlastPower;

    public TypeSyncPacket() {
    }

    public TypeSyncPacket(Collection<VehicleType> types) {
        for (VehicleType type : types) {
            typesJson.put(type.getId(), type.toJson());
        }
        for (BatteryPack pack : BatteryPack.values()) {
            packCapacity[pack.ordinal()] = pack.getCapacityMultiplier();
            packPerformance[pack.ordinal()] = pack.getPerformanceMultiplier();
        }
        for (DropBombType bomb : DropBombType.values()) {
            bombBayUnits[bomb.ordinal()] = bomb.getBayUnits();
            bombBlast[bomb.ordinal()] = bomb.getBlastPower();
            bombWeight[bomb.ordinal()] = bomb.getWeight();
        }
        for (RocketType rocket : RocketType.values()) {
            rocketBayUnits[rocket.ordinal()] = rocket.getBayUnits();
            rocketBlast[rocket.ordinal()] = rocket.getBlastPower();
        }
        for (AerialBombType bomb : AerialBombType.values()) {
            aerialBayUnits[bomb.ordinal()] = bomb.getBayUnits();
            aerialBlast[bomb.ordinal()] = bomb.getBlastPower();
        }
        worldBorderCollision = GeneralConfig.worldBorderCollision;
        fall = StatesConfig.syncedFall();
        repair = ItemsConfig.syncedRepair();
    }

    public void applyEquipment() {
        for (BatteryPack pack : BatteryPack.values()) {
            pack.setMultipliers(packCapacity[pack.ordinal()], packPerformance[pack.ordinal()]);
        }
        for (DropBombType bomb : DropBombType.values()) {
            bomb.set(bombBayUnits[bomb.ordinal()], bombBlast[bomb.ordinal()], bombWeight[bomb.ordinal()]);
        }
        for (RocketType rocket : RocketType.values()) {
            rocket.set(rocketBayUnits[rocket.ordinal()], rocketBlast[rocket.ordinal()]);
        }
        for (AerialBombType bomb : AerialBombType.values()) {
            bomb.set(aerialBayUnits[bomb.ordinal()], aerialBlast[bomb.ordinal()]);
        }
        GeneralConfig.worldBorderCollision = worldBorderCollision;
        StatesConfig.applySyncedFall(fall);
        ItemsConfig.applySyncedRepair(repair);
        StationsConfig.launchRampHealth = launchRampHealth;
        StationsConfig.runwayHealth = runwayHealth;
        ItemsConfig.detectorRange = detectorRange;
        AmmunitionConfig.artilleryBlastPower = artilleryBlast;
        WeaponsConfig.airMissileLockConeDegrees = airMissileLockCone;
        AmmunitionConfig.airMissileBlastPower = airMissileBlast;
    }

    public Map<String, String> getTypesJson() {
        return typesJson;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        int count = buf.readInt();
        for (int index = 0; index < count; index++) {
            typesJson.put(ByteBufUtils.readUTF8String(buf), ByteBufUtils.readUTF8String(buf));
        }
        for (int index = 0; index < packCapacity.length; index++) {
            packCapacity[index] = Math.max(0.1, Math.min(10, buf.readDouble()));
            packPerformance[index] = Math.max(0.1, Math.min(2, buf.readDouble()));
        }
        for (int index = 0; index < bombBayUnits.length; index++) {
            bombBayUnits[index] = Math.max(1, Math.min(16, buf.readInt()));
            bombBlast[index] = Math.max(0, Math.min(20, buf.readDouble()));
            bombWeight[index] = Math.max(0, Math.min(0.5, buf.readDouble()));
        }
        for (int index = 0; index < rocketBayUnits.length; index++) {
            rocketBayUnits[index] = Math.max(1, Math.min(16, buf.readInt()));
            rocketBlast[index] = Math.max(0, Math.min(20, buf.readDouble()));
        }
        for (int index = 0; index < aerialBayUnits.length; index++) {
            aerialBayUnits[index] = Math.max(1, Math.min(16, buf.readInt()));
            aerialBlast[index] = Math.max(0, Math.min(20, buf.readDouble()));
        }
        worldBorderCollision = buf.readBoolean();
        for (int index = 0; index < fall.length; index++) {
            fall[index] = buf.readDouble();
        }
        for (int index = 0; index < repair.length; index++) {
            repair[index] = buf.readDouble();
        }
        launchRampHealth = clamp(buf.readDouble(), 1, 1000, launchRampHealth);
        runwayHealth = clamp(buf.readDouble(), 1, 1000, runwayHealth);
        detectorRange = clamp(buf.readDouble(), 4, 256, detectorRange);
        artilleryBlast = clamp(buf.readDouble(), 0, 12, artilleryBlast);
        airMissileLockCone = clamp(buf.readDouble(), 2, 35, airMissileLockCone);
        airMissileBlast = clamp(buf.readDouble(), 0, 10, airMissileBlast);
    }

    private static double clamp(double value, double min, double max, double fallback) {
        return Double.isFinite(value) && value >= min && value <= max ? value : fallback;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(typesJson.size());
        for (Map.Entry<String, String> entry : typesJson.entrySet()) {
            ByteBufUtils.writeUTF8String(buf, entry.getKey());
            ByteBufUtils.writeUTF8String(buf, entry.getValue());
        }
        for (int index = 0; index < packCapacity.length; index++) {
            buf.writeDouble(packCapacity[index]);
            buf.writeDouble(packPerformance[index]);
        }
        for (int index = 0; index < bombBayUnits.length; index++) {
            buf.writeInt(bombBayUnits[index]);
            buf.writeDouble(bombBlast[index]);
            buf.writeDouble(bombWeight[index]);
        }
        for (int index = 0; index < rocketBayUnits.length; index++) {
            buf.writeInt(rocketBayUnits[index]);
            buf.writeDouble(rocketBlast[index]);
        }
        for (int index = 0; index < aerialBayUnits.length; index++) {
            buf.writeInt(aerialBayUnits[index]);
            buf.writeDouble(aerialBlast[index]);
        }
        buf.writeBoolean(worldBorderCollision);
        for (double value : fall) {
            buf.writeDouble(value);
        }
        for (double value : repair) {
            buf.writeDouble(value);
        }
        buf.writeDouble(launchRampHealth);
        buf.writeDouble(runwayHealth);
        buf.writeDouble(detectorRange);
        buf.writeDouble(artilleryBlast);
        buf.writeDouble(airMissileLockCone);
        buf.writeDouble(airMissileBlast);
    }
}
