package io.github.duckysmacky.combatdrones.common.network.toserver;

import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

import javax.annotation.Nullable;

/**
 * Client to server, every tick from the gunship's gunner seat: where the camera aims (and, while firing, the point the
 * crosshair is on), whether the trigger is held and which weapon station is selected. The server fires real projectiles
 * from the unit itself, so a client can only pick where to shoot, never where a round lands.
 */
public class GunnerInputPacket implements IMessage {
    private int unitId;
    private Vec3d aim;
    @Nullable
    private Vec3d target;
    private boolean trigger;
    private int station;
    private boolean flare;

    public GunnerInputPacket() {
    }

    public GunnerInputPacket(int unitId, Vec3d aim, @Nullable Vec3d target, boolean trigger, int station, boolean flare) {
        this.unitId = unitId;
        this.aim = aim;
        this.target = target;
        this.trigger = trigger;
        this.station = station;
        this.flare = flare;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        unitId = buf.readInt();
        aim = new Vec3d(buf.readFloat(), buf.readFloat(), buf.readFloat());
        target = buf.readBoolean() ? new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble()) : null;
        trigger = buf.readBoolean();
        station = buf.readUnsignedByte();
        flare = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(unitId);
        buf.writeFloat((float) aim.x);
        buf.writeFloat((float) aim.y);
        buf.writeFloat((float) aim.z);
        buf.writeBoolean(target != null);
        if (target != null) {
            buf.writeDouble(target.x);
            buf.writeDouble(target.y);
            buf.writeDouble(target.z);
        }
        buf.writeBoolean(trigger);
        buf.writeByte(station);
        buf.writeBoolean(flare);
    }

    public void handle(EntityPlayerMP player) {
        Entity entity = player.world.getEntityByID(this.unitId);
        if (entity instanceof EntityAircraft) {
            ((EntityAircraft) entity).acceptGunnerInput(player, this.aim, this.target, this.trigger, this.station, this.flare);
        }
    }
}
