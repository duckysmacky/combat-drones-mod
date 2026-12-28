package io.github.duckysmacky.combatdrones.common.item;

import io.github.duckysmacky.combatdrones.common.registry.ModSounds;
import net.minecraft.util.SoundCategory;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityMissilePad;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Places a Missile Launch Pad on top of the clicked block; the placer owns it. */
public class ItemMissilePad extends ItemWithTooltip {
    public ItemMissilePad() {
        setMaxStackSize(4);
    }

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (facing != EnumFacing.UP) {
            return EnumActionResult.FAIL;
        }
        if (!world.isRemote) {
            EntityMissilePad placed = new EntityMissilePad(world, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5,
                    player.rotationYaw, player.getUniqueID());
            placed.restoreHealth(player.getHeldItem(hand));
            world.spawnEntity(placed);
            world.playSound(null, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, ModSounds.RAMP_PLACE, SoundCategory.PLAYERS, 1.0F, 0.8F);
            if (!player.capabilities.isCreativeMode) {
                player.getHeldItem(hand).shrink(1);
            }
        }
        return EnumActionResult.SUCCESS;
    }
}
