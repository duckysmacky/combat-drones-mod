package io.github.duckysmacky.combatdrones.common;

import io.github.duckysmacky.combatdrones.common.inventory.CargoHolder;
import io.github.duckysmacky.combatdrones.common.inventory.ContainerCargo;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.IGuiHandler;

import javax.annotation.Nullable;

/** Server-safe lifecycle hooks; {@code client.ClientProxy} adds the client-only setup. */
public class CommonProxy implements IGuiHandler {
    public void preInit() {
    }

    public void init() {
    }

    /** The one container screen: a {@link CargoHolder}'s crates. ID = the access, x = the holder's entity ID, y = crates to fit. */
    @Nullable
    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        Entity holder = world.getEntityByID(x);
        return holder instanceof CargoHolder ? new ContainerCargo(player.inventory, (CargoHolder) holder, y) : null;
    }

    @Nullable
    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return null;
    }

    /**
     * Client: spawns one of the mod's particles at a point with a starting velocity; {@code size} scales it (1 = about
     * a quarter block). Nothing on a dedicated server, so common code can call it freely.
     */
    public void fx(World world, Fx kind, double x, double y, double z, double velocityX, double velocityY, double velocityZ, float size) {
    }

    /** Client: keeps the hum of a switched-on EMP station, or of an EMP Gun orb in flight, playing. Nothing on a dedicated server. */
    public void empHum(Entity source) {
    }

    /** Client, each tick a Repair Tool burns in {@code holder}'s hand: its roar, flame and sparks. Nothing on a dedicated server. */
    public void torchBurning(EntityLivingBase holder) {
    }

    /** Client: dispatches a decoded client-bound packet on the client thread. Nothing on a dedicated server. */
    public void handleClientPacket(Object packet) {
    }
}
