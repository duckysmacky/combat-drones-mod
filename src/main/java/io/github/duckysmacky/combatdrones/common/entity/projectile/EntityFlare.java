package io.github.duckysmacky.combatdrones.common.entity.projectile;


import io.github.duckysmacky.combatdrones.common.util.Raytrace;
import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.Fx;
import io.github.duckysmacky.combatdrones.common.physics.FlareDecoy;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Burning countermeasure flare ejected by an aircraft's flare pod. Falls behind the aircraft under high drag and
 * gentle gravity, leaves a bright luminous smoke trail, and lures incoming homing missiles (Stinger, SAM Interceptor,
 * and Air-to-Air missiles) away from their target. Harmless to terrain and entities.
 */
public class EntityFlare extends Entity {
    private static final int DEFAULT_LIFETIME_TICKS = 80;

    private int age;
    private int lifetime = DEFAULT_LIFETIME_TICKS;
    /** Server: homing missiles that already rolled against this flare (one roll per missile per flare). */
    private final Set<Integer> testedMissiles = new HashSet<>();

    public EntityFlare(World world) {
        super(world);
        setSize(0.25F, 0.25F);
    }

    public EntityFlare(World world, Vec3d position, Vec3d velocity, int lifetimeTicks) {
        this(world);
        this.lifetime = Math.max(5, lifetimeTicks);
        setPosition(position.x, position.y, position.z);
        motionX = velocity.x;
        motionY = velocity.y;
        motionZ = velocity.z;
    }

    @Override
    protected void entityInit() {
    }

    /** Server: rolls once for {@code missileId}; returns true if this flare decoys it. */
    public boolean tryDecoy(int missileId, double chance) {
        return !isDead && testedMissiles.add(missileId) && FlareDecoy.rollsDecoy(chance, rand.nextDouble());
    }

    /** Server: true if any live burning flare is within {@code radius} of {@code entity} (breaks active locks). */
    public static boolean hasNearbyFlare(World world, Entity entity, double radius) {
        if (radius <= 0) {
            return false;
        }
        AxisAlignedBB box = entity.getEntityBoundingBox().grow(radius);
        List<EntityFlare> flares = world.getEntitiesWithinAABB(EntityFlare.class, box, flare -> flare != null && !flare.isDead);
        double radiusSq = radius * radius;
        Vec3d center = new Vec3d(entity.posX, entity.posY + entity.height / 2, entity.posZ);
        for (EntityFlare flare : flares) {
            if (flare.getPositionVector().squareDistanceTo(center) <= radiusSq) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        Vec3d from = new Vec3d(posX, posY, posZ);
        Vec3d to = from.add(motionX, motionY, motionZ);
        if (world.isRemote) {
            spawnTrail(from, to);
            setPosition(to.x, to.y, to.z);
            stepMotion();
            return;
        }
        if (isInWater() || ++age >= lifetime) {
            setDead();
            return;
        }
        RayTraceResult blockHit = Raytrace.blocks(world, from, to);
        if (blockHit != null) {
            // Settles briefly on terrain then burns out
            setPosition(blockHit.hitVec.x, blockHit.hitVec.y + 0.1, blockHit.hitVec.z);
            motionX *= 0.2;
            motionY = 0;
            motionZ *= 0.2;
            age += 3;
            return;
        }
        setPosition(to.x, to.y, to.z);
        stepMotion();
    }

    private void stepMotion() {
        io.github.duckysmacky.combatdrones.common.physics.Vec3 next = FlareDecoy.stepVelocity(
                new io.github.duckysmacky.combatdrones.common.physics.Vec3(motionX, motionY, motionZ));
        motionX = next.x;
        motionY = next.y;
        motionZ = next.z;
    }

    private void spawnTrail(Vec3d from, Vec3d to) {
        // Dense multi-step white/bright smoke ribbon + intense magnesium fire and sparks
        for (int step = 0; step < 4; step++) {
            double frac = step * 0.25;
            double x = from.x + (to.x - from.x) * frac;
            double y = from.y + (to.y - from.y) * frac;
            double z = from.z + (to.z - from.z) * frac;
            CombatDrones.proxy.fx(world, Fx.SMOKE, x + (rand.nextDouble() - 0.5) * 0.14, y + (rand.nextDouble() - 0.5) * 0.14,
                    z + (rand.nextDouble() - 0.5) * 0.14, (rand.nextDouble() - 0.5) * 0.04, 0.02 + rand.nextDouble() * 0.03,
                    (rand.nextDouble() - 0.5) * 0.04, 1.45F + rand.nextFloat() * 0.45F);
            if (step % 2 == 0) {
                CombatDrones.proxy.fx(world, Fx.FIRE, x, y, z, (rand.nextDouble() - 0.5) * 0.04, 0.015,
                        (rand.nextDouble() - 0.5) * 0.04, 1.1F);
            }
        }
        world.spawnParticle(EnumParticleTypes.CLOUD, true, to.x, to.y, to.z,
                (rand.nextDouble() - 0.5) * 0.04, 0.02, (rand.nextDouble() - 0.5) * 0.04);
        for (int spark = 0; spark < 2; spark++) {
            CombatDrones.proxy.fx(world, Fx.SPARK, to.x, to.y, to.z, (rand.nextDouble() - 0.5) * 0.18, (rand.nextDouble() - 0.5) * 0.14,
                    (rand.nextDouble() - 0.5) * 0.18, 1.0F);
        }
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean isInRangeToRenderDist(double distanceSq) {
        return distanceSq < 256 * 256;
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound compound) {
        age = compound.getInteger("Age");
        lifetime = compound.hasKey("Lifetime") ? compound.getInteger("Lifetime") : DEFAULT_LIFETIME_TICKS;
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound compound) {
        compound.setInteger("Age", age);
        compound.setInteger("Lifetime", lifetime);
    }
}
