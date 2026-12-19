package io.github.duckysmacky.combatdrones.item;

import io.github.duckysmacky.combatdrones.ModSounds;
import io.github.duckysmacky.combatdrones.client.Tooltips;
import io.github.duckysmacky.combatdrones.config.ModConfig;
import io.github.duckysmacky.combatdrones.entity.EntitySamLauncher;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;

/** Places a SAM Launcher on top of the clicked block, facing where the player looks, with the missiles and damage the item carries. */
public class ItemSamLauncher extends ItemWithTooltip {
    private static final String TAG_MISSILES = "Missiles";

    public ItemSamLauncher() {
        setMaxStackSize(1);
    }

    /** A fresh launcher comes empty. */
    public static int getMissiles(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag != null ? Math.min(ModConfig.samCapacity, tag.getInteger(TAG_MISSILES)) : 0;
    }

    public static ItemStack withMissiles(ItemStack stack, int missiles) {
        if (!stack.hasTagCompound()) {
            stack.setTagCompound(new NBTTagCompound());
        }
        stack.getTagCompound().setInteger(TAG_MISSILES, missiles);
        return stack;
    }

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (facing != EnumFacing.UP) {
            return EnumActionResult.FAIL;
        }
        if (!world.isRemote) {
            ItemStack stack = player.getHeldItem(hand);
            world.spawnEntity(new EntitySamLauncher(world, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, player.rotationYaw, player.getUniqueID(),
                    getMissiles(stack), ItemDrone.getHealth(stack)));
            world.playSound(null, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, ModSounds.RAMP_PLACE, SoundCategory.PLAYERS, 0.8F, 0.9F);
            if (!player.capabilities.isCreativeMode) {
                stack.shrink(1);
            }
        }
        return EnumActionResult.SUCCESS;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        Tooltips.addSummary(getTranslationKey(), tooltip);
        tooltip.add(TextFormatting.AQUA + I18n.format("tooltip.combat_drones.sam_launcher.missiles", getMissiles(stack), ModConfig.samCapacity));
        Tooltips.addDamage(ItemDrone.getHealth(stack), tooltip);
        Tooltips.addDetails(getTranslationKey(), tooltip);
    }
}
