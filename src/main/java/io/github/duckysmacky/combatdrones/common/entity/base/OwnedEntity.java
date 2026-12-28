package io.github.duckysmacky.combatdrones.common.entity.base;

import io.github.duckysmacky.combatdrones.common.item.ItemVehicle;
import io.github.duckysmacky.combatdrones.common.util.DamageEffects;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Base for owned, damageable, repairable mod entities (stations and vehicles). */
public abstract class OwnedEntity extends Entity implements Repairable {
    protected static final String OWNER_TAG = "Owner";
    private static final String HEALTH_TAG = "Health";
    private static final DataParameter<Float> HEALTH = EntityDataManager.createKey(OwnedEntity.class, DataSerializers.FLOAT);

    @Nullable
    protected UUID owner;
    private double health = 1.0;

    public OwnedEntity(World world) {
        super(world);
    }

    public abstract double maxHealth();

    @Override
    protected void entityInit() {
        dataManager.register(HEALTH, 1.0F);
    }

    @Nullable
    public UUID getOwner() {
        return owner;
    }

    public boolean isOwnedBy(EntityPlayer player) {
        return player.getUniqueID().equals(owner);
    }

    /** Items released when this entity is destroyed or emptied. */
    protected List<ItemStack> takeContents() {
        return Collections.emptyList();
    }

    public final float getHealthFraction() {
        return dataManager.get(HEALTH);
    }

    protected final void setHealthFraction(double fraction) {
        health = clampHealth(fraction);
        dataManager.set(HEALTH, (float) health);
    }

    @Override
    public float repairableHealth() {
        return isDead ? -1 : getHealthFraction();
    }

    @Override
    public void repair(float fraction) {
        setHealthFraction(health + fraction);
    }

    public final void restoreHealth(ItemStack stack) {
        setHealthFraction(ItemVehicle.getHealth(stack));
    }

    /** Called server-side when health hits 0. Subclasses may override (e.g. cook-off blast instead of wreck). */
    protected void onDestroyed(DamageSource source) {
        List<ItemStack> contents = takeContents();
        setDead();
        for (ItemStack stack : contents) {
            entityDropItem(stack, 0.5F);
        }
        DamageEffects.wreck(this);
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
            onDestroyed(source);
        }
        return true;
    }

    public static double afterDamage(double health, float amount, double maxHealth) {
        double remaining = health - amount / maxHealth;
        // Item health is stored as a float, so an exact finishing hit can leave a rounding remainder.
        return remaining <= 1.0E-7 ? 0 : remaining;
    }

    public static double readHealth(NBTTagCompound compound) {
        return compound.hasKey(HEALTH_TAG, Constants.NBT.TAG_ANY_NUMERIC) ? clampHealth(compound.getDouble(HEALTH_TAG)) : 1.0;
    }

    private static double clampHealth(double health) {
        return Double.isFinite(health) ? Math.max(0, Math.min(1, health)) : 1.0;
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound compound) {
        if (owner != null) {
            compound.setUniqueId(OWNER_TAG, owner);
        }
        compound.setDouble(HEALTH_TAG, health);
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound compound) {
        owner = compound.hasUniqueId(OWNER_TAG) ? compound.getUniqueId(OWNER_TAG) : null;
        setHealthFraction(readHealth(compound));
    }
}
