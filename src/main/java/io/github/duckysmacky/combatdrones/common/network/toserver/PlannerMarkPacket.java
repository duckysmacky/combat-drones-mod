package io.github.duckysmacky.combatdrones.common.network.toserver;


import io.github.duckysmacky.combatdrones.common.network.RouteCodec;
import io.github.duckysmacky.combatdrones.server.system.PlannerServer;
import io.github.duckysmacky.combatdrones.common.physics.Route;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

/**
 * Client to server: "Mark target" in the Mission Planner. Arms a mark for a ramp (or a unit in flight) along with the
 * player's unsent route draft; the next right-click with the planner picks the Destroy target in the world.
 */
public class PlannerMarkPacket implements IMessage {
    public int rampId = -1;
    public int unitId = -1;
    public Route draft;

    public PlannerMarkPacket() {
    }

    public PlannerMarkPacket(int rampId, int unitId, Route draft) {
        this.rampId = rampId;
        this.unitId = unitId;
        this.draft = draft;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        rampId = buf.readInt();
        unitId = buf.readInt();
        draft = RouteCodec.read(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(rampId);
        buf.writeInt(unitId);
        RouteCodec.write(buf, draft);
    }

    public void handle(EntityPlayerMP player) {
        PlannerServer.armMark(player, this);
    }
}
