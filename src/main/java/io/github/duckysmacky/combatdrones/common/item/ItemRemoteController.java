package io.github.duckysmacky.combatdrones.common.item;

import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityHandFlownDrone;
import io.github.duckysmacky.combatdrones.common.registry.ModItems;
import io.github.duckysmacky.combatdrones.common.registry.ModSounds;
import io.github.duckysmacky.combatdrones.common.util.Feedback;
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
import java.util.function.Supplier;

public class ItemRemoteController extends Item {
    public static final int SLOTS = 10;
    private static final String SELECTED = "SelectedSlot";
    private static final String TAG_LINK = "LinkedDrone";
    public static final String TAG_NAME = "LinkedDroneName";
    private static final String TAG_AIRCRAFT = "LinkedAircraft";

    public ItemRemoteController() {
        setMaxStackSize(1);
    }

    public static boolean advanced(ItemStack stack) {
        return stack.getItem() == ModItems.advancedRemoteController;
    }

    public static int selected(ItemStack stack) {
        int slot = advanced(stack) && stack.hasTagCompound() ? stack.getTagCompound().getInteger(SELECTED) : 0;
        return slot >= 1 && slot <= SLOTS ? slot : 1;
    }

    @Nullable
    public static NBTTagCompound slotTag(ItemStack stack, int slot) {
        NBTTagCompound root = stack.getTagCompound();
        if (root == null || slot < 1 || slot > (advanced(stack) ? SLOTS : 1)) {
            return null;
        }
        NBTTagCompound tag = advanced(stack) ? root.getCompoundTag("Slot" + slot) : root;
        return tag.hasUniqueId(TAG_LINK) ? tag : null;
    }

    @Nullable
    public static UUID getLink(ItemStack stack) {
        NBTTagCompound tag = slotTag(stack, selected(stack));
        return tag == null ? null : tag.getUniqueId(TAG_LINK);
    }

    public static boolean hasLink(ItemStack stack) {
        if (stack.getItem() != ModItems.remoteController && !advanced(stack)) {
            return false;
        }
        int limit = advanced(stack) ? SLOTS : 1;
        for (int slot = 1; slot <= limit; slot++) {
            if (slotTag(stack, slot) != null) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    public static EnumHand linkedHand(ItemStack main, ItemStack off) {
        if (hasLink(main)) {
            return EnumHand.MAIN_HAND;
        }
        return hasLink(off) ? EnumHand.OFF_HAND : null;
    }

    public static boolean select(ItemStack stack, int slot) {
        if (!advanced(stack) || slotTag(stack, slot) == null) {
            return false;
        }
        stack.getTagCompound().setInteger(SELECTED, slot);
        return true;
    }

    private static int nextSlot(int first, int offset) {
        return (first - 1 + offset) % SLOTS + 1;
    }

    @Nullable
    public static String tryConnect(ItemStack stack, int first, boolean fallback, Supplier<String> connect) {
        int previous = selected(stack);
        String problem = fallback ? "message.combat_drones.need_remote" : "message.combat_drones.remote.empty";
        if (first < 1 || first > SLOTS) {
            return problem;
        }

        // Entry checks read the selected link. Keep it only after a successful connection.
        for (int offset = 0; offset < (fallback ? SLOTS : 1); offset++) {
            if (!select(stack, nextSlot(first, offset))) {
                continue;
            }
            String failure = connect.get();
            if (failure == null) {
                return null;
            }
            if (offset == 0) {
                problem = failure;
            }
        }
        if (selected(stack) != previous) {
            select(stack, previous);
        }
        return problem;
    }

    private static int find(ItemStack stack, UUID id) {
        for (int slot = 1; slot <= SLOTS; slot++) {
            NBTTagCompound tag = slotTag(stack, slot);
            if (tag != null && id.equals(tag.getUniqueId(TAG_LINK))) {
                return slot;
            }
        }
        return 0;
    }

    public static int link(ItemStack stack, UUID id, String nameKey, boolean aircraft) {
        return link(stack, id, nameKey, aircraft, false);
    }

    /** Returns the slot used, or 0 when all are taken and {@code replace} doesn't allow overwriting the selected one. */
    public static int link(ItemStack stack, UUID id, String nameKey, boolean aircraft, boolean replace) {
        NBTTagCompound root = stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound();
        NBTTagCompound tag = root;
        int slot = 1;
        if (advanced(stack)) {
            int existing = find(stack, id);
            if (select(stack, existing)) {
                return existing;
            }
            while (slot <= SLOTS && slotTag(stack, slot) != null) {
                slot++;
            }
            if (slot > SLOTS) {
                if (!replace) {
                    return 0;
                }
                slot = selected(stack);
            }
            tag = new NBTTagCompound();
            root.setTag("Slot" + slot, tag);
            root.setInteger(SELECTED, slot);
        }
        tag.setUniqueId(TAG_LINK, id);
        tag.setString(TAG_NAME, nameKey);
        tag.setBoolean(TAG_AIRCRAFT, aircraft);
        stack.setTagCompound(root);
        return slot;
    }

    /** Selects the next occupied slot after {@code slot}, wrapping around. */
    public static boolean selectNext(ItemStack stack, int slot) {
        for (int offset = 1; offset < SLOTS; offset++) {
            if (select(stack, nextSlot(slot, offset))) {
                return true;
            }
        }
        return false;
    }

    public static boolean remove(ItemStack stack, int slot) {
        if (!advanced(stack) || slotTag(stack, slot) == null) {
            return false;
        }
        NBTTagCompound root = stack.getTagCompound();
        root.removeTag("Slot" + slot);
        if (slot == selected(stack)) {
            root.removeTag(SELECTED);
            selectNext(stack, slot);
        }
        return true;
    }

    public static boolean interact(EntityPlayer player, ItemStack stack, Entity target, UUID id, String name, boolean aircraft) {
        boolean sneaking = advanced(stack) && player.isSneaking();
        int existing = sneaking ? find(stack, id) : 0;
        boolean unlink = existing != 0;
        int slot = unlink ? existing : link(stack, id, name, aircraft, sneaking);
        if (slot == 0) {
            Feedback.deny(player);
            player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.remote.full", selected(stack)), true);
            return false;
        }
        if (unlink) {
            remove(stack, slot);
        }
        Feedback.done(target, ModSounds.DRONE_LINK, 1.0F);
        String key = !advanced(stack) ? "message.combat_drones.linked" : unlink
                ? "message.combat_drones.remote.removed" : "message.combat_drones.remote.selected";
        player.sendStatusMessage(new TextComponentTranslation(key, new TextComponentTranslation(name), slot), true);
        return !unlink;
    }

    @Nullable
    public static UUID heldLink(ItemStack stack, boolean aircraft) {
        if (stack.getItem() != ModItems.remoteController && !advanced(stack)) {
            return null;
        }
        NBTTagCompound tag = slotTag(stack, selected(stack));
        return tag != null && tag.getBoolean(TAG_AIRCRAFT) == aircraft ? tag.getUniqueId(TAG_LINK) : null;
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
        if (!player.isSneaking() && (advanced(stack) || heldLink(stack, true) != null)) {
            if (!world.isRemote) {
                RemoteSessions.connectHeld((EntityPlayerMP) player, stack, false);
            }
            return new ActionResult<>(EnumActionResult.SUCCESS, stack);
        }
        if (advanced(stack) && !world.isRemote && getLink(stack) != null && !holdsFiber(world, stack)) {
            if (!RemoteSessions.isRemote(player)) {
                selectNext(stack, selected(stack));
                player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.remote.selected",
                        new TextComponentTranslation(slotTag(stack, selected(stack)).getString(TAG_NAME)), selected(stack)), true);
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

    private static boolean holdsFiber(World world, ItemStack stack) {
        UUID id = heldLink(stack, false);
        Entity drone = id == null ? null : ((WorldServer) world).getEntityFromUuid(id);
        return drone instanceof EntityHandFlownDrone && ((EntityHandFlownDrone) drone).isFiberHeld();
    }
}
