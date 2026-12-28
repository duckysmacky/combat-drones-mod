package io.github.duckysmacky.combatdrones.common.network.toclient;

import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.config.ModConfig;
import io.github.duckysmacky.combatdrones.common.data.AerialBombType;
import io.github.duckysmacky.combatdrones.common.data.BatteryPack;
import io.github.duckysmacky.combatdrones.common.data.DropBombType;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.data.RocketType;
import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Server to client on login and config reload: every drone type as JSON keyed by ID, battery pack, bomb and rocket values, and
 * the server settings client-side prediction depends on.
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
    /** Per size: blast power, hand-drop cooldown, carpet interval. */
    private final double[][] aerialStats = new double[AerialBombType.values().length][3];
    private boolean worldBorderCollision;
    private double steerConeDegrees;
    private double[] fall = new double[8];
    private double[] repair = new double[4];
    private double launchRampHealth = ModConfig.launchRampHealth;
    private double runwayHealth = ModConfig.runwayHealth;
    private double detectorRange = ModConfig.detectorRange;
    private double artilleryBlast = ModConfig.artilleryBlastPower;
    private double airMissileLockCone = ModConfig.airMissileLockConeDegrees;
    private double airMissileBlast = ModConfig.airMissileBlastPower;
    private double crateDropInterval = ModConfig.crateDropIntervalTicks;
    private final Map<String, Double> grenadeBonus = new LinkedHashMap<>();

    public TypeSyncPacket() {
    }

    public TypeSyncPacket(Collection<VehicleType> types) {
        for (VehicleType type : types) {
            typesJson.put(type.getId(), type.toJson());
            grenadeBonus.put(type.getId(), ModConfig.droneSettings(type).grenadeBlastBonus);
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
            aerialStats[bomb.ordinal()] = new double[]{bomb.getBlastPower(), bomb.getCooldownTicks(), bomb.getCarpetIntervalTicks()};
        }
        worldBorderCollision = ModConfig.worldBorderCollision;
        steerConeDegrees = ModConfig.steerConeDegrees;
        fall = ModConfig.syncedFall();
        repair = ModConfig.syncedRepair();
    }

    /** Client side: adopt the server's battery pack and bomb values and synced settings. */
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
            double[] stats = aerialStats[bomb.ordinal()];
            bomb.set(aerialBayUnits[bomb.ordinal()], stats[0], stats[1], stats[2]);
        }
        ModConfig.worldBorderCollision = worldBorderCollision;
        ModConfig.steerConeDegrees = steerConeDegrees;
        ModConfig.applySyncedFall(fall);
        ModConfig.applySyncedRepair(repair);
        ModConfig.launchRampHealth = launchRampHealth;
        ModConfig.runwayHealth = runwayHealth;
        ModConfig.detectorRange = detectorRange;
        ModConfig.artilleryBlastPower = artilleryBlast;
        ModConfig.airMissileLockConeDegrees = airMissileLockCone;
        ModConfig.airMissileBlastPower = airMissileBlast;
        ModConfig.crateDropIntervalTicks = crateDropInterval;
        grenadeBonus.forEach(ModConfig::applySyncedGrenadeBlastBonus);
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
            // Clamp like the config does, so a hostile server can't send absurd values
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
            aerialStats[index] = new double[]{Math.max(0, Math.min(20, buf.readDouble())), Math.max(1, Math.min(1200, buf.readDouble())),
                    Math.max(1, Math.min(1200, buf.readDouble()))};
        }
        worldBorderCollision = buf.readBoolean();
        steerConeDegrees = Math.max(0, Math.min(60, buf.readDouble()));
        for (int index = 0; index < fall.length; index++) {
            fall[index] = buf.readDouble();
        }
        for (int index = 0; index < repair.length; index++) {
            repair[index] = buf.readDouble();
        }
        if (buf.readableBytes() >= 2 * Double.BYTES) {
            double ramp = buf.readDouble();
            double runway = buf.readDouble();
            if (ramp >= 1 && ramp <= 1000 && runway >= 1 && runway <= 1000) {
                launchRampHealth = ramp;
                runwayHealth = runway;
            }
        }
        if (buf.readableBytes() >= (2L + typesJson.size()) * Double.BYTES) {
            double range = buf.readDouble();
            double blast = buf.readDouble();
            if (range >= 4 && range <= 256) {
                detectorRange = range;
            }
            if (blast >= 0 && blast <= 12) {
                artilleryBlast = blast;
            }
            for (String id : typesJson.keySet()) {
                grenadeBonus.put(id, buf.readDouble());
            }
        }
        if (buf.readableBytes() >= 2 * Double.BYTES) {
            double cone = buf.readDouble();
            double airBlast = buf.readDouble();
            if (cone >= 2 && cone <= 35) {
                airMissileLockCone = cone;
            }
            if (airBlast >= 0 && airBlast <= 10) {
                airMissileBlast = airBlast;
            }
        }
        if (buf.readableBytes() >= Double.BYTES) {
            crateDropInterval = Math.max(1, Math.min(1200, buf.readDouble()));
        }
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
            for (double stat : aerialStats[index]) {
                buf.writeDouble(stat);
            }
        }
        buf.writeBoolean(worldBorderCollision);
        buf.writeDouble(steerConeDegrees);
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
        for (String id : typesJson.keySet()) {
            buf.writeDouble(grenadeBonus.get(id));
        }
        buf.writeDouble(airMissileLockCone);
        buf.writeDouble(airMissileBlast);
        buf.writeDouble(crateDropInterval);
    }

    public static class Handler implements IMessageHandler<TypeSyncPacket, IMessage> {
        @Override
        public IMessage onMessage(TypeSyncPacket message, MessageContext context) {
            FMLCommonHandler.instance().getWorldThread(context.netHandler).addScheduledTask(() -> CombatDrones.proxy.handleClientPacket(message));
            return null;
        }
    }
}
