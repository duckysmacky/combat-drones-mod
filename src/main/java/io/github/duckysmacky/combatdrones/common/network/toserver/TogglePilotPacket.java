package io.github.duckysmacky.combatdrones.common.network.toserver;

import io.github.duckysmacky.combatdrones.server.system.RemoteSessions;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

/**
 * Client to server: the FPV key (or Esc during a remote session). Leaves an active session,
 * otherwise connects to the vehicle linked on the held remote controller. No payload; the server decides.
 */
public class TogglePilotPacket implements IMessage {
    @Override
    public void fromBytes(ByteBuf buf) {
    }

    @Override
    public void toBytes(ByteBuf buf) {
    }

    public void handle(EntityPlayerMP player) {
        RemoteSessions.togglePilot(player);
    }
}
