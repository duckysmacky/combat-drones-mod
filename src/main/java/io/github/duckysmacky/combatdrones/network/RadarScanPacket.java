package io.github.duckysmacky.combatdrones.network;

import io.github.duckysmacky.combatdrones.client.ClientPacketHandlers;
import io.netty.buffer.ByteBuf;
import net.minecraft.util.math.Vec2f;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

import java.util.ArrayList;
import java.util.List;

/** A radar scan's centre, coverage and contacts relative to the centre. */
public class RadarScanPacket implements IMessage {
    public static final int MAX_CONTACTS = 0xFFFF;

    public boolean open;
    public int dimension;
    public double x;
    public double z;
    public int size;
    public int interval;
    public List<Vec2f> contacts;

    public RadarScanPacket() {
    }

    public RadarScanPacket(boolean open, int dimension, double x, double z, int size, int interval, List<Vec2f> contacts) {
        this.open = open;
        this.dimension = dimension;
        this.x = x;
        this.z = z;
        this.size = size;
        this.interval = interval;
        this.contacts = contacts;
    }

    public RadarScanPacket forOpen() {
        return new RadarScanPacket(true, dimension, x, z, size, interval, contacts);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        open = buf.readBoolean();
        dimension = buf.readInt();
        x = buf.readDouble();
        z = buf.readDouble();
        size = buf.readUnsignedShort();
        interval = buf.readUnsignedShort();
        int count = buf.readUnsignedShort();
        contacts = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            contacts.add(new Vec2f(buf.readFloat(), buf.readFloat()));
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBoolean(open);
        buf.writeInt(dimension);
        buf.writeDouble(x);
        buf.writeDouble(z);
        buf.writeShort(size);
        buf.writeShort(interval);
        buf.writeShort(contacts.size());
        for (Vec2f contact : contacts) {
            buf.writeFloat(contact.x);
            buf.writeFloat(contact.y);
        }
    }

    public static class Handler implements IMessageHandler<RadarScanPacket, IMessage> {
        @Override
        public IMessage onMessage(RadarScanPacket message, MessageContext context) {
            FMLCommonHandler.instance().getWorldThread(context.netHandler).addScheduledTask(() -> ClientPacketHandlers.onRadarScan(message));
            return null;
        }
    }
}
