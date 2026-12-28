package io.github.duckysmacky.combatdrones.common.item;

import io.github.duckysmacky.combatdrones.common.util.Feedback;
import io.github.duckysmacky.combatdrones.common.rules.Recharge;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;

/**
 * A hand-held gadget with a few charges that come back one at a time ({@link Recharge}). The count and when its
 * reload started live on the stack (a fresh stack is full); when the last charge is spent the vanilla cooldown sweep
 * covers the icon until the next one is back.
 */
public abstract class ItemCharged extends ItemWithTooltip {
    public static final String TAG_CHARGES = "Charges";
    public static final String TAG_SINCE = "Since";

    protected ItemCharged() {
        setMaxStackSize(1);
    }

    protected abstract int maxCharges();

    protected abstract int reloadTicks();

    public int getMaxCharges() { return maxCharges(); }

    public int getReloadTicks() { return reloadTicks(); }

    /** Server: uses a charge if one is ready; otherwise tells the player how long to wait. */
    protected boolean spendCharge(EntityPlayer player, ItemStack stack) {
        long now = player.world.getTotalWorldTime();
        NBTTagCompound tag = stack.getTagCompound();
        int stored = tag != null && tag.hasKey(TAG_CHARGES) ? tag.getInteger(TAG_CHARGES) : maxCharges();
        long since = tag != null ? tag.getLong(TAG_SINCE) : now;
        if (Recharge.available(stored, since, now, maxCharges(), reloadTicks()) <= 0) {
            long wait = Recharge.ticksToNext(stored, since, now, maxCharges(), reloadTicks());
            player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.gadget.recharging", (wait + 19) / 20), true);
            Feedback.deny(player);
            return false;
        }
        long[] spent = Recharge.spend(stored, since, now, maxCharges(), reloadTicks());
        if (tag == null) {
            tag = new NBTTagCompound();
            stack.setTagCompound(tag);
        }
        tag.setInteger(TAG_CHARGES, (int) spent[0]);
        tag.setLong(TAG_SINCE, spent[1]);
        if (spent[0] <= 0) {
            player.getCooldownTracker().setCooldown(this, (int) Recharge.ticksToNext((int) spent[0], spent[1], now, maxCharges(), reloadTicks()));
        }
        return true;
    }

    /** A stack whose reload started in the future (brought from another world) restarts it now. */
    @Override
    public void onUpdate(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
        NBTTagCompound tag = stack.getTagCompound();
        if (!world.isRemote && tag != null && tag.getLong(TAG_SINCE) > world.getTotalWorldTime()) {
            tag.setLong(TAG_SINCE, world.getTotalWorldTime());
        }
    }

}
