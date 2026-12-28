package io.github.duckysmacky.combatdrones.common.entity.station;


import io.github.duckysmacky.combatdrones.common.entity.base.Repairable;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityFlare;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityProjectile;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityHandFlownDrone;
import io.github.duckysmacky.combatdrones.common.util.AmmoLoading;
import io.github.duckysmacky.combatdrones.common.util.DamageEffects;
import io.github.duckysmacky.combatdrones.common.util.Feedback;
import io.github.duckysmacky.combatdrones.common.util.VehicleExplosion;
import io.github.duckysmacky.combatdrones.server.system.Emp;
import io.github.duckysmacky.combatdrones.server.system.ReconIntel;
import io.github.duckysmacky.combatdrones.server.system.StingerServer;
import io.github.duckysmacky.combatdrones.common.registry.ModItems;
import io.github.duckysmacky.combatdrones.common.registry.ModSounds;
import io.github.duckysmacky.combatdrones.common.config.ModConfig;
import io.github.duckysmacky.combatdrones.common.item.ItemVehicle;
import io.github.duckysmacky.combatdrones.common.item.ItemSamLauncher;
import io.github.duckysmacky.combatdrones.common.network.toclient.EffectPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.LockWarningPacket;
import io.github.duckysmacky.combatdrones.common.network.ModNetwork;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.ItemHandlerHelper;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * SAM Launcher: a placed launcher whose radar picks up flying vehicles in range and in sight, slews onto the nearest
 * one not already engaged, holds it for lockSeconds and fires a homing Interceptor Missile ({@link EntityProjectile}).
 * Never targets players. Ground clutter hides anything flying lower than minAltitude above the ground under it, so
 * terrain-hugging is the counter. The placer owns it, for {@code [sam] spares}.
 *
 * <p>Right-click with an Interceptor Missile loads one; sneak + right-click picks it up (the load stays on the item).
 * Anything can hurt it; at 0 HP it's wrecked with a small blast. The Repair Tool patches it up, and its damage stays
 * on the item when picked up. An EMP field blinds its radar for a while.
 */
public class EntitySamLauncher extends Entity implements Repairable {
    public static final int IDLE = 0;
    public static final int TRACKING = 1;
    public static final int LOCKED = 2;

    private static final int SCAN_INTERVAL_TICKS = 5;
    private static final int WARNING_INTERVAL_TICKS = 5;
    private static final double AIM_TOLERANCE_DEGREES = 4;
    private static final double RADAR_HEIGHT = 1.9;
    private static final double POD_HEIGHT = 1.2;
    private static final float MIN_ELEVATION = -5;
    private static final float MAX_ELEVATION = 85;
    /** How long a target's "locked" warning stays up without news, seconds. */
    private static final float LOCKED_WARNING_SECONDS = 1.0F;

    private static final DataParameter<Float> TURRET_YAW = EntityDataManager.createKey(EntitySamLauncher.class, DataSerializers.FLOAT);
    private static final DataParameter<Float> ELEVATION = EntityDataManager.createKey(EntitySamLauncher.class, DataSerializers.FLOAT);
    private static final DataParameter<Integer> MISSILES = EntityDataManager.createKey(EntitySamLauncher.class, DataSerializers.VARINT);
    private static final DataParameter<Integer> STATE = EntityDataManager.createKey(EntitySamLauncher.class, DataSerializers.VARINT);
    private static final DataParameter<Boolean> EMPED = EntityDataManager.createKey(EntitySamLauncher.class, DataSerializers.BOOLEAN);
    /** Share of {@code [sam] health} left; synced so clients know when the Repair Tool is working on it. */
    private static final DataParameter<Float> HEALTH = EntityDataManager.createKey(EntitySamLauncher.class, DataSerializers.FLOAT);

    @Nullable
    private UUID owner;
    @Nullable
    private Entity target;
    private int lockTicks;
    private int cooldown;
    private int empTicks;
    private final List<EntityProjectile> inFlight = new ArrayList<>();
    @Nullable
    private EntityPlayerMP warned;
    private boolean warnedLocked;
    private int warnedVehicle = -1;

    /** Client: {@code ticksExisted} when it was last handled, for the settle animation. */
    public int handledAt = -100;
    /** Client: turret yaw and elevation this tick and last, for smooth drawing. */
    public float shownYaw;
    public float prevShownYaw;
    public float shownElevation;
    public float prevShownElevation;

    public EntitySamLauncher(World world) {
        super(world);
        setSize(1.6F, 2.0F);
    }

    public EntitySamLauncher(World world, double x, double y, double z, float yaw, UUID owner, int missiles, float health) {
        this(world);
        setPositionAndRotation(x, y, z, yaw, 0);
        this.owner = owner;
        dataManager.set(TURRET_YAW, yaw);
        dataManager.set(MISSILES, missiles);
        setHealth(health);
    }

    @Override
    protected void entityInit() {
        dataManager.register(TURRET_YAW, 0.0F);
        dataManager.register(ELEVATION, 0.0F);
        dataManager.register(MISSILES, 0);
        dataManager.register(STATE, IDLE);
        dataManager.register(EMPED, false);
        dataManager.register(HEALTH, 1.0F);
    }

    @Nullable
    public UUID getOwner() {
        return owner;
    }

    public int getMissiles() {
        return dataManager.get(MISSILES);
    }

    public int getState() {
        return dataManager.get(STATE);
    }

    public float getHealth() {
        return dataManager.get(HEALTH);
    }

    private void setHealth(float fraction) {
        dataManager.set(HEALTH, Math.max(0, Math.min(1, fraction)));
    }

    @Override
    public float repairableHealth() {
        return isDead ? -1 : getHealth();
    }

    @Override
    public void repair(float fraction) {
        setHealth(getHealth() + fraction);
    }

    public boolean isEmpDisabled() {
        return dataManager.get(EMPED);
    }

    /** Server: an EMP field touched it: the radar is dark for {@code ticks}, whatever it was tracking is dropped. */
    public void empDisable(int ticks) {
        empTicks = Math.max(empTicks, ticks);
        dataManager.set(EMPED, true);
        drop(true);
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (world.isRemote) {
            prevShownYaw = shownYaw;
            prevShownElevation = shownElevation;
            if (ticksExisted <= 1) {
                prevShownYaw = shownYaw = dataManager.get(TURRET_YAW);
            } else {
                shownYaw += MathHelper.wrapDegrees(dataManager.get(TURRET_YAW) - shownYaw);
            }
            shownElevation = dataManager.get(ELEVATION);
            DamageEffects.damageSmoke(this, getHealth());
            if (isEmpDisabled() && rand.nextInt(3) == 0) {
                Emp.crackle(this);
            }
            return;
        }
        inFlight.removeIf(missile -> missile.isDead);
        if (cooldown > 0) {
            cooldown--;
        }
        if (empTicks > 0) {
            if (--empTicks == 0) {
                dataManager.set(EMPED, false);
            }
            return;
        }
        if (target != null && !trackable(target)) {
            drop(true);
        }
        if (target == null && getMissiles() > 0 && ticksExisted % SCAN_INTERVAL_TICKS == 0) {
            target = scan();
            lockTicks = 0;
        }
        if (target == null) {
            dataManager.set(STATE, IDLE);
            return;
        }
        if (slewTo(target)) {
            lockTicks++;
        }
        int lockNeeded = (int) Math.round(ModConfig.samLockSeconds * 20);
        boolean locked = lockTicks >= lockNeeded;
        dataManager.set(STATE, locked ? LOCKED : TRACKING);
        warn(target, locked, lockNeeded == 0 ? 1 : Math.max(0.01F, (float) lockTicks / lockNeeded));
        if (locked && cooldown == 0 && getMissiles() > 0) {
            fire(target);
        }
    }

    /** A flying vehicle the radar sees and the launcher may engage. */
    private boolean trackable(Entity entity) {
        if (!entity.isEntityAlive() || entity.world != world || !Emp.isVehicle(entity) || entity.onGround || isGoingDown(entity)
                || EntityAircraft.hasRadarStealth(entity) || Emp.spared(owner, Emp.ownerOf(entity), ModConfig.samSpares)) {
            return false;
        }
        double distanceSq = entity.getDistanceSq(posX, posY + RADAR_HEIGHT, posZ);
        if (distanceSq > ModConfig.samRadarRange * ModConfig.samRadarRange || distanceSq < ModConfig.samMinRange * ModConfig.samMinRange) {
            return false;
        }
        if (entity.posY - world.getHeight(new BlockPos(entity)).getY() < ModConfig.samMinAltitude) {
            return false;
        }
        if (ModConfig.flareBreakLock && EntityFlare.hasNearbyFlare(world, entity, ModConfig.flareDecoyRadius)) {
            return false;
        }
        return ReconIntel.hasLineOfSight(world, new Vec3d(posX, posY + RADAR_HEIGHT, posZ), entity);
    }

    private static boolean isGoingDown(Entity entity) {
        return entity instanceof EntityAircraft ? ((EntityAircraft) entity).isShotDown()
                : entity instanceof EntityHandFlownDrone && ((EntityHandFlownDrone) entity).isShotDown();
    }

    /** Something one of this launcher's missiles is already after. */
    private boolean engaged(Entity entity) {
        for (EntityProjectile missile : inFlight) {
            if (missile.getTarget() == entity) {
                return true;
            }
        }
        return false;
    }

    /** The nearest trackable vehicle not already engaged, or null. */
    @Nullable
    private Entity scan() {
        Entity best = null;
        double bestSq = Double.MAX_VALUE;
        AxisAlignedBB area = getEntityBoundingBox().grow(ModConfig.samRadarRange);
        for (Entity entity : world.getEntitiesWithinAABB(Entity.class, area, entity -> entity != null && trackable(entity) && !engaged(entity))) {
            double distanceSq = getDistanceSq(entity);
            if (distanceSq < bestSq) {
                best = entity;
                bestSq = distanceSq;
            }
        }
        return best;
    }

    /** Turns the launcher toward {@code target} by up to the slew rate. True once it points at it. */
    private boolean slewTo(Entity target) {
        double dx = target.posX - posX;
        double dy = target.posY + target.height / 2 - (posY + POD_HEIGHT);
        double dz = target.posZ - posZ;
        float wantYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float wantElevation = MathHelper.clamp((float) Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))), MIN_ELEVATION, MAX_ELEVATION);
        float slew = (float) ModConfig.samSlewDegreesPerTick;
        float yawError = MathHelper.wrapDegrees(wantYaw - dataManager.get(TURRET_YAW));
        float elevationError = wantElevation - dataManager.get(ELEVATION);
        float yawStep = MathHelper.clamp(yawError, -slew, slew);
        float elevationStep = MathHelper.clamp(elevationError, -slew, slew);
        dataManager.set(TURRET_YAW, MathHelper.wrapDegrees(dataManager.get(TURRET_YAW) + yawStep));
        dataManager.set(ELEVATION, dataManager.get(ELEVATION) + elevationStep);
        return Math.abs(yawError - yawStep) <= AIM_TOLERANCE_DEGREES && Math.abs(elevationError - elevationStep) <= AIM_TOLERANCE_DEGREES;
    }

    private void fire(Entity target) {
        double yaw = Math.toRadians(dataManager.get(TURRET_YAW));
        double elevation = Math.toRadians(dataManager.get(ELEVATION));
        Vec3d direction = new Vec3d(-Math.sin(yaw) * Math.cos(elevation), Math.sin(elevation), Math.cos(yaw) * Math.cos(elevation));
        Vec3d muzzle = new Vec3d(posX, posY + POD_HEIGHT, posZ).add(direction.scale(1.2));
        EntityProjectile missile = new EntityProjectile(world, this, owner, muzzle, direction.scale(ModConfig.samMissileSpeed), EntityProjectile.Kind.INTERCEPTOR,
                (float) ModConfig.samBlastPower, (float) ModConfig.samDamage)
                .home(target, ModConfig.samTurnDegreesPerTick, (int) Math.round(ModConfig.samFuelSeconds * 20));
        world.spawnEntity(missile);
        inFlight.add(missile);
        dataManager.set(MISSILES, getMissiles() - 1);
        cooldown = (int) Math.round(ModConfig.samSalvoSeconds * 20);
        world.playSound(null, muzzle.x, muzzle.y, muzzle.z, ModSounds.STINGER_FIRE, SoundCategory.NEUTRAL, 6.0F, 0.75F);
        EffectPacket.stingerLaunch(world, muzzle, direction);
        // The missile keeps the target warned from here on
        drop(false);
    }

    /** Lets go of the target; {@code clearWarning}: also takes its warning down. */
    private void drop(boolean clearWarning) {
        target = null;
        lockTicks = 0;
        dataManager.set(STATE, IDLE);
        if (clearWarning) {
            warn(null, false, 0);
        } else {
            warned = null;
        }
    }

    /** Keeps whoever answers for the target told, every few ticks, and tells the last one when it stops. */
    private void warn(@Nullable Entity target, boolean locked, float progress) {
        EntityPlayerMP warnee = target != null && ModConfig.stingerWarnTarget ? StingerServer.warneeOf(target) : null;
        int vehicleId = warnee == null ? -1 : target.getEntityId();
        if (warned != null && (warned != warnee || warnedLocked != locked || warnedVehicle != vehicleId) && !warned.hasDisconnected()) {
            ModNetwork.CHANNEL.sendTo(LockWarningPacket.ended(warnedLocked, LockWarningPacket.STINGER, warnedVehicle, getEntityId()), warned);
        }
        if (warnee != null && (warnee != warned || locked != warnedLocked || vehicleId != warnedVehicle || ticksExisted % WARNING_INTERVAL_TICKS == 0)) {
            ModNetwork.CHANNEL.sendTo(new LockWarningPacket(locked, locked ? LOCKED_WARNING_SECONDS : progress, LockWarningPacket.STINGER, target, getEntityId()), warnee);
        }
        warned = warnee;
        warnedLocked = locked;
        warnedVehicle = vehicleId;
    }

    @Override
    public void setDead() {
        if (!world.isRemote && !isDead) {
            warn(null, false, 0);
        }
        super.setDead();
    }

    @Override
    public boolean processInitialInteract(EntityPlayer player, EnumHand hand) {
        // The torch works through item use, not this interaction
        if (hand != EnumHand.MAIN_HAND || player.getHeldItem(hand).getItem() == ModItems.repairTool) {
            return false;
        }
        if (world.isRemote) {
            player.swingArm(hand);
            return true;
        }
        ItemStack held = player.getHeldItem(hand);
        if (held.getItem() == ModItems.interceptorMissile) {
            int room = ModConfig.samCapacity - getMissiles();
            if (room <= 0) {
                player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.sam.full"), true);
                Feedback.deny(player);
            } else {
                dataManager.set(MISSILES, getMissiles() + AmmoLoading.load(player, held, room, 1));
                Feedback.done(this, ModSounds.STINGER_RELOAD, 0.8F);
                player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.sam.loaded", getMissiles(), ModConfig.samCapacity), true);
            }
        } else if (player.isSneaking()) {
            ItemHandlerHelper.giveItemToPlayer(player, ItemVehicle.withHealth(ItemSamLauncher.withMissiles(new ItemStack(ModItems.samLauncher), getMissiles()), getHealth()));
            world.playSound(null, posX, posY, posZ, ModSounds.UNIT_REMOVE, SoundCategory.PLAYERS, 1.0F, 1.0F);
            setDead();
        } else {
            String radar = isEmpDisabled() ? "jammed" : getState() == IDLE ? "scanning" : "tracking";
            player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.sam.status", getMissiles(), ModConfig.samCapacity,
                    new TextComponentTranslation("message.combat_drones.sam.radar." + radar), Math.round(getHealth() * ModConfig.samHealth)), true);
        }
        return true;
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
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (isEntityInvulnerable(source) || isDead) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        setHealth(getHealth() - amount / (float) ModConfig.samHealth);
        if (getHealth() > 0) {
            DamageEffects.hit(this);
            return true;
        }
        setDead();
        Entity blame = source.getTrueSource();
        // The missiles still in the pod cook off with it
        VehicleExplosion.detonate((WorldServer) world, this, blame instanceof EntityLivingBase ? (EntityLivingBase) blame : null,
                posX, posY + 1, posZ, 1.5F + 0.5F * getMissiles());
        return true;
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

    @Override
    protected void writeEntityToNBT(NBTTagCompound compound) {
        if (owner != null) {
            compound.setUniqueId("Owner", owner);
        }
        compound.setFloat("Health", getHealth());
        compound.setInteger("Missiles", getMissiles());
        compound.setFloat("TurretYaw", dataManager.get(TURRET_YAW));
        compound.setFloat("Elevation", dataManager.get(ELEVATION));
        compound.setInteger("EmpTicks", empTicks);
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound compound) {
        owner = compound.hasUniqueId("Owner") ? compound.getUniqueId("Owner") : null;
        setHealth(compound.hasKey("Health") ? compound.getFloat("Health") : 1);
        dataManager.set(MISSILES, compound.getInteger("Missiles"));
        dataManager.set(TURRET_YAW, compound.getFloat("TurretYaw"));
        dataManager.set(ELEVATION, compound.getFloat("Elevation"));
        empTicks = compound.getInteger("EmpTicks");
        dataManager.set(EMPED, empTicks > 0);
    }
}
