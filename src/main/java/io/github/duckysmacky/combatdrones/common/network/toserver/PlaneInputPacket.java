package io.github.duckysmacky.combatdrones.common.network.toserver;

import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * Client to server, once per tick under "Take control": stick, throttle, trigger, stick mode (assisted: the stick
 * sets the attitude; free: it sets rotation rates), boost, and whether a bomber's pilot is at the bombsight (the plane
 * then holds its heading and height) for a ramp unit. Intent only.
 */
public class PlaneInputPacket implements IMessage {
    private int unitId;
    private double pitch;
    private double roll;
    private double throttle;
    private boolean trigger;
    private boolean free;
    private boolean boost;
    private boolean sight;
    private int station;
    private boolean flare;

    public PlaneInputPacket() {
    }

    public PlaneInputPacket(int unitId, double pitch, double roll, double throttle, boolean trigger, boolean free, boolean boost, boolean sight) {
        this(unitId, pitch, roll, throttle, trigger, free, boost, sight, 0, false);
    }

    public PlaneInputPacket(int unitId, double pitch, double roll, double throttle, boolean trigger, boolean free, boolean boost, boolean sight,
                            int station, boolean flare) {
        this.unitId = unitId;
        this.pitch = pitch;
        this.roll = roll;
        this.throttle = throttle;
        this.trigger = trigger;
        this.free = free;
        this.boost = boost;
        this.sight = sight;
        this.station = station;
        this.flare = flare;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        unitId = buf.readInt();
        // Never trust the wire: clamp every axis, NaN becomes neutral
        pitch = clamp(buf.readFloat(), -1);
        roll = clamp(buf.readFloat(), -1);
        throttle = clamp(buf.readFloat(), 0);
        trigger = buf.readBoolean();
        free = buf.readBoolean();
        boost = buf.readBoolean();
        sight = buf.readBoolean();
        station = buf.readByte();
        flare = buf.readBoolean();
    }

    private static double clamp(float value, double min) {
        return Float.isNaN(value) ? 0 : Math.max(min, Math.min(1, value));
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(unitId);
        buf.writeFloat((float) pitch);
        buf.writeFloat((float) roll);
        buf.writeFloat((float) throttle);
        buf.writeBoolean(trigger);
        buf.writeBoolean(free);
        buf.writeBoolean(boost);
        buf.writeBoolean(sight);
        buf.writeByte(station);
        buf.writeBoolean(flare);
    }

    public static class Handler implements IMessageHandler<PlaneInputPacket, IMessage> {
        @Override
        public IMessage onMessage(PlaneInputPacket message, MessageContext context) {
            EntityPlayerMP player = context.getServerHandler().player;
            FMLCommonHandler.instance().getWorldThread(context.netHandler).addScheduledTask(() -> {
                Entity entity = player.world.getEntityByID(message.unitId);
                if (entity instanceof EntityAircraft) {
                    // The unit itself rejects anyone who isn't its controller
                    ((EntityAircraft) entity).acceptManualInput(player, message.pitch, message.roll, message.throttle, message.trigger, message.free, message.boost,
                            message.sight, message.station, message.flare);
                }
            });
            return null;
        }
    }
}
