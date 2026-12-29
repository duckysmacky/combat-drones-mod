package io.github.duckysmacky.combatdrones.common.network.toserver;

import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityHandFlownDrone;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

/** Client to server: the pilot pulled the trigger (LMB). What it does is up to the drone; the server validates. */
public class TriggerPacket implements IMessage {
    private int droneId;

    public TriggerPacket() {
    }

    public TriggerPacket(int droneId) {
        this.droneId = droneId;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        droneId = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(droneId);
    }

    public void handle(EntityPlayerMP player) {
        Entity entity = player.world.getEntityByID(this.droneId);
        if (entity instanceof EntityHandFlownDrone) {
            ((EntityHandFlownDrone) entity).onTrigger(player);
        }
    }
}
