package io.github.duckysmacky.combatdrones.common.inventory;

import io.github.duckysmacky.combatdrones.common.data.CargoCrate;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.text.ITextComponent;

import java.util.List;

/** An entity with cargo crates a player can open. The crates are the server's; clients only see them through the screen. */
public interface CargoHolder {
    /** What a viewer may do with the crates, on top of moving items in and out of them. */
    enum Access {
        ITEMS, UNLOAD, MANAGE
    }

    /** How far from the holder's hitbox its screen stays open, blocks. */
    double REACH = 6;

    /** The live crates in order, the same list for as long as it's the same cargo; empty once they're gone. */
    List<CargoCrate> getCrates();

    /** Crates to make room for on the screen. */
    int getCrateCapacity();

    Access getCargoAccess();

    /** Takes a crate out of the hold. Only called with access to unload. */
    CargoCrate takeCrate(int index);

    /** Swaps a crate with its neighbour. Only called with access to manage. */
    void swapCrates(int first, int second);

    ITextComponent getCargoTitle();

    static boolean inReach(Entity holder, EntityPlayer player) {
        return !holder.isDead && holder.world == player.world
                && holder.getEntityBoundingBox().grow(REACH).intersects(player.getEntityBoundingBox());
    }
}
