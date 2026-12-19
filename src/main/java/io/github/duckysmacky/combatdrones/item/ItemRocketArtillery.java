package io.github.duckysmacky.combatdrones.item;

import io.github.duckysmacky.combatdrones.ModSounds;
import io.github.duckysmacky.combatdrones.client.Tooltips;
import io.github.duckysmacky.combatdrones.config.ModConfig;
import io.github.duckysmacky.combatdrones.entity.EntityRocketArtillery;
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

/** Places an MLRS Launcher on top of the clicked block, with the rockets and damage the item carries; the placer owns it. */
public class ItemRocketArtillery extends ItemWithTooltip {
    private static final String TAG_ROCKETS = "Rockets";

    public ItemRocketArtillery() {
        setMaxStackSize(1);
    }

    public static int getRockets(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag == null ? 0 : Math.min(ModConfig.artilleryTubes, tag.getInteger(TAG_ROCKETS));
    }

    public static ItemStack withRockets(ItemStack stack, int rockets) {
        if (!stack.hasTagCompound()) {
            stack.setTagCompound(new NBTTagCompound());
        }
        stack.getTagCompound().setInteger(TAG_ROCKETS, rockets);
        return stack;
    }

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (facing != EnumFacing.UP) {
            return EnumActionResult.FAIL;
        }
        if (!world.isRemote) {
            ItemStack stack = player.getHeldItem(hand);
            world.spawnEntity(new EntityRocketArtillery(world, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, player.rotationYaw, player.getUniqueID(),
                    getRockets(stack), ItemDrone.getHealth(stack)));
            world.playSound(null, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, ModSounds.RAMP_PLACE, SoundCategory.PLAYERS, 1.0F, 0.8F);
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
        tooltip.add(TextFormatting.AQUA + I18n.format("tooltip.combat_drones.rocket_artillery.rockets", getRockets(stack), ModConfig.artilleryTubes));
        float health = ItemDrone.getHealth(stack);
        if (health < 1) {
            tooltip.add(TextFormatting.RED + I18n.format("tooltip.combat_drones.drone.damaged", Math.round(health * 100)));
        }
        Tooltips.addDetails(getTranslationKey(), tooltip);
    }
}
