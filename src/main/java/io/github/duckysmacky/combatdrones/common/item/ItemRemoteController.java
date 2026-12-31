package io.github.duckysmacky.combatdrones.common.item;

import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityHandFlownDrone;
import io.github.duckysmacky.combatdrones.common.registry.ModItems;
import io.github.duckysmacky.combatdrones.server.system.RemoteSessions;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import javax.annotation.Nullable;
import java.util.UUID;

public class ItemRemoteController extends Item {
    private static final String TAG_LINK = "LinkedDrone";
    public static final String TAG_NAME = "LinkedDroneName";
    private static final String TAG_AIRCRAFT = "LinkedAircraft";

    public ItemRemoteController() {
        setMaxStackSize(1);
    }

    @Nullable
    public static UUID getLink(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag != null && tag.hasUniqueId(TAG_LINK) ? tag.getUniqueId(TAG_LINK) : null;
    }

    public static void link(ItemStack stack, UUID id, String nameKey, boolean aircraft) {
        NBTTagCompound tag = stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound();
        tag.setUniqueId(TAG_LINK, id);
        tag.setString(TAG_NAME, nameKey);
        tag.setBoolean(TAG_AIRCRAFT, aircraft);
        stack.setTagCompound(tag);
    }

    @Nullable
    public static UUID heldLink(ItemStack stack, boolean aircraft) {
        if (stack.getItem() != ModItems.remoteController || !stack.hasTagCompound()
                || stack.getTagCompound().getBoolean(TAG_AIRCRAFT) != aircraft) {
            return null;
        }
        return getLink(stack);
    }

    @Nullable
    public static String equipmentProblem(ItemStack main, ItemStack off, ItemStack head, @Nullable UUID id, boolean aircraft) {
        if (head.getItem() != ModItems.fpvGoggles) {
            return "message.combat_drones.need_goggles";
        }
        if (id == null || !id.equals(heldLink(main, aircraft)) && !id.equals(heldLink(off, aircraft))) {
            return "message.combat_drones.need_remote";
        }
        return null;
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        UUID linked = heldLink(stack, true);
        if (linked != null && !player.isSneaking()) {
            if (!world.isRemote) {
                String problem = RemoteSessions.startLinked((EntityPlayerMP) player, linked);
                if (problem != null) {
                    player.sendStatusMessage(new TextComponentTranslation(problem), true);
                }
            }
            return new ActionResult<>(EnumActionResult.SUCCESS, stack);
        }
        if (!world.isRemote && getLink(stack) == null) {
            player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.need_remote"), true);
        }
        UUID droneId = heldLink(stack, false);
        if (world.isRemote || !player.isSneaking() || droneId == null) {
            return new ActionResult<>(EnumActionResult.PASS, stack);
        }
        Entity drone = ((WorldServer) world).getEntityFromUuid(droneId);
        String message = drone instanceof EntityHandFlownDrone ? ((EntityHandFlownDrone) drone).letGoOfFiber(player) : null;
        if (message == null) {
            return new ActionResult<>(EnumActionResult.PASS, stack);
        }
        player.sendStatusMessage(new TextComponentTranslation(message), true);
        return new ActionResult<>(EnumActionResult.SUCCESS, stack);
    }
}
