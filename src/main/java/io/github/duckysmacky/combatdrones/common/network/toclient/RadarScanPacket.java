package io.github.duckysmacky.combatdrones.common.network.toclient;

import io.github.duckysmacky.combatdrones.CombatDrones;
import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

import java.util.ArrayList;
import java.util.List;

/** A radar scan's centre, coverage and contacts relative to the centre. */
public class RadarScanPacket implements IMessage {
    public static final int MAX_CONTACTS = 4096;

    public enum Affiliation {
        OWN, TEAM, ENEMY
    }

    public static final class Contact {
        public final float x;
        public final float z;
        public final float heading;
        public final String model;
        public final Affiliation affiliation;

        public Contact(float x, float z, float heading, String model, Affiliation affiliation) {
            this.x = x;
            this.z = z;
            this.heading = heading;
            this.model = model;
            this.affiliation = affiliation;
        }

        private static Contact read(ByteBuf buf) {
            return new Contact(buf.readFloat(), buf.readFloat(), buf.readFloat(), ByteBufUtils.readUTF8String(buf),
                    Affiliation.values()[buf.readUnsignedByte()]);
        }

        private void write(ByteBuf buf) {
            buf.writeFloat(x);
            buf.writeFloat(z);
            buf.writeFloat(heading);
            ByteBufUtils.writeUTF8String(buf, model);
            buf.writeByte(affiliation.ordinal());
        }
    }

    public boolean open;
    public int dimension;
    public double x;
    public double z;
    public int size;
    public int interval;
    public List<Contact> contacts;

    public RadarScanPacket() {
    }

    public RadarScanPacket(boolean open, int dimension, double x, double z, int size, int interval, List<Contact> contacts) {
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
            contacts.add(Contact.read(buf));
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
        for (Contact contact : contacts) {
            contact.write(buf);
        }
    }

    public static class Handler implements IMessageHandler<RadarScanPacket, IMessage> {
        @Override
        public IMessage onMessage(RadarScanPacket message, MessageContext context) {
            FMLCommonHandler.instance().getWorldThread(context.netHandler).addScheduledTask(() -> CombatDrones.proxy.handleClientPacket(message));
            return null;
        }
    }
}
