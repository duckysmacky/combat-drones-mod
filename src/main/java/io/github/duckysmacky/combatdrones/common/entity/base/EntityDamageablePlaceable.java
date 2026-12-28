package io.github.duckysmacky.combatdrones.common.entity.base;


import io.github.duckysmacky.combatdrones.common.util.DamageEffects;
import io.github.duckysmacky.combatdrones.common.registry.ModSounds;
import io.github.duckysmacky.combatdrones.common.item.ItemVehicle;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.DamageSource;
import net.minecraft.util.SoundCategory;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.items.ItemHandlerHelper;

import java.util.Collections;
import java.util.List;

public abstract class EntityDamageablePlaceable extends Entity implements Repairable {
    private static final String HEALTH_TAG = "Health";
    private static final DataParameter<Float> HEALTH = EntityDataManager.createKey(EntityDamageablePlaceable.class, DataSerializers.FLOAT);
    private double health = 1;

    public EntityDamageablePlaceable(World world) {
        super(world);
    }

    public abstract double maxHealth();

    @Override
    protected void entityInit() {
        dataManager.register(HEALTH, 1.0F);
    }

    /** Empties it: what it held, as items. */
    protected List<ItemStack> takeContents() {
        return Collections.emptyList();
    }

    protected final float getSyncedHealthFraction() {
        return dataManager.get(HEALTH);
    }

    private void setHealthFraction(double fraction) {
        health = clampHealth(fraction);
        dataManager.set(HEALTH, (float) health);
    }

    @Override
    public float repairableHealth() {
        return isDead ? -1 : getSyncedHealthFraction();
    }

    @Override
    public void repair(float fraction) {
        setHealthFraction(health + fraction);
    }

    public final void restoreHealth(ItemStack stack) {
        setHealthFraction(ItemVehicle.getHealth(stack));
    }

    protected final void pickUp(EntityPlayer player, ItemStack stack, float pitch) {
        setDead();
        ItemHandlerHelper.giveItemToPlayer(player, ItemVehicle.withHealth(stack, (float) health));
        world.playSound(null, posX, posY, posZ, ModSounds.UNIT_REMOVE, SoundCategory.PLAYERS, 1.0F, pitch);
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (isDead || isEntityInvulnerable(source) || !Float.isFinite(amount) || amount <= 0) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }

        setHealthFraction(afterDamage(health, amount, maxHealth()));
        if (health > 0) {
            DamageEffects.hit(this);
        } else {
            List<ItemStack> contents = takeContents();
            setDead();
            for (ItemStack stack : contents) {
                entityDropItem(stack, 0.5F);
            }
            DamageEffects.wreck(this);
        }
        return true;
    }

    static double afterDamage(double health, float amount, double maxHealth) {
        double remaining = health - amount / maxHealth;
        // Item health is stored as a float, so an exact finishing hit can leave a rounding remainder.
        return remaining <= 1.0E-7 ? 0 : remaining;
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound compound) {
        compound.setDouble(HEALTH_TAG, health);
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound compound) {
        setHealthFraction(readHealth(compound));
    }

    static double readHealth(NBTTagCompound compound) {
        return compound.hasKey(HEALTH_TAG, Constants.NBT.TAG_ANY_NUMERIC) ? clampHealth(compound.getDouble(HEALTH_TAG)) : 1;
    }

    private static double clampHealth(double health) {
        return Double.isFinite(health) ? Math.max(0, Math.min(1, health)) : 1;
    }
}
