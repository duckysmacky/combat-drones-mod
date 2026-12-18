package io.github.duckysmacky.combatdrones.item;

import io.github.duckysmacky.combatdrones.client.DroneKeys;
import io.github.duckysmacky.combatdrones.client.Tooltips;
import net.minecraft.client.resources.I18n;
import io.github.duckysmacky.combatdrones.entity.EntityHandFlownDrone;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/** FPV Remote: remembers which drone it's bound to. Linking itself happens on the drone entity. */
public class ItemRemote extends Item {
    private static final String TAG_DRONE = "LinkedDrone";
    private static final String TAG_DRONE_NAME = "LinkedDroneName";

    public ItemRemote() {
        setMaxStackSize(1);
    }

    @Nullable
    public static UUID getLinkedDrone(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag != null && tag.hasUniqueId(TAG_DRONE) ? tag.getUniqueId(TAG_DRONE) : null;
    }

    public static void link(ItemStack stack, UUID droneId, String droneTranslationKey) {
        NBTTagCompound tag = stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound();
        tag.setUniqueId(TAG_DRONE, droneId);
        tag.setString(TAG_DRONE_NAME, droneTranslationKey);
        stack.setTagCompound(tag);
    }

    /** Shift + right-click in the air: let go of a fiber-optic drone's fiber where you stand. */
    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        UUID linked = getLinkedDrone(stack);
        if (world.isRemote || !player.isSneaking() || linked == null) {
            return new ActionResult<>(EnumActionResult.PASS, stack);
        }
        Entity drone = ((WorldServer) world).getEntityFromUuid(linked);
        String message = drone instanceof EntityHandFlownDrone ? ((EntityHandFlownDrone) drone).letGoOfFiber(player) : null;
        if (message == null) {
            return new ActionResult<>(EnumActionResult.PASS, stack);
        }
        player.sendStatusMessage(new TextComponentTranslation(message), true);
        return new ActionResult<>(EnumActionResult.SUCCESS, stack);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        Tooltips.addSummary(getTranslationKey(), tooltip);
        NBTTagCompound tag = stack.getTagCompound();
        if (getLinkedDrone(stack) != null && tag != null) {
            tooltip.add(TextFormatting.GREEN + I18n.format("item.combat_drones.fpv_remote.linked", I18n.format(tag.getString(TAG_DRONE_NAME))));
        } else {
            tooltip.add(TextFormatting.GRAY + I18n.format("item.combat_drones.fpv_remote.not_linked"));
        }
        Tooltips.addDetails(getTranslationKey(), tooltip, Tooltips.keyName(DroneKeys.TOGGLE_FPV));
    }
}
