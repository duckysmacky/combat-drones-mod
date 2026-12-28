package io.github.duckysmacky.combatdrones.server.system;


import io.github.duckysmacky.combatdrones.common.entity.base.EmpTarget;
import io.github.duckysmacky.combatdrones.common.entity.base.OwnedEntity;
import io.github.duckysmacky.combatdrones.common.entity.base.VehicleEntity;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityProjectile;
import io.github.duckysmacky.combatdrones.common.util.DamageEffects;
import io.github.duckysmacky.combatdrones.common.util.Teams;
import io.github.duckysmacky.combatdrones.common.util.VehicleExplosion;
import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.Fx;
import io.github.duckysmacky.combatdrones.common.config.ModConfig;
import io.github.duckysmacky.combatdrones.common.network.toclient.EffectPacket;
import io.github.duckysmacky.combatdrones.common.rules.FieldContact;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * EMP fields (the station's, the blast gadget's and the EMP Gun's): a launch ramp or runway the field touches can't
 * launch until it wears off (whatever onContact says). Every flying drone, ramp unit or missile whose hitbox touches
 * the sphere is either destroyed with a small blast (no warhead, bombs or fuel going off) or disabled for a while
 * (motors off, gliding down out of control, see {@code [state.emped]}), per the field's {@link Rules}. A kind that
 * {@code [state.emped]} leaves out is destroyed instead. A hand-flown drone sitting on the ground isn't flying and is
 * left alone. A Stinger missile is hit when it touches the field or its shooter does: destroyed, its warhead goes off
 * where it is; disabled, it stops homing and falls for good. A SAM Launcher's radar goes dark for disableSeconds
 * either way.
 */
public final class Emp {
    private Emp() {
    }

    /** One field's settings, from its config section. */
    public static final class Rules {
        final String spares;
        final boolean disable;
        final int disableTicks;
        final float destroyBlastPower;

        private Rules(String spares, String onContact, double disableSeconds, double destroyBlastPower) {
            this.spares = spares;
            this.disable = "disable".equals(onContact);
            this.disableTicks = (int) Math.round(disableSeconds * 20);
            this.destroyBlastPower = (float) destroyBlastPower;
        }

        public static Rules station() {
            return new Rules(ModConfig.stationSpares, ModConfig.stationOnContact, ModConfig.stationDisableSeconds, ModConfig.stationDestroyBlastPower);
        }

        public static Rules blast() {
            return new Rules(ModConfig.blastSpares, ModConfig.blastOnContact, ModConfig.blastDisableSeconds, ModConfig.blastDestroyBlastPower);
        }

        public static Rules gun() {
            return new Rules(ModConfig.gunSpares, ModConfig.gunOnContact, ModConfig.gunDisableSeconds, ModConfig.gunDestroyBlastPower);
        }
    }

    /** Server, every tick a field is up. */
    public static void fry(World world, Vec3d centre, double radius, @Nullable UUID fieldOwner, Rules rules) {
        AxisAlignedBB reach = new AxisAlignedBB(centre.x, centre.y, centre.z, centre.x, centre.y, centre.z).grow(radius + 4);
        List<UUID> shooters = new ArrayList<>();
        for (Entity entity : world.getEntitiesWithinAABB(Entity.class, reach, entity -> entity != null && !entity.isDead
                && ((entity instanceof EmpTarget && ((EmpTarget) entity).canBeEmped()) || entity instanceof EntityPlayer))) {
            AxisAlignedBB box = entity.getEntityBoundingBox();
            if (!FieldContact.touches(centre.x, centre.y, centre.z, radius, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ)
                    || spared(fieldOwner, ownerOf(entity), rules.spares)) {
                continue;
            }
            if (entity instanceof EntityPlayer) {
                shooters.add(entity.getUniqueID());
                continue;
            }
            EmpTarget target = (EmpTarget) entity;
            if (!target.isEmpVehicle()) {
                if (entity instanceof EntityProjectile) {
                    zapMissile((EntityProjectile) entity, rules);
                } else {
                    if (!target.isEmpDisabled()) {
                        float size = (float) Math.max(box.maxX - box.minX, Math.max(box.maxZ - box.minZ, entity.height));
                        EffectPacket.empZap(world, new Vec3d(entity.posX, entity.posY + entity.height / 2, entity.posZ), size);
                    }
                    target.empDisable(rules.disableTicks);
                }
                continue;
            }
            VehicleEntity vehicle = (VehicleEntity) entity;
            boolean fresh = !vehicle.isEmpDisabled();
            VehicleType type = vehicle.getVehicleType();
            boolean disable = rules.disable && type != null && ModConfig.isEmpedEnabled(type.getCategory());
            if (!disable || fresh) {
                EffectPacket.empZap(world, new Vec3d(entity.posX, entity.posY + entity.height / 2, entity.posZ), Math.max(entity.width, entity.height));
            }
            if (disable) {
                vehicle.empDisable(rules.disableTicks);
            } else {
                vehicle.empDestroy(rules.destroyBlastPower);
            }
        }
        // A shooter in the field: their Stinger missiles in flight go with them, wherever they are
        if (!shooters.isEmpty()) {
            for (EntityProjectile missile : world.getEntities(EntityProjectile.class, entity -> ((EntityProjectile) entity).getKind() == EntityProjectile.Kind.STINGER && !entity.isDead
                    && shooters.contains(((EntityProjectile) entity).getOwner()))) {
                zapMissile(missile, rules);
            }
        }
    }

    /** A Stinger missile the field (or its shooter's) reached: set off where it is, or knocked out for good. */
    private static void zapMissile(EntityProjectile missile, Rules rules) {
        if (!rules.disable || !missile.isEmpDisabled()) {
            EffectPacket.empZap(missile.world, missile.getPositionVector(), 1.0F);
        }
        if (rules.disable) {
            missile.empDisable();
        } else {
            missile.empDestroy();
        }
    }

    /** Server: a vehicle gone to an EMP, already removed: a small blast, or with none, a wreck. */
    public static void fizzle(Entity vehicle, @Nullable EntityLivingBase blame, float power) {
        if (power > 0) {
            VehicleExplosion.detonate((WorldServer) vehicle.world, vehicle, blame, vehicle.posX, vehicle.posY + vehicle.height / 2, vehicle.posZ, power);
        } else {
            DamageEffects.wreck(vehicle);
        }
    }

    /** Client: an arc snapping somewhere over a disabled vehicle. */
    public static void crackle(Entity vehicle) {
        // Spread over the hitbox, so a long runway sparks along its whole length
        AxisAlignedBB box = vehicle.getEntityBoundingBox();
        double spanX = box.maxX - box.minX;
        double spanZ = box.maxZ - box.minZ;
        CombatDrones.proxy.fx(vehicle.world, Fx.ARC, vehicle.posX + (vehicle.world.rand.nextDouble() - 0.5) * spanX,
                vehicle.posY + vehicle.world.rand.nextDouble() * vehicle.height, vehicle.posZ + (vehicle.world.rand.nextDouble() - 0.5) * spanZ,
                0, 0, 0, 0.3F + (float) Math.min(Math.max(vehicle.width, vehicle.height), 4) * 0.2F);
    }

    /** Something flying: an aircraft, missile, or hand-flown drone off the ground. */
    public static boolean isVehicle(Entity entity) {
        return entity instanceof EmpTarget && ((EmpTarget) entity).isEmpVehicle() && ((EmpTarget) entity).canBeEmped();
    }

    @Nullable
    public static UUID ownerOf(Entity entity) {
        if (entity instanceof OwnedEntity) {
            return ((OwnedEntity) entity).getOwner();
        }
        if (entity instanceof EmpTarget) {
            return ((EmpTarget) entity).getOwner();
        }
        if (entity instanceof EntityPlayer) {
            return entity.getUniqueID();
        }
        return null;
    }

    public static boolean spared(@Nullable UUID fieldOwner, @Nullable UUID vehicleOwner, String spares) {
        if (fieldOwner == null || vehicleOwner == null || "none".equals(spares)) {
            return false;
        }
        return "team".equals(spares) ? Teams.isTeammate(fieldOwner, vehicleOwner) : fieldOwner.equals(vehicleOwner);
    }
}
