package io.github.duckysmacky.combatdrones.common.item;

import io.github.duckysmacky.combatdrones.common.registry.ModSounds;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityCargoCrate;
import io.github.duckysmacky.combatdrones.common.data.CargoCrate;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;

/** Places a cargo crate, with whatever it carries, on top of the clicked block. */
public class ItemCargoCrate extends ItemWithTooltip {
    private static final int LISTED_ITEMS = 5;

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (facing != EnumFacing.UP) {
            return EnumActionResult.FAIL;
        }
        if (!world.isRemote) {
            ItemStack stack = player.getHeldItem(hand);
            EntityCargoCrate placed = new EntityCargoCrate(world, CargoCrate.fromStack(stack), pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5,
                    player.getHorizontalFacing().getHorizontalAngle());
            world.spawnEntity(placed);
            world.playSound(null, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, ModSounds.RAMP_PLACE, SoundCategory.PLAYERS, 0.8F, 1.2F);
            if (!player.capabilities.isCreativeMode) {
                stack.shrink(1);
            }
        }
        return EnumActionResult.SUCCESS;
    }

}
