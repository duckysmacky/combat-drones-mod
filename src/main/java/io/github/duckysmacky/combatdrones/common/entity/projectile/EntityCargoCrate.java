package io.github.duckysmacky.combatdrones.common.entity.projectile;


import io.github.duckysmacky.combatdrones.common.entity.base.EntityDamageablePlaceable;
import io.github.duckysmacky.combatdrones.common.util.DamageEffects;
import io.github.duckysmacky.combatdrones.common.util.Feedback;
import io.github.duckysmacky.combatdrones.common.world.ChunkAnchor;
import io.github.duckysmacky.combatdrones.common.registry.ModItems;
import io.github.duckysmacky.combatdrones.common.config.ModConfig;
import io.github.duckysmacky.combatdrones.common.inventory.CargoHolder;
import io.github.duckysmacky.combatdrones.common.inventory.ContainerCargo;
import io.github.duckysmacky.combatdrones.common.physics.BombBallistics;
import io.github.duckysmacky.combatdrones.common.data.CargoCrate;
import net.minecraft.entity.MoverType;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A cargo crate standing in the world: a chest anyone can open, or pick up with everything in it (sneaking, empty hand).
 * It falls when nothing holds it up, on a parachute when a plane dropped it. Destroyed, it spills what it held.
 */
public class EntityCargoCrate extends EntityDamageablePlaceable implements CargoHolder, ChunkAnchor.Holder {
    public static final float SIZE = 1.5F;
    private static final double GRAVITY = 0.04;
    private static final double DRAG = 0.98;
    /** Client: ticks a position update is spread over. */
    private static final int LERP_STEPS = 3;
    /** Coming down on its parachute. */
    private static final DataParameter<Boolean> PARACHUTE = EntityDataManager.createKey(EntityCargoCrate.class, DataSerializers.BOOLEAN);

    private List<CargoCrate> crates = Collections.singletonList(new CargoCrate());
    /** Keeps its chunk loaded on the way down: the plane that dropped it flies on, often with no player near. */
    private final ChunkAnchor anchor = new ChunkAnchor(this);

    private int lerpSteps;
    private double lerpX;
    private double lerpY;
    private double lerpZ;
    /** Client: {@code ticksExisted} when it was last handled, for the settle animation. */
    public int handledAt = -100;

    public EntityCargoCrate(World world) {
        super(world);
        setSize(SIZE, SIZE);
    }

    public EntityCargoCrate(World world, CargoCrate crate, double x, double y, double z, float yaw) {
        this(world);
        setPositionAndRotation(x, y, z, yaw, 0);
        fill(crate);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(PARACHUTE, false);
    }

    /** Server: just dropped, moving with the plane, parachute open. */
    public void parachute(double velocityX, double velocityY, double velocityZ) {
        motionX = velocityX;
        motionY = velocityY;
        motionZ = velocityZ;
        dataManager.set(PARACHUTE, true);
    }

    public boolean isParachuting() {
        return dataManager.get(PARACHUTE);
    }

    private void fill(CargoCrate crate) {
        ItemStack stack = crate.toStack();
        crates = Collections.singletonList(crate);
        restoreHealth(stack);
        if (stack.hasDisplayName()) {
            setCustomNameTag(stack.getDisplayName());
        }
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (world.isRemote) {
            DamageEffects.damageSmoke(this, getSyncedHealthFraction());
            glide();
            return;
        }
        if (isParachuting()) {
            driftDown();
            return;
        }
        motionY = (motionY - GRAVITY) * DRAG;
        move(MoverType.SELF, 0, motionY, 0);
    }

    private void driftDown() {
        motionY -= BombBallistics.GRAVITY;
        move(MoverType.SELF, motionX, motionY, motionZ);
        motionX *= BombBallistics.CHUTE_DRAG_ALONG;
        motionY *= BombBallistics.CHUTE_DRAG_DOWN;
        motionZ *= BombBallistics.CHUTE_DRAG_ALONG;
        if (onGround || isInWater()) {
            motionX = 0;
            motionY = 0;
            motionZ = 0;
            dataManager.set(PARACHUTE, false);
            anchor.release();
            Feedback.done(this, SoundEvents.BLOCK_WOOD_PLACE, 0.6F);
        } else {
            anchor.hold(posX + motionX * 20, posZ + motionZ * 20);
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

    private void glide() {
        if (lerpSteps > 0) {
            setPosition(posX + (lerpX - posX) / lerpSteps, posY + (lerpY - posY) / lerpSteps, posZ + (lerpZ - posZ) / lerpSteps);
            lerpSteps--;
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void setPositionAndRotationDirect(double x, double y, double z, float yaw, float pitch, int increments, boolean teleport) {
        lerpX = x;
        lerpY = y;
        lerpZ = z;
        lerpSteps = LERP_STEPS;
        setRotation(yaw, pitch);
    }

    @Override
    public boolean processInitialInteract(EntityPlayer player, EnumHand hand) {
        ItemStack held = player.getHeldItem(hand);
        if (isDead || hand != EnumHand.MAIN_HAND || held.getItem() == ModItems.repairTool) {
            return false;
        }
        if (world.isRemote) {
            player.swingArm(hand);
        } else if (player.isSneaking() && held.isEmpty()) {
            pickUp(player, crates.get(0).toStack(), 0.9F);
        } else {
            Feedback.done(this, SoundEvents.BLOCK_CHEST_OPEN, 0.9F);
            ContainerCargo.open(player, this);
        }
        return true;
    }

    @Override
    protected List<ItemStack> takeContents() {
        List<ItemStack> contents = new ArrayList<>(crates.get(0).getItems());
        crates.get(0).getItems().clear();
        return contents;
    }

    @Override
    public List<CargoCrate> getCrates() {
        return isDead ? Collections.emptyList() : crates;
    }

    @Override
    public int getCrateCapacity() {
        return 1;
    }

    @Override
    public Access getCargoAccess() {
        return Access.ITEMS;
    }

    @Override
    public CargoCrate takeCrate(int index) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void swapCrates(int first, int second) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ITextComponent getCargoTitle() {
        return hasCustomName() ? getDisplayName() : new TextComponentTranslation("item.combat_drones.cargo_crate.name");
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
    public double maxHealth() {
        return ModConfig.crateHealth;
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

    /** The canopy too. */
    @Override
    @SideOnly(Side.CLIENT)
    public AxisAlignedBB getRenderBoundingBox() {
        return isParachuting() ? getEntityBoundingBox().grow(2.5, 0, 2.5).expand(0, 4.5, 0) : getEntityBoundingBox();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean isInRangeToRenderDist(double distanceSq) {
        return distanceSq < 160 * 160;
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound compound) {
        super.writeEntityToNBT(compound);
        compound.setTag("Crate", crates.get(0).write());
        compound.setBoolean("Parachute", isParachuting());
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound compound) {
        fill(CargoCrate.read(compound.getCompoundTag("Crate")));
        super.readEntityFromNBT(compound);
        dataManager.set(PARACHUTE, compound.getBoolean("Parachute"));
    }
}
