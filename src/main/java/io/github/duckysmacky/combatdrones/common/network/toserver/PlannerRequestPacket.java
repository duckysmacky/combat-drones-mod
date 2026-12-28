package io.github.duckysmacky.combatdrones.common.network.toserver;


import io.github.duckysmacky.combatdrones.server.system.PlannerServer;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.github.duckysmacky.combatdrones.server.system.RemoteSessions;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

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

    public static class Handler implements IMessageHandler<PlannerRequestPacket, IMessage> {
        @Override
        public IMessage onMessage(PlannerRequestPacket message, MessageContext context) {
            EntityPlayerMP player = context.getServerHandler().player;
            FMLCommonHandler.instance().getWorldThread(context.netHandler).addScheduledTask(() -> {
                if (message.openFromSession) {
                    EntityAircraft unit = RemoteSessions.plannerUnit(player);
                    if (unit != null) {
                        PlannerServer.openAll(player, unit.getEntityId());
                    }
                } else {
                    PlannerServer.refresh(player, -1);
                }
            });
            return null;
        }
    }
}
