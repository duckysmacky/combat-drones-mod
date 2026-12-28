package io.github.duckysmacky.combatdrones.common.entity.base;

import io.github.duckysmacky.combatdrones.common.item.ItemVehicle;
import io.github.duckysmacky.combatdrones.common.registry.ModSounds;
import io.github.duckysmacky.combatdrones.common.util.DamageEffects;
import io.github.duckysmacky.combatdrones.common.util.Feedback;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.ItemHandlerHelper;

/** Base for placeable, immovable world entities with interaction feedback and pickup preserving health. */
public abstract class StationEntity extends OwnedEntity {
    /** Client: {@code ticksExisted} when it was last interacted with, for the settle animation. */
    public int handledAt = -100;

    public StationEntity(World world) {
        super(world);
    }

    protected final void pickUp(EntityPlayer player, ItemStack stack, float pitch) {
        setDead();
        ItemHandlerHelper.giveItemToPlayer(player, ItemVehicle.withHealth(stack, getHealthFraction()));
        world.playSound(null, posX, posY, posZ, ModSounds.UNIT_REMOVE, SoundCategory.PLAYERS, 1.0F, pitch);
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (world.isRemote) {
            DamageEffects.damageSmoke(this, getHealthFraction());
        }
    }

    @Override
    public void handleStatusUpdate(byte id) {
        if (id == Feedback.HANDLED_STATUS) {
            handledAt = ticksExisted;
            Feedback.handled(this);
        } else {
            super.handleStatusUpdate(id);
        }
    }

    @Override
    public boolean canBeCollidedWith() {
        return !isDead;
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean isInRangeToRenderDist(double distanceSq) {
        return distanceSq < 160 * 160;
    }

    protected static void refuse(EntityPlayer player, String key, Object... args) {
        status(player, key, args);
        Feedback.deny(player);
    }

    protected static void status(EntityPlayer player, String key, Object... args) {
        player.sendStatusMessage(new TextComponentTranslation(key, args), true);
    }
}
