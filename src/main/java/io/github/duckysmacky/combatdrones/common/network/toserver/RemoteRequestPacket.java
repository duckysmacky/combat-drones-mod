package io.github.duckysmacky.combatdrones.common.network.toserver;


import io.github.duckysmacky.combatdrones.server.system.PlannerServer;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityRunway;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.github.duckysmacky.combatdrones.server.system.RemoteSessions;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

/**
 * Client to server: view a unit in flight, or take control of a unit or parked plane (Mission Planner buttons, or Shift+right-click
 * with the planner, which falls back to the first flyable unit when the requested one can't be flown).
 */
public class RemoteRequestPacket implements IMessage {
    private int unitId;
    private boolean control;
    private boolean fallback;

    public RemoteRequestPacket() {
    }

    public RemoteRequestPacket(int unitId, boolean control) {
        this(unitId, control, false);
    }

    public RemoteRequestPacket(int unitId, boolean control, boolean fallback) {
        this.unitId = unitId;
        this.control = control;
        this.fallback = fallback;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        unitId = buf.readInt();
        control = buf.readBoolean();
        fallback = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(unitId);
        buf.writeBoolean(control);
        buf.writeBoolean(fallback);
    }

    public void handle(EntityPlayerMP player) {
        if (RemoteSessions.isRemote(player) || !RemoteSessions.canUsePlanner(player)) {
            return;
        }
        Entity entity = player.world.getEntityByID(this.unitId);
        if (this.fallback && !PlannerServer.isFlyable(player, entity)) {
            entity = PlannerServer.firstFlyable(player);
        }
        String problem = "message.combat_drones.planner.unit_gone";
        if (entity instanceof EntityAircraft && !((EntityAircraft) entity).isParked()) {
            problem = RemoteSessions.start(player, (EntityAircraft) entity, this.control);
        } else if (control && entity instanceof EntityRunway) {
            problem = RemoteSessions.startParked(player, (EntityRunway) entity);
        }
        if (problem != null) {
            player.sendStatusMessage(new TextComponentTranslation(problem), true);
        }
    }
}
