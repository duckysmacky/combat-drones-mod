package io.github.duckysmacky.combatdrones.common.entity.vehicle;


import io.github.duckysmacky.combatdrones.common.util.DamageEffects;
import io.github.duckysmacky.combatdrones.common.util.Feedback;
import io.github.duckysmacky.combatdrones.common.world.ChunkAnchor;
import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.config.ModConfig;
import io.github.duckysmacky.combatdrones.common.inventory.CargoHolder;
import io.github.duckysmacky.combatdrones.common.inventory.ContainerCargo;
import io.github.duckysmacky.combatdrones.common.physics.BombBallistics;
import io.github.duckysmacky.combatdrones.common.data.CargoCrate;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.data.VehicleTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.MoverType;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * What's left of a freighter: a burnt airframe standing on its nose, with the crates it carried still inside for anyone
 * to take. It's gone some time after the last crate is out, or once destroyed, which drops the crates as items.
 */
public class EntityPlaneWreck extends Entity implements CargoHolder, ChunkAnchor.Holder {
    private static final DataParameter<String> TYPE_ID = EntityDataManager.createKey(EntityPlaneWreck.class, DataSerializers.STRING);

    private List<CargoCrate> crates = new ArrayList<>();
    private int emptyTicks;
    private float health = (float) ModConfig.wreckHealth;
    /** Client: ticks left of the red flash of a hit. */
    public int hitFlashTicks;
    /** Keeps its chunk loaded while it falls: the plane's own ticket is gone. */
    private final ChunkAnchor anchor = new ChunkAnchor(this);

    public EntityPlaneWreck(World world) {
        super(world);
        isImmuneToFire = true;
        ignoreFrustumCheck = true; // the wings reach far out of the hitbox
    }

    EntityPlaneWreck(World world, VehicleType type, List<CargoCrate> crates, double x, double y, double z, float yaw) {
        this(world);
        dataManager.set(TYPE_ID, type.getId());
        this.crates = new ArrayList<>(crates);
        this.health = (float) type.getWreckHealth();
        fitHitbox();
        setPositionAndRotation(x, y, z, yaw, 0);
    }

    @Override
    protected void entityInit() {
        dataManager.register(TYPE_ID, "");
    }

    @Nullable
    public VehicleType getVehicleType() {
        return VehicleTypes.get(dataManager.get(TYPE_ID));
    }

    /** The airframe stands on its nose: narrower and taller than the plane in flight. */
    private void fitHitbox() {
        VehicleType type = getVehicleType();
        if (type != null && width != type.getHitboxWidth() * 0.7F) {
            setSize(type.getHitboxWidth() * 0.7F, type.getHitboxWidth() * 0.8F);
            setPosition(posX, posY, posZ);
        }
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        fitHitbox();

        // Integrated on both sides so the fall looks smooth between tracker updates
        motionY = (motionY - BombBallistics.GRAVITY) * BombBallistics.DRAG;
        move(MoverType.SELF, 0, motionY, 0);

        if (world.isRemote) {
            hitFlashTicks = Math.max(0, hitFlashTicks - 1);
            DamageEffects.smoulder(this);
            return;
        }
        if (onGround || isInWater()) {
            anchor.release();
        } else {
            anchor.hold(posX, posZ);
        }

        VehicleType type = getVehicleType();
        double despawnMinutes = type != null ? type.getWreckDespawnMinutes() : ModConfig.wreckDespawnMinutes;
        if (crates.isEmpty() && ++emptyTicks >= despawnMinutes * 60 * 20) {
            setDead();
            DamageEffects.wreck(this);
        }
    }

    @Override
    public void adoptChunkTicket(ForgeChunkManager.Ticket ticket) {
        anchor.adopt(ticket);
    }

    @Override
    public void setDead() {
        super.setDead();
        if (!world.isRemote) {
            anchor.release();
        }
    }

    @Override
    public boolean processInitialInteract(EntityPlayer player, EnumHand hand) {
        if (isDead || hand != EnumHand.MAIN_HAND) {
            return false;
        }
        if (world.isRemote) {
            player.swingArm(hand);
        } else if (crates.isEmpty()) {
            Feedback.deny(player);
        } else {
            playSound(SoundEvents.BLOCK_CHEST_OPEN, 1.0F, 0.6F);
            ContainerCargo.open(player, this);
        }
        return true;
    }

    @Override
    public List<CargoCrate> getCrates() {
        return isDead ? Collections.emptyList() : crates;
    }

    @Override
    public int getCrateCapacity() {
        return VehicleType.MAX_CRATES;
    }

    @Override
    public Access getCargoAccess() {
        return Access.UNLOAD;
    }

    @Override
    public CargoCrate takeCrate(int index) {
        return crates.remove(index);
    }

    @Override
    public void swapCrates(int first, int second) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ITextComponent getCargoTitle() {
        VehicleType type = getVehicleType();
        return type == null ? getDisplayName() : new TextComponentTranslation("gui.combat_drones.cargo.wreck",
                new TextComponentTranslation("item." + CombatDrones.MOD_ID + "." + type.getId() + ".name"));
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (isEntityInvulnerable(source) || isDead) {
            return false;
        }
        if (!world.isRemote) {
            health -= amount * (float) ModConfig.droneDamageTakenMultiplier;
            if (health > 0) {
                DamageEffects.hit(this);
            } else {
                setDead();
                DamageEffects.wreck(this);
                crates.forEach(crate -> entityDropItem(crate.toStack(), 0));
            }
        }
        return true;
    }

    @Override
    public void handleStatusUpdate(byte id) {
        if (id == DamageEffects.HIT_STATUS) {
            hitFlashTicks = DamageEffects.HIT_FLASH_TICKS;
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
    public boolean isPushedByWater() {
        return false;
    }

    @Override
    protected boolean canTriggerWalking() {
        return false;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean isInRangeToRenderDist(double distanceSq) {
        return distanceSq < 256 * 256;
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound compound) {
        compound.setString("Type", dataManager.get(TYPE_ID));
        compound.setInteger("EmptyTicks", emptyTicks);
        compound.setFloat("Health", health);
        CargoCrate.writeList(compound, crates);
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound compound) {
        dataManager.set(TYPE_ID, compound.getString("Type"));
        emptyTicks = compound.getInteger("EmptyTicks");
        if (compound.hasKey("Health")) {
            health = compound.getFloat("Health");
        }
        crates = CargoCrate.readList(compound);
        fitHitbox();
    }
}
