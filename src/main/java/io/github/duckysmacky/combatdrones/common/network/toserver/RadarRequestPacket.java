package io.github.duckysmacky.combatdrones.common.network.toserver;

import io.github.duckysmacky.combatdrones.server.system.DroneRadar;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/** Requests the next radar scan while the radar screen is open. */
public class RadarRequestPacket implements IMessage {
    @Override
    public void fromBytes(ByteBuf buf) {
    }

    @Override
    public void toBytes(ByteBuf buf) {
    }

    public static class Handler implements IMessageHandler<RadarRequestPacket, IMessage> {
        @Override
        public IMessage onMessage(RadarRequestPacket message, MessageContext context) {
            EntityPlayerMP player = context.getServerHandler().player;
            FMLCommonHandler.instance().getWorldThread(context.netHandler).addScheduledTask(() -> DroneRadar.sendScan(player, false));
            return null;
        }
    }
}
