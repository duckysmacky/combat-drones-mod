package io.github.duckysmacky.combatdrones.common.network.toclient;

import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.entity.base.LockOnCarrier;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.Entity;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * Server to a player a Recon UAV or Recon Drone is after, or whose aircraft a Stinger is ({@code source}). {@code locked} false: a
 * lock-on on them is building ({@code value} = progress 0..1, 0 = it stopped). {@code locked} true: they're locked on
 * ({@code value} = seconds left, 0 = it ended). Never says who. Warnings about one of their aircraft carry its entity
 * id and type id ({@code vehicleId} -1 and an empty type when the warning is about the player themself), plus the
 * launcher's entity id so two launchers on one aircraft stay two warnings.
 */
public class LockWarningPacket implements IMessage {
    public static final int UAV = 0;
    public static final int STINGER = 1;
    public static final int RECON_DRONE = 2;
    /** A Pilot Detector found the player's stand-in body: always {@code locked}, {@code value} = seconds its dot lasts. */
    public static final int DETECTOR = 3;

    private boolean locked;
    private float value;
    private int source;
    private int vehicleId = -1;
    private String vehicleType = "";
    private int launcherId = -1;

    public LockWarningPacket() {
    }

    public LockWarningPacket(boolean locked, float value) {
        this(locked, value, UAV);
    }

    public LockWarningPacket(boolean locked, float value, int source) {
        this.locked = locked;
        this.value = value;
        this.source = source;
    }

    /** A warning about {@code vehicle}, one of the player's aircraft, from the launcher {@code launcherId}. */
    public LockWarningPacket(boolean locked, float value, int source, Entity vehicle, int launcherId) {
        this(locked, value, source);
        this.vehicleId = vehicle.getEntityId();
        this.launcherId = launcherId;
        VehicleType type = vehicle instanceof LockOnCarrier ? ((LockOnCarrier) vehicle).getVehicleType() : null;
        this.vehicleType = type == null ? "" : type.getId();
    }

    /** The end of {@code launcherId}'s warning about the vehicle {@code vehicleId}. */
    public static LockWarningPacket ended(boolean locked, int source, int vehicleId, int launcherId) {
        LockWarningPacket packet = new LockWarningPacket(locked, 0, source);
        packet.vehicleId = vehicleId;
        packet.launcherId = launcherId;
        return packet;
    }

    public int getSource() {
        return source;
    }

    public boolean isLocked() {
        return locked;
    }

    public float getValue() {
        return value;
    }

    public int getVehicleId() {
        return vehicleId;
    }

    public String getVehicleType() {
        return vehicleType;
    }

    public int getLauncherId() {
        return launcherId;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        locked = buf.readBoolean();
        value = buf.readFloat();
        source = buf.readByte();
        vehicleId = buf.readInt();
        vehicleType = ByteBufUtils.readUTF8String(buf);
        launcherId = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBoolean(locked);
        buf.writeFloat(value);
        buf.writeByte(source);
        buf.writeInt(vehicleId);
        ByteBufUtils.writeUTF8String(buf, vehicleType);
        buf.writeInt(launcherId);
    }

    public static class Handler implements IMessageHandler<LockWarningPacket, IMessage> {
        @Override
        public IMessage onMessage(LockWarningPacket message, MessageContext context) {
            FMLCommonHandler.instance().getWorldThread(context.netHandler).addScheduledTask(() -> CombatDrones.proxy.handleClientPacket(message));
            return null;
        }
    }
}
