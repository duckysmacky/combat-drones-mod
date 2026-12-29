package io.github.duckysmacky.combatdrones.common.network.toserver;

import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

/**
 * Client to server: strike what the unit's camera is pointing at (click-designate scheme). Carries only the look
 * direction; the server raytraces from the unit itself, so a client can't place a target anywhere.
 */
public class DesignatePacket implements IMessage {
    private int unitId;
    private Vec3d direction;

    public DesignatePacket() {
    }

    public DesignatePacket(int unitId, Vec3d direction) {
        this.unitId = unitId;
        this.direction = direction;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        unitId = buf.readInt();
        direction = new Vec3d(buf.readFloat(), buf.readFloat(), buf.readFloat());
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(unitId);
        buf.writeFloat((float) direction.x);
        buf.writeFloat((float) direction.y);
        buf.writeFloat((float) direction.z);
    }

    public void handle(EntityPlayerMP player) {
        Entity entity = player.world.getEntityByID(this.unitId);
        if (entity instanceof EntityAircraft) {
            ((EntityAircraft) entity).designate(player, this.direction);
        }
    }
}
