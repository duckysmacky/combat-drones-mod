package io.github.duckysmacky.combatdrones.common.network.toclient;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

/**
 * Server to client: a remote session started (the vehicle ridden, whether it's under manual control, whether it's a
 * hand-flown drone, and where the player's body was left) or ended (-1).
 */
public class RemoteSessionPacket implements IMessage {
    private int unitId;
    private boolean control;
    private boolean drone;
    private boolean controller;
    private int slot;
    private double homeX;
    private double homeY;
    private double homeZ;

    public RemoteSessionPacket() {
    }

    public RemoteSessionPacket(int unitId, boolean control, boolean drone, boolean controller, int slot, double homeX, double homeY, double homeZ) {
        this.unitId = unitId;
        this.control = control;
        this.drone = drone;
        this.controller = controller;
        this.slot = slot;
        this.homeX = homeX;
        this.homeY = homeY;
        this.homeZ = homeZ;
    }

    public int getUnitId() {
        return unitId;
    }

    public boolean isControl() {
        return control;
    }

    public boolean isDrone() {
        return drone;
    }

    public boolean usesController() {
        return controller;
    }

    public int getSlot() {
        return slot;
    }

    public double getHomeX() {
        return homeX;
    }

    public double getHomeY() {
        return homeY;
    }

    public double getHomeZ() {
        return homeZ;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        unitId = buf.readInt();
        control = buf.readBoolean();
        drone = buf.readBoolean();
        controller = buf.readBoolean();
        slot = buf.readUnsignedByte();
        homeX = buf.readDouble();
        homeY = buf.readDouble();
        homeZ = buf.readDouble();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(unitId);
        buf.writeBoolean(control);
        buf.writeBoolean(drone);
        buf.writeBoolean(controller);
        buf.writeByte(slot);
        buf.writeDouble(homeX);
        buf.writeDouble(homeY);
        buf.writeDouble(homeZ);
    }

}
