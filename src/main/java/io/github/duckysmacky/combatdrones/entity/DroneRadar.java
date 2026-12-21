package io.github.duckysmacky.combatdrones.entity;

import io.github.duckysmacky.combatdrones.config.ModConfig;
import io.github.duckysmacky.combatdrones.item.ItemDroneRadar;
import io.github.duckysmacky.combatdrones.network.ModNetwork;
import io.github.duckysmacky.combatdrones.network.RadarScanPacket;
import io.github.duckysmacky.combatdrones.type.DroneType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec2f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
        int interval = (int) Math.round(ModConfig.radarScanSeconds * 20);
        Scan last = SCANS.get(player);
        if (last != null && last.packet.dimension == player.dimension && player.ticksExisted - last.tick < interval) {
            if (open) {
                ModNetwork.CHANNEL.sendTo(last.packet.forOpen(), player);
            }
            return;
        }

        int size = ModConfig.radarSize;
        double half = size / 2.0;
        List<Vec2f> contacts = new ArrayList<>();
        for (Entity entity : player.world.loadedEntityList) {
            double x = entity.posX - player.posX;
            double z = entity.posZ - player.posZ;
            if (Math.abs(x) <= half && Math.abs(z) <= half && isVisible(entity)) {
                contacts.add(new Vec2f((float) x, (float) z));
                if (contacts.size() == RadarScanPacket.MAX_CONTACTS) {
                    break;
                }
            }
        }
        RadarScanPacket packet = new RadarScanPacket(open, player.dimension, player.posX, player.posZ, size, interval, contacts);
        SCANS.put(player, new Scan(player.ticksExisted, packet));
        ModNetwork.CHANNEL.sendTo(packet, player);
    }

    private static boolean isVisible(Entity entity) {
        boolean rocket = entity instanceof EntityRocket && ((EntityRocket) entity).getKind().hasRocketMotor();
        if (!entity.isEntityAlive() || !(Emp.isVehicle(entity) || rocket)
                || EntityRampUnit.hasRadarStealth(entity)) {
            return false;
        }
        DroneType type = entity instanceof EntityRampUnit ? ((EntityRampUnit) entity).getDroneType() : null;
        return type == null || type.getKind() != DroneType.Kind.PLANE
                || entity.posY - entity.world.getHeight(new BlockPos(entity)).getY() >= ModConfig.radarMinPlaneAltitude;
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
