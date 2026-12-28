package io.github.duckysmacky.combatdrones.common.item;

import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;

/** Helmet required to enter FPV. */
public class ItemGoggles extends ItemArmor {
    public ItemGoggles(ArmorMaterial material) {
        super(material, 0, EntityEquipmentSlot.HEAD);
    }

}
