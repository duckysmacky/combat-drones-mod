package io.github.duckysmacky.combatdrones.common.item;

import io.github.duckysmacky.combatdrones.common.data.DropBombType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;

/** A droppable bomb of one size, loaded into a DJI-style drone's bomb bay. */
public class ItemBomb extends Item {
    private final DropBombType type;

    public ItemBomb(DropBombType type, int maxStackSize) {
        this.type = type;
        setMaxStackSize(maxStackSize);
    }

    public DropBombType getBombType() {
        return type;
    }

}
