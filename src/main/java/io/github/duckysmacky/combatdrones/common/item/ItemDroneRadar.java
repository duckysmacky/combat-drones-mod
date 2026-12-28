package io.github.duckysmacky.combatdrones.common.item;

import io.github.duckysmacky.combatdrones.common.registry.ModItems;
import io.github.duckysmacky.combatdrones.server.system.DroneRadar;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.world.World;

public class ItemDroneRadar extends ItemWithTooltip {
    public ItemDroneRadar() {
        setMaxStackSize(1);
    }

    public static boolean isHeldBy(EntityPlayer player) {
        return player.getHeldItemMainhand().getItem() == ModItems.droneRadar
                || player.getHeldItemOffhand().getItem() == ModItems.droneRadar;
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        if (!world.isRemote && player instanceof EntityPlayerMP) {
            DroneRadar.sendScan((EntityPlayerMP) player, true);
        }
        return new ActionResult<>(EnumActionResult.SUCCESS, player.getHeldItem(hand));
    }
}
