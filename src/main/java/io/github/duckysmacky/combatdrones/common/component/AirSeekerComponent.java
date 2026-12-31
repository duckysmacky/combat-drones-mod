package io.github.duckysmacky.combatdrones.common.component;

import io.github.duckysmacky.combatdrones.common.config.AmmunitionConfig;
import io.github.duckysmacky.combatdrones.common.config.WeaponsConfig;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.entity.base.VehicleEntity;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityFlare;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityEmpStation;
import io.github.duckysmacky.combatdrones.common.entity.station.EntitySamLauncher;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.github.duckysmacky.combatdrones.common.network.ModNetwork;
import io.github.duckysmacky.combatdrones.common.network.toclient.LockWarningPacket;
import io.github.duckysmacky.combatdrones.common.rules.AirSeeker;
import io.github.duckysmacky.combatdrones.server.system.Emp;
import io.github.duckysmacky.combatdrones.server.system.ReconIntel;
import io.github.duckysmacky.combatdrones.server.system.StingerServer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.Vec3d;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** Manages an aircraft's forward air-to-air / SEAD missile seeker and target lock warnings. */
public final class AirSeekerComponent {
    private static final int SEEKER_GRACE_TICKS = 5;
    private static final int SEEKER_WARNING_INTERVAL = 5;
    private static final float SEEKER_LOCKED_WARN_SECONDS = 1.0F;

    private final EntityAircraft host;
    private final DataParameter<Integer> targetKey;
    private final DataParameter<Float> progressKey;

    private final AirSeeker.Tracker tracker = new AirSeeker.Tracker(SEEKER_GRACE_TICKS);
    private int sentTarget = -1;
    private float sentProgress;
    @Nullable
    private EntityPlayerMP warned;
    private boolean warnedLocked;
    private int warnedVehicle = -1;
    private int noLockFeedbackCooldown;

    public AirSeekerComponent(EntityAircraft host, DataParameter<Integer> targetKey, DataParameter<Float> progressKey) {
        this.host = host;
        this.targetKey = targetKey;
        this.progressKey = progressKey;
    }

    public void tickCooldown() {
        if (noLockFeedbackCooldown > 0) {
            noLockFeedbackCooldown--;
        }
    }

    public boolean tryNotifyNoLock() {
        if (noLockFeedbackCooldown > 0) {
            return false;
        }
        noLockFeedbackCooldown = 20;
        return true;
    }

    @Nullable
    public Entity consumeLockedTargetForFire() {
        Entity locked = tracker.isLocked() ? host.world.getEntityByID(tracker.getLockedId()) : null;
        if (locked != null && (!locked.isEntityAlive() || isRadarImmune(locked))) {
            return null;
        }
        return locked;
    }

    public void tick(VehicleType type) {
        int station = host.getSelectedStation();
        if (type.getWeapon(station) != VehicleType.WeaponType.AIR_MISSILE || host.getLoadout().getAmmo(station) <= 0) {
            clear();
            return;
        }
        Vec3d eye = new Vec3d(host.posX, host.posY + host.height / 2, host.posZ);
        Vec3d look = Vec3d.fromPitchYaw(host.rotationPitch, host.rotationYaw);
        int currentId = tracker.getTargetId();
        boolean currentValid = false;
        if (currentId >= 0) {
            Entity current = host.world.getEntityByID(currentId);
            if (isRadarImmune(current)) {
                clear();
                return;
            }
            currentValid = isTarget(current) && angleInSeeker(eye, look, current) >= 0;
        }
        int candidateId = -1;
        if (currentId < 0) {
            List<AirSeeker.Candidate> candidates = new ArrayList<>();
            double range = WeaponsConfig.airMissileLockRange;
            AxisAlignedBB search = host.getEntityBoundingBox().grow(range);
            for (Entity entity : host.world.getEntitiesWithinAABB(Entity.class, search, this::isTarget)) {
                double angle = angleInSeeker(eye, look, entity);
                if (angle >= 0) {
                    candidates.add(new AirSeeker.Candidate(entity.getEntityId(), angle, entity.getDistanceSq(eye.x, eye.y, eye.z)));
                }
            }
            AirSeeker.Candidate best = AirSeeker.pickBest(candidates);
            if (best != null) {
                candidateId = best.entityId;
            }
        }
        int holdTicks = Math.max(1, (int) Math.round(WeaponsConfig.airMissileLockSeconds * 20));
        tracker.tick(currentValid, candidateId, holdTicks);
        sync();
    }

    public void clear() {
        tracker.reset();
        sync();
    }

    private void sync() {
        int targetId = tracker.getTargetId();
        float progress = tracker.getProgress();
        if (targetId != sentTarget || Math.abs(progress - sentProgress) >= 0.05F
                || (progress == 0) != (sentProgress == 0) || (progress >= 1) != (sentProgress >= 1)) {
            sentTarget = targetId;
            sentProgress = progress;
            EntityDataManager manager = host.getDataManager();
            manager.set(targetKey, targetId);
            manager.set(progressKey, progress);
        }
        Entity entity = targetId >= 0 && WeaponsConfig.airMissileWarnTarget ? host.world.getEntityByID(targetId) : null;
        EntityPlayerMP warnee = entity == null ? null : StingerServer.warneeOf(entity);
        boolean locked = tracker.isLocked();
        int vehicleId = warnee == null ? -1 : entity.getEntityId();
        if (warned != null && (warned != warnee || warnedLocked != locked || warnedVehicle != vehicleId)
                && !warned.hasDisconnected()) {
            ModNetwork.CHANNEL.sendTo(LockWarningPacket.ended(warnedLocked, LockWarningPacket.STINGER, warnedVehicle, host.getEntityId()), warned);
        }
        if (warnee != null && (warnee != warned || locked != warnedLocked || vehicleId != warnedVehicle
                || warnee.ticksExisted % SEEKER_WARNING_INTERVAL == 0)) {
            ModNetwork.CHANNEL.sendTo(new LockWarningPacket(locked, locked ? SEEKER_LOCKED_WARN_SECONDS : progress, LockWarningPacket.STINGER, entity, host.getEntityId()), warnee);
        }
        warned = warnee;
        warnedLocked = locked;
        warnedVehicle = vehicleId;
    }

    private boolean isTarget(@Nullable Entity entity) {
        if (entity == null || entity == host || !entity.isEntityAlive() || entity.world != host.world || isRadarImmune(entity)) {
            return false;
        }
        boolean aircraft = Emp.isVehicle(entity) && !entity.onGround && !isGoingDown(entity);
        boolean sead = (entity instanceof EntitySamLauncher && !((EntitySamLauncher) entity).isEmpDisabled())
                || (entity instanceof EntityEmpStation && ((EntityEmpStation) entity).isActive());
        if (!aircraft && !sead) {
            return false;
        }
        if (Emp.spared(host.getOwner(), Emp.ownerOf(entity), WeaponsConfig.airMissileSpares)) {
            return false;
        }
        return !(AmmunitionConfig.flareBreakLock && aircraft && EntityFlare.hasNearbyFlare(host.world, entity, AmmunitionConfig.flareDecoyRadius));
    }

    private static boolean isGoingDown(Entity entity) {
        return entity instanceof VehicleEntity && ((VehicleEntity) entity).isShotDown();
    }

    /** True only for a vehicle whose type has {@code radarImmunity}. */
    public static boolean isRadarImmune(@Nullable Entity entity) {
        if (!(entity instanceof VehicleEntity)) {
            return false;
        }
        VehicleType type = ((VehicleEntity) entity).getVehicleType();
        return type != null && type.isRadarImmune();
    }

    private double angleInSeeker(Vec3d eye, Vec3d look, Entity target) {
        double angle = AirSeeker.angleInCone(look.x, look.y, look.z,
                target.posX - eye.x, target.posY + target.height / 2 - eye.y, target.posZ - eye.z,
                WeaponsConfig.airMissileLockRange, WeaponsConfig.airMissileLockConeDegrees);
        return angle >= 0 && ReconIntel.hasLineOfSight(host.world, eye, target) ? angle : -1;
    }
}
