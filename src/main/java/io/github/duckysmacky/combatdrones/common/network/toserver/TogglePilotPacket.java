package io.github.duckysmacky.combatdrones.common.network.toserver;

import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityHandFlownDrone;
import io.github.duckysmacky.combatdrones.server.system.RemoteSessions;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

/**
 * Client to server: the FPV key (or Esc during a remote session). Leaves a remote session if the player is in one,
 * otherwise enters or leaves FPV with the drone linked to the held remote. No payload; the server decides.
 */
public class TogglePilotPacket implements IMessage {
    @Override
    public void fromBytes(ByteBuf buf) {
    }

    @Override
    public void toBytes(ByteBuf buf) {
    }

    public void handle(EntityPlayerMP player) {
        // A drone's FPV session ends through the drone itself (clean exit, it hovers); a ramp unit's directly
        if (RemoteSessions.isRemote(player) && !RemoteSessions.isDroneSession(player)) {
            RemoteSessions.end(player, null);
        } else {
            EntityHandFlownDrone.togglePilot(player);
        }
    }
}
