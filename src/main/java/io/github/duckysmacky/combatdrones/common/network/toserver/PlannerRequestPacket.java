package io.github.duckysmacky.combatdrones.common.network.toserver;


import io.github.duckysmacky.combatdrones.server.system.PlannerServer;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.github.duckysmacky.combatdrones.server.system.RemoteSessions;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

/** Client to server: refresh the planner or open it from a flight session. */
public class PlannerRequestPacket implements IMessage {
    private boolean openFromSession;

    public PlannerRequestPacket() {
    }

    public PlannerRequestPacket(boolean openFromSession) {
        this.openFromSession = openFromSession;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        openFromSession = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBoolean(openFromSession);
    }

    public void handle(EntityPlayerMP player) {
        if (this.openFromSession) {
            EntityAircraft unit = RemoteSessions.plannerUnit(player);
            if (unit != null) {
                PlannerServer.openAll(player, unit.getEntityId());
            }
        } else {
            PlannerServer.refresh(player, -1);
        }
    }
}
