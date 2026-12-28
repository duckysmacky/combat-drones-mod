package io.github.duckysmacky.combatdrones.common.entity.station;


import io.github.duckysmacky.combatdrones.common.entity.base.Repairable;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityProjectile;
import io.github.duckysmacky.combatdrones.common.util.AmmoLoading;
import io.github.duckysmacky.combatdrones.common.util.DamageEffects;
import io.github.duckysmacky.combatdrones.common.util.Feedback;
import io.github.duckysmacky.combatdrones.common.util.VehicleExplosion;
import io.github.duckysmacky.combatdrones.common.world.ChunkAnchor;
import io.github.duckysmacky.combatdrones.common.registry.ModItems;
import io.github.duckysmacky.combatdrones.common.registry.ModSounds;
import io.github.duckysmacky.combatdrones.common.config.ModConfig;
import io.github.duckysmacky.combatdrones.common.item.ItemVehicle;
import io.github.duckysmacky.combatdrones.common.item.ItemMissileTablet;
import io.github.duckysmacky.combatdrones.common.item.ItemRocketArtillery;
import io.github.duckysmacky.combatdrones.common.network.toclient.EffectPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.TabletStatusPacket;
import io.github.duckysmacky.combatdrones.common.physics.ArtilleryBallistics;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.ItemHandlerHelper;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * MLRS Launcher: a towed 12-tube rocket launcher. Its owner loads Artillery Rockets into it, links a Missile Control
 * Tablet and orders a fire mission on a point picked on the tablet map. The turret then lays onto the target (traverse
 * and elevation, synced so everyone sees it swing round) and ripple-fires every loaded rocket on a high ballistic arc,
 * each aimed at a random point within {@code spread} of the target. It has its own hit points: anything hurts it, and
 * at 0 it's wrecked, setting off the rockets still in it. Its owner picks it up (rockets and damage kept in the item) by
 * sneaking; only the Repair Tool mends it.
 */
public class EntityRocketArtillery extends Entity implements ChunkAnchor.Holder, Repairable {
    /** The pod's trunnion: height above the ground and distance behind the launcher's centre (model: [0, 22, 8] px). */
    public static final double PIVOT_HEIGHT = 22 / 16.0;
    public static final double PIVOT_BACK = 8 / 16.0;
    /** Muzzle face, ahead of the trunnion along the tubes. */
    public static final double MUZZLE_LENGTH = 38 / 16.0;
    /** Spacing of the 3 x 4 tube grid, blocks. */
    private static final double TUBE_PITCH = 5 / 16.0;
    private static final int COLUMNS = 4;
    /** Tubes in the model; they empty from the top row down, so with fewer configured the top ones stay unused. */
    public static final int MODEL_TUBES = 12;

    public enum Phase { IDLE, LAYING, FIRING }

    private static final DataParameter<Integer> ROCKETS = EntityDataManager.createKey(EntityRocketArtillery.class, DataSerializers.VARINT);
    private static final DataParameter<Integer> PHASE = EntityDataManager.createKey(EntityRocketArtillery.class, DataSerializers.VARINT);
    /** Where the tubes point: world yaw (vanilla convention) and elevation above the horizon, degrees. */
    private static final DataParameter<Float> AIM_YAW = EntityDataManager.createKey(EntityRocketArtillery.class, DataSerializers.FLOAT);
    private static final DataParameter<Float> AIM_PITCH = EntityDataManager.createKey(EntityRocketArtillery.class, DataSerializers.FLOAT);
    /** Share of max HP left, synced for repair feedback and damage particles. */
    private static final DataParameter<Float> HEALTH = EntityDataManager.createKey(EntityRocketArtillery.class, DataSerializers.FLOAT);

    @Nullable
    private UUID owner;
    private int phaseTicks;
    private double targetX;
    private double targetY;
    private double targetZ;
    /** World tick the last rocket fired should come down, for the tablet countdown. */
    private long splashTick;
    private final ChunkAnchor anchor = new ChunkAnchor(this);

    /** Client: {@code ticksExisted} when it was last handled, for the settle animation. */
    public int handledAt = -100;

    public EntityRocketArtillery(World world) {
        super(world);
        setSize(2.5F, 2.0F);
    }

    public EntityRocketArtillery(World world, double x, double y, double z, float yaw, UUID owner, int rockets, float health) {
        this(world);
        setHealthFraction(health);
        setPositionAndRotation(x, y, z, yaw, 0);
        dataManager.set(AIM_YAW, yaw);
        dataManager.set(ROCKETS, rockets);
        this.owner = owner;
    }

    @Override
    protected void entityInit() {
        dataManager.register(ROCKETS, 0);
        dataManager.register(PHASE, Phase.IDLE.ordinal());
        dataManager.register(AIM_YAW, 0.0F);
        dataManager.register(AIM_PITCH, 0.0F);
        dataManager.register(HEALTH, 1.0F);
    }

    public int getRockets() {
        return dataManager.get(ROCKETS);
    }

    public Phase getPhase() {
        int index = dataManager.get(PHASE);
        return index >= 0 && index < Phase.values().length ? Phase.values()[index] : Phase.IDLE;
    }

    public float getAimYaw() {
        return dataManager.get(AIM_YAW);
    }

    public float getAimPitch() {
        return dataManager.get(AIM_PITCH);
    }

    public float getHealthFraction() {
        return dataManager.get(HEALTH);
    }

    private void setHealthFraction(float fraction) {
        dataManager.set(HEALTH, Math.max(0, Math.min(1, fraction)));
    }

    @Override
    public float repairableHealth() {
        return isDead ? -1 : getHealthFraction();
    }

    @Override
    public void repair(float fraction) {
        setHealthFraction(getHealthFraction() + fraction);
    }

    public boolean isOwnedBy(EntityPlayer player) {
        return player.getUniqueID().equals(owner);
    }

    private void setPhase(Phase phase, int ticks) {
        dataManager.set(PHASE, phase.ordinal());
        phaseTicks = ticks;
    }

    private boolean hasOpenSky() {
        return world.canSeeSky(new BlockPos(posX, posY + height, posZ));
    }

    private static double reach() {
        return ArtilleryBallistics.maxRange(ModConfig.artilleryRocketSpeed, ArtilleryBallistics.GRAVITY);
    }

    // ---- handling -----------------------------------------------------------------------------------------------

    @Override
    public boolean processInitialInteract(EntityPlayer player, EnumHand hand) {
        if (hand != EnumHand.MAIN_HAND) {
            return false;
        }
        ItemStack stack = player.getHeldItem(hand);
        // Anyone may repair it: the torch works through item use, not this interaction
        if (stack.getItem() == ModItems.repairTool) {
            return false;
        }
        boolean rocket = stack.getItem() == ModItems.artilleryRocket;
        boolean tablet = stack.getItem() == ModItems.missileTablet;
        boolean pickUp = stack.isEmpty() && player.isSneaking();
        if (world.isRemote) {
            player.swingArm(hand);
            return true;
        }
        if (!rocket && !tablet && !pickUp) {
            status(player, "message.combat_drones.artillery.status", getRockets(), ModConfig.artilleryTubes, Math.round(getHealthFraction() * ModConfig.artilleryHealth));
        } else if (!isOwnedBy(player)) {
            refuse(player, "message.combat_drones.artillery.not_owner");
        } else if (getPhase() != Phase.IDLE && !tablet) {
            refuse(player, "message.combat_drones.artillery.busy");
        } else if (rocket) {
            load(player, stack);
        } else if (tablet) {
            ItemMissileTablet.link(stack, this);
            Feedback.done(this, ModSounds.DRONE_LINK, 0.8F);
            status(player, "message.combat_drones.artillery.linked");
        } else {
            ItemHandlerHelper.giveItemToPlayer(player, ItemVehicle.withHealth(ItemRocketArtillery.withRockets(new ItemStack(ModItems.rocketArtillery), getRockets()), getHealthFraction()));
            world.playSound(null, posX, posY, posZ, ModSounds.UNIT_REMOVE, SoundCategory.PLAYERS, 1.0F, 0.7F);
            setDead();
        }
        return true;
    }

    /** One rocket per click; sneaking fills every empty tube the stack can. */
    private void load(EntityPlayer player, ItemStack stack) {
        int room = ModConfig.artilleryTubes - getRockets();
        if (room <= 0) {
            refuse(player, "message.combat_drones.artillery.full");
            return;
        }
        int count = AmmoLoading.load(player, stack, room, 1);
        dataManager.set(ROCKETS, getRockets() + count);
        Feedback.done(this, ModSounds.UNIT_AMMO, 0.8F + 0.2F * getRockets() / ModConfig.artilleryTubes);
        status(player, "message.combat_drones.artillery.loaded", getRockets(), ModConfig.artilleryTubes);
    }

    // ---- fire control (from the tablet, see MissileServer) ------------------------------------------------------

    /** Server: a fire mission on {@code (x, z)}, re-validated here. Returns a refusal message key, or null if accepted. */
    @Nullable
    public String order(EntityPlayer player, double x, double z) {
        if (!isOwnedBy(player) || !Double.isFinite(x) || !Double.isFinite(z)) {
            return "message.combat_drones.artillery.not_owner";
        }
        TabletStatusPacket.State state = tabletState();
        if (state != TabletStatusPacket.State.ARMED) {
            return null; // the status reply shows why
        }
        double distance = Math.hypot(x - posX, z - posZ);
        if (distance < ModConfig.artilleryMinRange || distance > reach() || !world.getWorldBorder().contains(new BlockPos(x, 0, z))) {
            return "message.combat_drones.artillery.out_of_range";
        }
        BlockPos column = new BlockPos(x, 0, z);
        world.getChunk(column); // loads (or generates) it, so the height is real
        double y = world.getHeight(column).getY();
        float yaw = (float) Math.toDegrees(Math.atan2(-(x - posX), z - posZ));
        // The muzzle moves as the pod elevates: solve twice from where it will be
        double elevation = 45;
        for (int pass = 0; pass < 2; pass++) {
            ArtilleryBallistics.Solution shot = solveFrom(muzzle(yaw, elevation, -1), x, y, z);
            if (shot == null) {
                return "message.combat_drones.artillery.out_of_range";
            }
            elevation = shot.elevation;
        }
        targetX = x;
        targetY = y;
        targetZ = z;
        dataManager.set(AIM_YAW, yaw);
        dataManager.set(AIM_PITCH, (float) elevation);
        setPhase(Phase.LAYING, (int) Math.round(ModConfig.artilleryLayingSeconds * 20));
        world.playSound(null, posX, posY, posZ, ModSounds.UNIT_INSTALL, SoundCategory.PLAYERS, 1.0F, 0.6F);
        return null;
    }

    @Nullable
    private static ArtilleryBallistics.Solution solveFrom(Vec3d muzzle, double x, double y, double z) {
        return ArtilleryBallistics.solve(x - muzzle.x, y - muzzle.y, z - muzzle.z, ModConfig.artilleryRocketSpeed, ArtilleryBallistics.GRAVITY);
    }

    /** Where a rocket leaves the pod: the muzzle face, offset to tube {@code tube} of the grid (-1: the middle). */
    private Vec3d muzzle(float yaw, double elevation, int tube) {
        double yawRad = Math.toRadians(yaw);
        double pitchRad = Math.toRadians(elevation);
        double sinYaw = Math.sin(yawRad);
        double cosYaw = Math.cos(yawRad);
        Vec3d forward = new Vec3d(-sinYaw * Math.cos(pitchRad), Math.sin(pitchRad), cosYaw * Math.cos(pitchRad));
        Vec3d up = new Vec3d(sinYaw * Math.sin(pitchRad), Math.cos(pitchRad), -cosYaw * Math.sin(pitchRad));
        Vec3d right = new Vec3d(-cosYaw, 0, -sinYaw);
        Vec3d pivot = new Vec3d(posX + sinYaw * PIVOT_BACK, posY + PIVOT_HEIGHT, posZ - cosYaw * PIVOT_BACK);
        Vec3d muzzle = pivot.add(forward.scale(MUZZLE_LENGTH));
        if (tube < 0) {
            return muzzle;
        }
        // rocket_0 is top left seen from the front, i.e. on the launcher's right
        int row = tube / COLUMNS;
        int column = tube % COLUMNS;
        return muzzle.add(right.scale((1.5 - column) * TUBE_PITCH)).add(up.scale((1 - row) * TUBE_PITCH));
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (world.isRemote) {
            DamageEffects.damageSmoke(this, getHealthFraction());
            return;
        }
        Phase phase = getPhase();
        if (phase == Phase.IDLE) {
            return;
        }
        anchor.hold(posX, posZ);
        if (--phaseTicks > 0) {
            return;
        }
        if (getRockets() <= 0) {
            setPhase(Phase.IDLE, 0);
            anchor.release();
            return;
        }
        fireOne();
        setPhase(Phase.FIRING, ModConfig.artilleryRippleTicks);
    }

    private void fireOne() {
        int tube = MODEL_TUBES - getRockets();
        dataManager.set(ROCKETS, getRockets() - 1);
        float yaw = getAimYaw();
        Vec3d muzzle = muzzle(yaw, getAimPitch(), tube);
        double angle = rand.nextDouble() * Math.PI * 2;
        double radius = ModConfig.artillerySpread * Math.sqrt(rand.nextDouble());
        ArtilleryBallistics.Solution shot = solveFrom(muzzle, targetX + Math.cos(angle) * radius, targetY, targetZ + Math.sin(angle) * radius);
        if (shot == null) {
            shot = solveFrom(muzzle, targetX, targetY, targetZ);
        }
        if (shot == null) {
            return;
        }
        Vec3d velocity = new Vec3d(shot.x, shot.y, shot.z);
        world.spawnEntity(new EntityProjectile(world, this, owner, muzzle, velocity, EntityProjectile.Kind.ARTILLERY, (float) ModConfig.artilleryBlastPower, 0)
                .home(null, 0, (int) shot.ticks + 200));
        splashTick = Math.max(splashTick, world.getTotalWorldTime() + (long) Math.ceil(shot.ticks));
        EffectPacket.stingerLaunch(world, muzzle, velocity.normalize());
        world.playSound(null, muzzle.x, muzzle.y, muzzle.z, ModSounds.WEAPON_ROCKET, SoundCategory.PLAYERS, 6.0F, 0.6F + rand.nextFloat() * 0.15F);
    }

    /** What the linked tablet shows. */
    public TabletStatusPacket.State tabletState() {
        switch (getPhase()) {
            case LAYING:
                return TabletStatusPacket.State.LAYING;
            case FIRING:
                return TabletStatusPacket.State.FIRING;
            default:
                break;
        }
        if (splashTick > world.getTotalWorldTime()) {
            return TabletStatusPacket.State.FIRING; // rockets still in the air
        }
        if (getRockets() <= 0) {
            return TabletStatusPacket.State.NO_ROCKETS;
        }
        return hasOpenSky() ? TabletStatusPacket.State.ARMED : TabletStatusPacket.State.SKY_BLOCKED;
    }

    public void fillStatus(TabletStatusPacket status) {
        status.artillery = true;
        status.state = tabletState();
        status.padX = (int) Math.floor(posX);
        status.padY = (int) Math.floor(posY);
        status.padZ = (int) Math.floor(posZ);
        status.rockets = getRockets();
        status.tubes = ModConfig.artilleryTubes;
        status.strikeRange = (float) reach();
        status.minRange = (float) ModConfig.artilleryMinRange;
        status.steerReach = (float) ModConfig.artillerySpread;
        long now = world.getTotalWorldTime();
        status.ticksLeft = getPhase() == Phase.LAYING ? phaseTicks : (int) Math.max(0, splashTick - now);
    }

    // ---- damage -------------------------------------------------------------------------------------------------

    @Override
    public void handleStatusUpdate(byte id) {
        if (id == Feedback.HANDLED_STATUS) {
            handledAt = ticksExisted;
            Feedback.handled(this);
        } else {
            super.handleStatusUpdate(id);
        }
    }

    /** Anything hurts it; at 0 HP it's wrecked and the rockets still loaded cook off with it. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (isEntityInvulnerable(source) || isDead) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        setHealthFraction(getHealthFraction() - (float) (amount / ModConfig.artilleryHealth));
        if (getHealthFraction() > 0) {
            DamageEffects.hit(this);
            return true;
        }
        setDead();
        EntityLivingBase blame = source.getTrueSource() instanceof EntityLivingBase ? (EntityLivingBase) source.getTrueSource() : null;
        float power = (float) Math.min(8, 2 + getRockets() * ModConfig.artilleryBlastPower * 0.25);
        VehicleExplosion.detonate((WorldServer) world, this, blame, posX, posY + 1, posZ, power);
        return true;
    }

    @Override
    public void setDead() {
        super.setDead();
        if (!world.isRemote) {
            anchor.release();
        }
    }

    @Override
    public void adoptChunkTicket(ForgeChunkManager.Ticket ticket) {
        anchor.adopt(ticket);
    }

    private static void refuse(EntityPlayer player, String key, Object... args) {
        status(player, key, args);
        Feedback.deny(player);
    }

    private static void status(EntityPlayer player, String key, Object... args) {
        player.sendStatusMessage(new TextComponentTranslation(key, args), true);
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
        compound.setFloat("HealthFraction", getHealthFraction());
        compound.setInteger("Rockets", getRockets());
        compound.setInteger("Phase", getPhase().ordinal());
        compound.setInteger("PhaseTicks", phaseTicks);
        compound.setFloat("AimYaw", getAimYaw());
        compound.setFloat("AimPitch", getAimPitch());
        compound.setDouble("TargetX", targetX);
        compound.setDouble("TargetY", targetY);
        compound.setDouble("TargetZ", targetZ);
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound compound) {
        owner = compound.hasUniqueId("Owner") ? compound.getUniqueId("Owner") : null;
        setHealthFraction(compound.hasKey("HealthFraction") ? compound.getFloat("HealthFraction") : 1);
        dataManager.set(ROCKETS, compound.getInteger("Rockets"));
        dataManager.set(PHASE, compound.getInteger("Phase"));
        phaseTicks = compound.getInteger("PhaseTicks");
        dataManager.set(AIM_YAW, compound.hasKey("AimYaw") ? compound.getFloat("AimYaw") : rotationYaw);
        dataManager.set(AIM_PITCH, compound.getFloat("AimPitch"));
        targetX = compound.getDouble("TargetX");
        targetY = compound.getDouble("TargetY");
        targetZ = compound.getDouble("TargetZ");
    }
}
