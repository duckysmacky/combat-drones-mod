package io.github.duckysmacky.combatdrones.common.network.toserver;

import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/** Client to server: pop flares on a unit, from a session with no stick or gunner input or from the Mission Planner. */
public class FlarePacket implements IMessage {
    private int unitId;

    public FlarePacket() {
    }

    public FlarePacket(int unitId) {
        this.unitId = unitId;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        unitId = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(unitId);
    }

    public static class Handler implements IMessageHandler<FlarePacket, IMessage> {
        @Override
        public IMessage onMessage(FlarePacket message, MessageContext context) {
            EntityPlayerMP player = context.getServerHandler().player;
            FMLCommonHandler.instance().getWorldThread(context.netHandler).addScheduledTask(() -> {
                Entity entity = player.world.getEntityByID(message.unitId);
                if (entity instanceof EntityAircraft) {
                    ((EntityAircraft) entity).requestFlares(player);
                }
            });
            return null;
        }
    }
}
