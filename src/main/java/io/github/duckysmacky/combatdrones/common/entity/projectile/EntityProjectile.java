package io.github.duckysmacky.combatdrones.common.entity.projectile;

import io.github.duckysmacky.combatdrones.common.config.AmmunitionConfig;
import io.github.duckysmacky.combatdrones.common.config.ItemsConfig;
import io.github.duckysmacky.combatdrones.common.config.StatesConfig;
import io.github.duckysmacky.combatdrones.common.config.WeaponsConfig;

import io.github.duckysmacky.combatdrones.common.entity.base.EmpTarget;
import io.github.duckysmacky.combatdrones.common.entity.station.EntitySamLauncher;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.github.duckysmacky.combatdrones.common.util.Exhaust;
import io.github.duckysmacky.combatdrones.common.util.Raytrace;
import io.github.duckysmacky.combatdrones.common.util.VehicleExplosion;
import io.github.duckysmacky.combatdrones.common.world.ChunkAnchor;
import io.github.duckysmacky.combatdrones.server.system.Emp;
import io.github.duckysmacky.combatdrones.server.system.StingerServer;
import io.github.duckysmacky.combatdrones.common.physics.ArtilleryBallistics;
import io.github.duckysmacky.combatdrones.common.physics.DownedFall;
import io.github.duckysmacky.combatdrones.common.physics.FlareDecoy;
import io.github.duckysmacky.combatdrones.common.physics.MissileGuidance;
import io.github.duckysmacky.combatdrones.common.physics.Vec3;
import io.github.duckysmacky.combatdrones.common.data.RocketType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.EntityDamageSourceIndirect;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;

import javax.annotation.Nullable;
import javax.vecmath.Vector3d;
import java.util.List;
import java.util.UUID;

/**
 * Rocket or cannon shell fired by a plane: flies straight (no drop) and explodes on the first block or entity in its
 * path, credited to the plane's owner. Checked with a raytrace along each tick's movement, so it can't tunnel through
 * thin targets at speed. Blast power and direct-hit damage are fixed when it's fired, so a config reload mid-flight
 * doesn't change it.
 *
 * <p>An anti-air missile is the same thing given a target ({@link #home}): it makes one pass ({@link MissileGuidance}),
 * goes off when it passes close by, and its direct damage only counts against aircraft. EMP fields knock it out
 * ({@link Emp}): disabled, it stops homing for good and falls ({@code [state.emped]}) until its warhead goes off on
 * whatever it hits, with no direct damage.
 *
 * <p>An artillery rocket ({@link Kind#ARTILLERY}) falls under gravity on both sides ({@link ArtilleryBallistics}) and keeps
 * its own chunk loaded, since it comes down far from its launcher and anyone watching.
 */
public class EntityProjectile extends Entity implements ChunkAnchor.Holder, EmpTarget {
    private static final int LIFETIME_TICKS = 100;
    /** How close a guided missile has to pass its target to go off, in blocks round the hitbox. */
    private static final double PROXIMITY = 0.75;

    /** What was fired: picks the model and trail. Synced so clients draw the right one. */
    public enum Kind {
        ROCKET("rocket", true),
        HEAVY_ROCKET("rocket_heavy", true),
        CANNON_SHELL("cannon_shell", false),
        HOWITZER_SHELL("howitzer_shell", false),
        STINGER("stinger_missile", true),
        ARTILLERY("artillery_rocket", true),
        INTERCEPTOR("interceptor_missile", true),
        AIR_MISSILE("air_missile", true);

        private final String modelName;
        private final boolean rocketMotor;

        Kind(String modelName, boolean rocketMotor) {
            this.modelName = modelName;
            this.rocketMotor = rocketMotor;
        }

        public String modelName() {
            return modelName;
        }

        /** Rockets trail smoke and a flame; shells only a faint tracer. */
        public boolean hasRocketMotor() {
            return rocketMotor;
        }

        /** Flies a ballistic arc instead of straight. */
        public boolean isBallistic() {
            return this == ARTILLERY;
        }

        /** Homing anti-aircraft / SEAD missiles: warhead focused on airframes (and emitters for AIR_MISSILE). */
        public boolean isAntiAir() {
            return this == STINGER || this == INTERCEPTOR || this == AIR_MISSILE;
        }

        /** Knocked out by EMP fields. AIR_MISSILE is anti-radiation hardened so it can destroy active EMP stations. */
        public boolean isEmpVulnerable() {
            return this == STINGER || this == INTERCEPTOR;
        }

        /** Whether direct-hit damage applies to {@code entity} on impact. */
        boolean directDamageApplies(Entity entity) {
            if (!isAntiAir()) {
                return true;
            }
            if (this == AIR_MISSILE) {
                return Emp.isVehicle(entity) || entity instanceof EntitySamLauncher
                        || entity instanceof io.github.duckysmacky.combatdrones.common.entity.station.EntityEmpStation;
            }
            return Emp.isVehicle(entity);
        }

        static Kind byIndex(int index) {
            Kind[] kinds = values();
            return index >= 0 && index < kinds.length ? kinds[index] : ROCKET;
        }
    }

    private static final DataParameter<Integer> KIND = EntityDataManager.createKey(EntityProjectile.class, DataSerializers.VARINT);
    /** A Stinger missile knocked out by an EMP: no motor, no guidance. Synced for the trail and the arcs. */
    private static final DataParameter<Boolean> EMPED = EntityDataManager.createKey(EntityProjectile.class, DataSerializers.BOOLEAN);

    /** The plane that fired it (never hit by its own rocket); only known until a reload. */
    @Nullable
    private Entity shooter;
    @Nullable
    private UUID owner;
    private int age;
    private int lifetime = LIFETIME_TICKS;
    /** What a guided missile is after (only known until a reload: it flies straight on afterwards). */
    @Nullable
    private Entity target;
    private MissileGuidance guidance;
    private double turnDegreesPerTick;
    private float blastPower;
    /** Extra damage to an entity it hits directly (cannon shells), on top of the blast. */
    private float directDamage;
    private final ChunkAnchor anchor = new ChunkAnchor(this);

    public EntityProjectile(World world) {
        super(world);
        setSize(0.25F, 0.25F);
    }

    public EntityProjectile(World world, Entity shooter, @Nullable UUID owner, Vec3d position, Vec3d velocity, Kind kind, float blastPower,
                        float directDamage) {
        this(world);
        this.shooter = shooter;
        this.owner = owner;
        this.blastPower = blastPower;
        this.directDamage = directDamage;
        dataManager.set(KIND, kind.ordinal());
        setPosition(position.x, position.y, position.z);
        motionX = velocity.x;
        motionY = velocity.y;
        motionZ = velocity.z;
        float horizontal = (float) Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
        rotationYaw = (float) Math.toDegrees(Math.atan2(-velocity.x, velocity.z));
        rotationPitch = (float) -Math.toDegrees(Math.atan2(velocity.y, horizontal));
    }

    /** Makes it a guided missile after {@code target} (null: unguided), burning out after {@code lifetimeTicks}. */
    public EntityProjectile home(@Nullable Entity target, double turnDegreesPerTick, int lifetimeTicks) {
        this.target = EntityAircraft.hasRadarStealth(target) ? null : target;
        this.turnDegreesPerTick = turnDegreesPerTick;
        this.guidance = this.target == null ? null : new MissileGuidance(turnDegreesPerTick);
        this.lifetime = Math.max(1, lifetimeTicks);
        return this;
    }

    /** Server: what this missile is chasing, or null. */
    @Nullable
    public Entity getTarget() {
        return target != null && target.isEntityAlive() && target.world == world ? target : null;
    }

    @Override
    protected void entityInit() {
        dataManager.register(KIND, 0);
        dataManager.register(EMPED, false);
    }

    /** Who fired it (credited with its hits), or null. */
    @Nullable
    public UUID getOwner() {
        return owner;
    }

    public boolean isEmpDisabled() {
        return dataManager.get(EMPED);
    }

    /** Server: every guided missile chasing {@code target} loses it and flies on unguided. */
    public static void breakLocksOn(Entity target) {
        for (EntityProjectile rocket : target.world.getEntities(EntityProjectile.class, rocket -> rocket != null && rocket.target == target)) {
            rocket.target = null;
            rocket.guidance = null;
        }
    }

    /** Server: knocked out by an EMP for good: it stops homing and falls until it hits something. */
    public void empDisable() {
        target = null;
        guidance = null;
        dataManager.set(EMPED, true);
    }

    /** Server: set off by an EMP where it is, with its own warhead. */
    public void empDestroy() {
        explode(new Vec3d(posX, posY, posZ));
    }

    public Kind getKind() {
        return Kind.byIndex(dataManager.get(KIND));
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        Vec3d from = new Vec3d(posX, posY, posZ);
        Vec3d to = from.add(motionX, motionY, motionZ);
        boolean emped = isEmpDisabled();
        if (world.isRemote) {
            if (emped) {
                if (rand.nextInt(3) == 0) {
                    Emp.crackle(this);
                }
            } else if (getKind().hasRocketMotor()) {
                Exhaust.rocketTrail(this);
            } else {
                Exhaust.shellTracer(this);
            }
            setPosition(to.x, to.y, to.z);
            fall();
            return;
        }
        if (emped) {
            Vector3d velocity = new Vector3d(motionX, motionY, motionZ);
            DownedFall.Attitude attitude = DownedFall.step(velocity, rotationYaw, 0, StatesConfig.empedFall());
            motionX = velocity.x;
            motionY = velocity.y;
            motionZ = velocity.z;
            rotationYaw = (float) attitude.heading;
            rotationPitch = (float) attitude.pitch;
            to = from.add(motionX, motionY, motionZ);
        }
        if (EntityAircraft.hasRadarStealth(target)) {
            target = null;
            guidance = null;
        }
        Entity chased = getTarget();
        if (chased != null && !(chased instanceof EntityFlare) && AmmunitionConfig.flareDecoyChance > 0 && AmmunitionConfig.flareDecoyRadius > 0) {
            EntityFlare decoy = findDecoyFlare(from, new Vec3d(motionX, motionY, motionZ), chased);
            if (decoy != null) {
                target = decoy;
                guidance = new MissileGuidance(turnDegreesPerTick);
                chased = decoy;
            }
        }
        if (chased != null) {
            Vec3 steered = guidance.track(
                    new Vec3(from.x, from.y, from.z),
                    new Vec3(motionX, motionY, motionZ),
                    new Vec3(chased.posX, chased.posY + chased.height / 2, chased.posZ),
                    new Vec3(chased.posX - chased.prevPosX, chased.posY - chased.prevPosY, chased.posZ - chased.prevPosZ));
            if (steered == null) {
                target = null;
                guidance = null;
                chased = null;
            } else {
                if (age % 10 == 0 && !(chased instanceof EntityFlare)) {
                    boolean warn = getKind() == Kind.AIR_MISSILE ? WeaponsConfig.airMissileWarnTarget : ItemsConfig.stingerWarnTarget;
                    if (warn) {
                        StingerServer.warnInbound(chased, shooter != null ? shooter : this);
                    }
                }
                motionX = steered.x;
                motionY = steered.y;
                motionZ = steered.z;
                to = from.add(steered.x, steered.y, steered.z);
            }
        }
        RayTraceResult hit = Raytrace.firstResult(world, from, to, shooter);
        if (chased != null) {
            // Proximity fuze: passing close to the target is a hit, however small its hitbox
            double grow = chased instanceof EntityFlare ? PROXIMITY + 0.75 : PROXIMITY;
            RayTraceResult near = chased.getEntityBoundingBox().grow(grow).calculateIntercept(from, to);
            if (near != null && (hit == null || from.squareDistanceTo(near.hitVec) <= from.squareDistanceTo(hit.hitVec))) {
                hit = new RayTraceResult(chased, near.hitVec);
            }
        }
        if (hit != null) {
            Kind kind = getKind();
            if (hit.entityHit instanceof EntityFlare) {
                hit.entityHit.setDead();
            } else if (hit.entityHit != null && directDamage > 0 && !emped && kind.directDamageApplies(hit.entityHit)) {
                if (hit.entityHit instanceof EntityLivingBase) {
                    hit.entityHit.hurtResistantTime = 0; // the blast right after must still land
                }
                String damageName = kind == Kind.STINGER ? "combat_drones.stinger"
                        : kind == Kind.INTERCEPTOR ? "combat_drones.sam"
                        : kind == Kind.AIR_MISSILE ? "combat_drones.air_missile" : "combat_drones.cannon";
                hit.entityHit.attackEntityFrom(new EntityDamageSourceIndirect(damageName, this, blame()).setProjectile(), directDamage);
            }
            explode(hit.hitVec);
            return;
        }
        setPosition(to.x, to.y, to.z);
        fall();
        if (getKind().isBallistic()) {
            anchor.hold(posX + motionX * 20, posZ + motionZ * 20);
        }
        // A knocked-out missile has no motor to burn out: it falls until it hits something
        if (++age >= lifetime && !emped) {
            explode(to);
        }
    }

    @Nullable
    private EntityFlare findDecoyFlare(Vec3d from, Vec3d velocity, Entity chased) {
        double radius = AmmunitionConfig.flareDecoyRadius;
        Vec3d targetPos = new Vec3d(chased.posX, chased.posY + chased.height / 2, chased.posZ);
        AxisAlignedBB search = getEntityBoundingBox().union(chased.getEntityBoundingBox()).grow(radius);
        List<EntityFlare> flares = world.getEntitiesWithinAABB(EntityFlare.class, search, flare -> flare != null && !flare.isDead);
        for (EntityFlare flare : flares) {
            Vec3d flarePos = flare.getPositionVector();
            if (FlareDecoy.isCandidate(
                    new Vec3(from.x, from.y, from.z),
                    new Vec3(velocity.x, velocity.y, velocity.z),
                    new Vec3(targetPos.x, targetPos.y, targetPos.z),
                    new Vec3(flarePos.x, flarePos.y, flarePos.z),
                    radius)
                    && flare.tryDecoy(getEntityId(), AmmunitionConfig.flareDecoyChance)) {
                return flare;
            }
        }
        return null;
    }

    private void fall() {
        if (getKind().isBallistic() && !isEmpDisabled()) {
            motionY -= ArtilleryBallistics.GRAVITY;
        }
    }

    @Override
    public boolean canBeEmped() {
        return getKind().isEmpVulnerable();
    }

    @Override
    public void empDisable(int disableTicks) {
        empDisable();
    }

    @Override
    public void empDestroy(float destroyBlastPower) {
        empDestroy();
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

    @Nullable
    private EntityLivingBase blame() {
        return owner != null ? world.getPlayerEntityByUUID(owner) : null;
    }

    private void explode(Vec3d at) {
        setDead();
        VehicleExplosion.detonate((WorldServer) world, this, blame(), at.x, at.y, at.z, blastPower);
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound compound) {
        if (owner != null) {
            compound.setUniqueId("Owner", owner);
        }
        compound.setInteger("Age", age);
        compound.setInteger("Lifetime", lifetime);
        compound.setInteger("Kind", getKind().ordinal());
        compound.setFloat("BlastPower", blastPower);
        compound.setFloat("DirectDamage", directDamage);
        compound.setBoolean("Emped", isEmpDisabled());
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound compound) {
        owner = compound.hasUniqueId("Owner") ? compound.getUniqueId("Owner") : null;
        age = compound.getInteger("Age");
        lifetime = compound.hasKey("Lifetime") ? compound.getInteger("Lifetime") : LIFETIME_TICKS;
        dataManager.set(KIND, compound.getInteger("Kind"));
        // Rockets saved before blast power was stored with them were all light ones
        blastPower = compound.hasKey("BlastPower") ? compound.getFloat("BlastPower") : (float) RocketType.LIGHT.getBlastPower();
        directDamage = compound.getFloat("DirectDamage");
        dataManager.set(EMPED, compound.getBoolean("Emped"));
    }
}
