package io.github.duckysmacky.combatdrones.common.network.toserver;

import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

/**
 * Client to server: request toggling a dual-mode aircraft between its primary (Flight) and secondary mission mode.
 * Works both while riding the aircraft and remotely from the Mission Planner.
 */
public class AircraftModePacket implements IMessage {
    private int unitId;
    private boolean fromPlanner;

    public AircraftModePacket() {
    }

    public AircraftModePacket(int unitId, boolean fromPlanner) {
        this.unitId = unitId;
        this.fromPlanner = fromPlanner;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        unitId = buf.readInt();
        fromPlanner = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(unitId);
        buf.writeBoolean(fromPlanner);
    }

    public void handle(EntityPlayerMP player) {
        Entity entity = player.world.getEntityByID(this.unitId);
        if (entity instanceof EntityAircraft) {
            ((EntityAircraft) entity).requestModeToggle(player, this.fromPlanner);
        }
    }
}
