package io.github.duckysmacky.combatdrones.server.system;

import io.github.duckysmacky.combatdrones.common.config.ItemsConfig;

import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityProjectile;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityHandFlownDrone;
import io.github.duckysmacky.combatdrones.common.util.Teams;
import io.github.duckysmacky.combatdrones.common.item.ItemDroneRadar;
import io.github.duckysmacky.combatdrones.common.network.ModNetwork;
import io.github.duckysmacky.combatdrones.common.network.toclient.RadarScanPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.RadarScanPacket.Affiliation;
import io.github.duckysmacky.combatdrones.common.network.toclient.RadarScanPacket.Contact;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;

import javax.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** Server-side snapshots for the handheld radar. */
public final class DroneRadar {
    private static final Map<EntityPlayerMP, Scan> SCANS = new WeakHashMap<>();

    private DroneRadar() {
    }

    public static void sendScan(EntityPlayerMP player, boolean open) {
        if (!player.isEntityAlive() || player.isSpectator() || !ItemDroneRadar.isHeldBy(player)) {
            return;
        }
        int interval = (int) Math.round(ItemsConfig.radarScanSeconds * 20);
        Scan last = SCANS.get(player);
        if (last != null && last.packet.dimension == player.dimension && player.ticksExisted - last.tick < interval) {
            if (open) {
                ModNetwork.CHANNEL.sendTo(last.packet.forOpen(), player);
            }
            return;
        }

        int size = ItemsConfig.radarSize;
        double half = size / 2.0;
        List<Contact> contacts = new ArrayList<>();
        for (Entity entity : player.world.loadedEntityList) {
            double x = entity.posX - player.posX;
            double z = entity.posZ - player.posZ;
            if (Math.abs(x) > half || Math.abs(z) > half || !entity.isEntityAlive()) {
                continue;
            }
            Contact contact = contactFor(player, entity, (float) x, (float) z);
            if (contact != null) {
                contacts.add(contact);
                if (contacts.size() == RadarScanPacket.MAX_CONTACTS) {
                    break;
                }
            }
        }
        RadarScanPacket packet = new RadarScanPacket(open, player.dimension, player.posX, player.posZ, size, interval, contacts);
        SCANS.put(player, new Scan(player.ticksExisted, packet));
        ModNetwork.CHANNEL.sendTo(packet, player);
    }

    @Nullable
    private static Contact contactFor(EntityPlayerMP player, Entity entity, float x, float z) {
        UUID owner = Emp.ownerOf(entity);
        Affiliation affiliation = player.getUniqueID().equals(owner) ? Affiliation.OWN
                : owner != null && Teams.isTeammate(owner, player) ? Affiliation.TEAM : Affiliation.ENEMY;
        String model;
        float heading = entity.rotationYaw;
        if (entity instanceof EntityProjectile) {
            EntityProjectile.Kind kind = ((EntityProjectile) entity).getKind();
            if (!kind.hasRocketMotor()) {
                return null;
            }
            model = kind.modelName();
            if (entity.motionX != 0 || entity.motionZ != 0) {
                heading = (float) Math.toDegrees(Math.atan2(-entity.motionX, entity.motionZ));
            }
        } else if (Emp.isVehicle(entity)) {
            VehicleType type = entity instanceof EntityAircraft ? ((EntityAircraft) entity).getVehicleType()
                    : ((EntityHandFlownDrone) entity).getVehicleType();
            if (type == null || hiddenByImmunity(type, affiliation) || fliesBelowRadar(entity, type)) {
                return null;
            }
            model = type.getId();
        } else {
            return null;
        }
        return new Contact(x, z, heading, model, affiliation);
    }

    static boolean hiddenByImmunity(VehicleType type, Affiliation affiliation) {
        return type.isRadarImmune() && affiliation == Affiliation.ENEMY;
    }

    private static boolean fliesBelowRadar(Entity entity, VehicleType type) {
        return type.getCategory() == VehicleType.Category.PLANE
                && entity.posY - entity.world.getHeight(new BlockPos(entity)).getY() < ItemsConfig.radarMinPlaneAltitude;
    }

    private static final class Scan {
        final int tick;
        final RadarScanPacket packet;

        Scan(int tick, RadarScanPacket packet) {
            this.tick = tick;
            this.packet = packet;
        }
    }
}
