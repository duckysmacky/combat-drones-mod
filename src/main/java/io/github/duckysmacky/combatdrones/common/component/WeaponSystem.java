package io.github.duckysmacky.combatdrones.common.component;

import io.github.duckysmacky.combatdrones.common.config.AmmunitionConfig;
import io.github.duckysmacky.combatdrones.common.config.WeaponsConfig;
import io.github.duckysmacky.combatdrones.common.data.AerialBombType;
import io.github.duckysmacky.combatdrones.common.data.CargoCrate;
import io.github.duckysmacky.combatdrones.common.data.Loadout;
import io.github.duckysmacky.combatdrones.common.data.RocketType;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityBomb;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityCargoCrate;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityProjectile;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.github.duckysmacky.combatdrones.common.network.ModNetwork;
import io.github.duckysmacky.combatdrones.common.network.toclient.EffectPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.GunFirePacket;
import io.github.duckysmacky.combatdrones.common.physics.FixedWingFlight;
import io.github.duckysmacky.combatdrones.common.physics.Route;
import io.github.duckysmacky.combatdrones.common.physics.RouteAutopilot;
import io.github.duckysmacky.combatdrones.common.registry.ModSounds;
import io.github.duckysmacky.combatdrones.common.util.Feedback;
import io.github.duckysmacky.combatdrones.common.util.Raytrace;
import io.github.duckysmacky.combatdrones.server.system.RemoteSessions;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.EntityDamageSourceIndirect;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fml.common.network.NetworkRegistry;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** Manages an aircraft's offensive weapon stations, cooldowns, ammo firing, bomb/crate drops, and carpet runs. */
public final class WeaponSystem {
    private final EntityAircraft host;
    private final List<DataParameter<Integer>> cooldownReadyTick;
    private final List<DataParameter<Integer>> cooldownLength;

    private final double[] cooldown = new double[Loadout.STATIONS];
    private double bombRun;
    private double bombRunHeading;
    private Route.Waypoint bombRunWaypoint;
    private double bombRunTimer;
    public List<CargoCrate> crates = new ArrayList<>();

    public WeaponSystem(EntityAircraft host, List<DataParameter<Integer>> cooldownReadyTick, List<DataParameter<Integer>> cooldownLength) {
        this.host = host;
        this.cooldownReadyTick = cooldownReadyTick;
        this.cooldownLength = cooldownLength;
    }

    public void tickCooldowns() {
        for (int station = 0; station < Loadout.STATIONS; station++) {
            if (cooldown[station] > 0) {
                cooldown[station] -= 1; // may dip just below 0; the next shot keeps that remainder
            }
        }
    }

    public boolean isStationOnCooldown(int station) {
        return station >= 0 && station < Loadout.STATIONS && cooldown[station] > 0;
    }

    public void startCooldown(int station, double ticks) {
        cooldown[station] += ticks;
        int length = (int) Math.ceil(cooldown[station]);
        EntityDataManager manager = host.getDataManager();
        manager.set(cooldownLength.get(station), length);
        manager.set(cooldownReadyTick.get(station), (int) host.world.getTotalWorldTime() + length);
    }

    public float getCooldownLeft(int station) {
        EntityDataManager manager = host.getDataManager();
        int length = manager.get(cooldownLength.get(station));
        int remaining = manager.get(cooldownReadyTick.get(station)) - (int) host.world.getTotalWorldTime();
        return length <= 0 || remaining <= 0 ? 0 : Math.min(1, remaining / (float) length);
    }

    public int getCooldownTicks(int station) {
        return Math.max(0, (int) Math.ceil(cooldown[station]));
    }

    public int getCooldownLength(int station) {
        return host.getDataManager().get(cooldownLength.get(station));
    }

    public boolean isBombRunActive() {
        return bombRun > 0;
    }

    public void resetBombRun() {
        bombRun = 0;
    }

    public void passDropPoint(VehicleType type, Route route, int index, double heading) {
        Route.Waypoint waypoint = route.get(index);
        if (!waypoint.isDrop() || !type.hasDropBay()) {
            return;
        }
        if (waypoint.dropLength == 0) {
            dropFromBay(type);
            return;
        }
        bombRun = waypoint.dropLength;
        bombRunWaypoint = waypoint;
        bombRunTimer = 0;
        bombRunHeading = heading;
        if (index > 0) {
            Route.Waypoint from = route.get(index - 1);
            bombRunHeading = Math.toDegrees(Math.atan2(-(waypoint.x - from.x), waypoint.z - from.z));
        }
    }

    public FixedWingFlight.Controls flyBombRun(VehicleType type, FixedWingFlight.State flight, FixedWingFlight.Params params,
                                               double launchY, double terrainFloor, boolean hasFuel) {
        bombRun -= flight.speed;
        if (--bombRunTimer <= 0) {
            if (!dropFromBay(type)) {
                bombRun = 0;
            }
            bombRunTimer += carpetIntervalTicks(type, host.getLoadout());
        }
        return RouteAutopilot.holdCourse(flight, bombRunHeading, Math.max(launchY + bombRunWaypoint.altitude, terrainFloor),
                bombRunWaypoint.speed.fraction, params, hasFuel);
    }

    public static double carpetIntervalTicks(VehicleType type, Loadout loadout) {
        return type.getCarpetIntervalTicks(loadout);
    }

    public boolean dropFromBay(VehicleType type) {
        int station = type.dropBayStation();
        Loadout loadout = host.getLoadout();
        if (type.getCrateCapacity() > 0) {
            if (loadout.getCrates().isEmpty()) {
                return false;
            }
            CargoCrate crate = loadout.takeCrate(0);
            host.setLoadout(loadout);
            releaseCrate(crate);
            return true;
        }
        if (station < 0 || loadout.getAmmo(station) <= 0) {
            return false;
        }
        loadout.setAmmo(station, loadout.getAmmo(station) - 1);
        host.setLoadout(loadout);
        releaseBomb(loadout.getBombKind());
        return true;
    }

    public void fire(VehicleType type, int station, Vec3d aim, boolean inheritVelocity,
                     FixedWingFlight.State flight, AirSeekerComponent seeker, @Nullable EntityLivingBase blame) {
        Loadout loadout = host.getLoadout();
        VehicleType.WeaponType weapon = type.getWeapon(station);
        if (weapon == VehicleType.WeaponType.NONE || weapon.isCountermeasure() || cooldown[station] > 0 || loadout.getAmmo(station) <= 0) {
            return;
        }
        if (weapon == VehicleType.WeaponType.AIR_MISSILE) {
            Entity lockedTarget = seeker.consumeLockedTargetForFire();
            if (lockedTarget == null && !WeaponsConfig.airMissileAllowDumbFire) {
                if (seeker.tryNotifyNoLock()) {
                    EntityPlayerMP controller = RemoteSessions.controllerOf(host);
                    if (controller != null) {
                        controller.sendStatusMessage(new TextComponentTranslation("message.combat_drones.fighter.no_lock"), true);
                        Feedback.deny(controller);
                    }
                }
                return;
            }
            loadout.setAmmo(station, loadout.getAmmo(station) - 1);
            host.setLoadout(loadout);
            startCooldown(station, type.getWeaponCooldownTicks(station, loadout));
            Vec3d right = aim.crossProduct(new Vec3d(0, 1, 0));
            right = right.lengthSquared() > 1.0E-6 ? right.normalize() : new Vec3d(1, 0, 0);
            double side = (loadout.getAmmo(station) % 2 == 0 ? 1.0 : -1.0) * (host.width * 0.65);
            Vec3d muzzle = new Vec3d(host.posX, host.posY + host.height * 0.35, host.posZ)
                    .add(aim.scale(Math.max(1.2, host.width * 0.8))).add(right.scale(side));
            Vec3d carried = inheritVelocity ? new Vec3d(flight.velocity.x, flight.velocity.y, flight.velocity.z) : Vec3d.ZERO;
            Vec3d velocity = aim.scale(AmmunitionConfig.airMissileSpeed).add(carried);
            host.world.spawnEntity(new EntityProjectile(host.world, host, host.getOwner(), muzzle, velocity, EntityProjectile.Kind.AIR_MISSILE,
                    (float) AmmunitionConfig.airMissileBlastPower, (float) AmmunitionConfig.airMissileDamage)
                    .home(lockedTarget, AmmunitionConfig.airMissileTurnDegreesPerTick, (int) Math.round(AmmunitionConfig.airMissileFuelSeconds * 20)));
            host.world.playSound(null, host.posX, host.posY, host.posZ, ModSounds.WEAPON_AIR_MISSILE, SoundCategory.NEUTRAL, 4.5F, 1.0F);
            EffectPacket.stingerLaunch(host.world, muzzle, aim);
            seeker.clear();
            return;
        }
        if (station == type.dropBayStation()) {
            startCooldown(station, type.getWeaponCooldownTicks(station, loadout));
            dropFromBay(type);
            return;
        }
        loadout.setAmmo(station, loadout.getAmmo(station) - 1);
        host.setLoadout(loadout);
        Vec3d muzzle = new Vec3d(host.posX, host.posY + host.height / 2, host.posZ).add(aim.scale(Math.max(1.2, host.width)));
        Vec3d carried = inheritVelocity ? new Vec3d(flight.velocity.x, flight.velocity.y, flight.velocity.z) : Vec3d.ZERO;
        if (weapon == VehicleType.WeaponType.ROCKET_POD) {
            startCooldown(station, type.getWeaponCooldownTicks(station, loadout));
            RocketType kind = loadout.getRocketKind();
            Vec3d velocity = aim.scale(WeaponsConfig.rocketSpeed).add(carried);
            host.world.spawnEntity(new EntityProjectile(host.world, host, host.getOwner(), muzzle, velocity,
                    kind == RocketType.HEAVY ? EntityProjectile.Kind.HEAVY_ROCKET : EntityProjectile.Kind.ROCKET, (float) kind.getBlastPower(), 0));
            host.world.playSound(null, host.posX, host.posY, host.posZ, ModSounds.WEAPON_ROCKET, SoundCategory.NEUTRAL, 4.5F, kind == RocketType.HEAVY ? 0.8F : 1.0F);
        } else if (weapon == VehicleType.WeaponType.CANNON) {
            startCooldown(station, type.getWeaponCooldownTicks(station, loadout));
            Vec3d velocity = spread(aim, WeaponsConfig.cannonSpread).scale(AmmunitionConfig.cannonShellSpeed).add(carried);
            host.world.spawnEntity(new EntityProjectile(host.world, host, host.getOwner(), muzzle, velocity, EntityProjectile.Kind.CANNON_SHELL,
                    (float) AmmunitionConfig.cannonShellBlastPower, (float) AmmunitionConfig.cannonShellDamage));
            EffectPacket.gunShot(host.world, host.getPositionVector(), false);
        } else if (weapon == VehicleType.WeaponType.HOWITZER) {
            startCooldown(station, type.getWeaponCooldownTicks(station, loadout));
            Vec3d velocity = spread(aim, WeaponsConfig.howitzerSpread).scale(AmmunitionConfig.howitzerShellSpeed).add(carried);
            host.world.spawnEntity(new EntityProjectile(host.world, host, host.getOwner(), muzzle, velocity, EntityProjectile.Kind.HOWITZER_SHELL,
                    (float) AmmunitionConfig.howitzerShellBlastPower, (float) AmmunitionConfig.howitzerShellDamage));
            EffectPacket.gunShot(host.world, host.getPositionVector(), true);
        } else {
            startCooldown(station, type.getWeaponCooldownTicks(station, loadout));
            fireRound(muzzle, aim, blame);
        }
    }

    private void releaseBomb(AerialBombType kind) {
        host.world.spawnEntity(new EntityBomb(host.world, kind, host.posX, host.releaseY(), host.posZ,
                host.velocityX(), host.velocityY(), host.velocityZ(), host.getOwner(), host));
        host.world.playSound(null, host.posX, host.posY, host.posZ, ModSounds.BOMBER_RELEASE, SoundCategory.NEUTRAL,
                3.0F, 0.95F + host.world.rand.nextFloat() * 0.1F);
    }

    private void releaseCrate(CargoCrate crate) {
        EntityCargoCrate dropped = new EntityCargoCrate(host.world, crate, host.posX, host.releaseY(), host.posZ, host.rotationYaw);
        if (!host.world.getCollisionBoxes(dropped, dropped.getEntityBoundingBox()).isEmpty()) {
            dropped.setPosition(host.posX, host.posY, host.posZ);
        }
        dropped.parachute(host.velocityX(), host.velocityY(), host.velocityZ());
        host.world.spawnEntity(dropped);
        host.world.playSound(null, host.posX, host.posY, host.posZ, SoundEvents.BLOCK_PISTON_EXTEND, SoundCategory.NEUTRAL, 3.0F, 0.6F);
    }

    private void fireRound(Vec3d muzzle, Vec3d aim, @Nullable EntityLivingBase blame) {
        Vec3d end = muzzle.add(spread(aim, WeaponsConfig.gunSpread).scale(WeaponsConfig.gunRange));
        RayTraceResult hit = Raytrace.firstResult(host.world, muzzle, end, host, WeaponsConfig.gunHitMargin);
        if (hit != null && hit.entityHit != null) {
            if (hit.entityHit instanceof EntityLivingBase) {
                hit.entityHit.hurtResistantTime = 0;
            }
            hit.entityHit.attackEntityFrom(new EntityDamageSourceIndirect("combat_drones.gunfire", host, blame).setProjectile(),
                    (float) AmmunitionConfig.rifleRoundDamage);
        }
        Vec3d impact = hit != null ? hit.hitVec : end;
        ModNetwork.CHANNEL.sendToAllAround(new GunFirePacket(muzzle, impact, hit != null, host.getEntityId()),
                new NetworkRegistry.TargetPoint(host.world.provider.getDimension(), host.posX, host.posY, host.posZ, 160));
        host.world.playSound(null, host.posX, host.posY, host.posZ, ModSounds.WEAPON_GUN, SoundCategory.NEUTRAL,
                4.5F, 0.9F + host.world.rand.nextFloat() * 0.2F);
    }

    private Vec3d spread(Vec3d aim, double degrees) {
        float pitch = (float) Math.toDegrees(-Math.asin(MathHelper.clamp(aim.y, -1, 1)));
        float yaw = (float) Math.toDegrees(Math.atan2(-aim.x, aim.z));
        return Vec3d.fromPitchYaw(
                pitch + (float) (host.world.rand.nextGaussian() * degrees / 2),
                yaw + (float) (host.world.rand.nextGaussian() * degrees / 2));
    }
}
