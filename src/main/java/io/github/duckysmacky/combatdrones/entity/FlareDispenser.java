package io.github.duckysmacky.combatdrones.entity;

import io.github.duckysmacky.combatdrones.config.ModConfig;
import io.github.duckysmacky.combatdrones.network.EffectPacket;
import io.github.duckysmacky.combatdrones.physics.FlareDecoy;
import io.github.duckysmacky.combatdrones.type.DroneType;
import io.github.duckysmacky.combatdrones.type.Loadout;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;

import java.util.List;
import java.util.Random;

/**
 * Countermeasure flare dispenser for any plane with a 'flareCapacity' (the {@link DroneType.WeaponType#FLARE_POD}
 * station): runway loading, multi-burst dispensing, effects, HUD readouts and missile decoys need no per-plane code.
 */
final class FlareDispenser {
    private int programTicks;
    private int pulseTimer;
    private int pulseIndex;
    private int emptyFeedbackCooldown;

    boolean isDispensing() {
        return programTicks > 0;
    }

    /**
     * Attempts to start a continuous multi-burst flare program on {@code unit}. Consumes one Flare Cartridge from the
     * aircraft's {@code FLARE_POD} station and starts its cooldown. Returns true if a burst began.
     */
    boolean trigger(EntityRampUnit unit, DroneType type) {
        int station = type.stationOf(DroneType.WeaponType.FLARE_POD);
        if (station < 0 || programTicks > 0 || unit.isStationOnCooldown(station)) {
            return false;
        }
        Loadout loadout = unit.getLoadout();
        if (loadout.getAmmo(station) <= 0) {
            if (emptyFeedbackCooldown <= 0) {
                EntityPlayerMP controller = RemoteSessions.sessionPlayerOf(unit);
                if (controller != null) {
                    controller.sendStatusMessage(new TextComponentTranslation("message.combat_drones.fighter.no_flares"), true);
                    Feedback.deny(controller);
                }
                emptyFeedbackCooldown = 20;
            }
            return false;
        }
        loadout.setAmmo(station, loadout.getAmmo(station) - 1);
        unit.setLoadout(loadout);
        programTicks = Math.max(1, (int) Math.round(ModConfig.flareBurstDurationSeconds * 20));
        pulseTimer = 0;
        pulseIndex = 0;
        // Cooldown is measured between flare usages, at least the duration of the active burst itself
        double cooldownTicks = Math.max(programTicks, ModConfig.flareCooldownSeconds * 20);
        unit.beginStationCooldown(station, cooldownTicks);

        if (ModConfig.flareBreakLock) {
            EntityRocket.breakLocksOn(unit);
        }
        return true;
    }

    /** Advances an active flare burst by one tick, firing pulses every {@code flareBurstIntervalTicks} ticks. */
    void tick(EntityRampUnit unit, Vec3d planeVelocity) {
        if (emptyFeedbackCooldown > 0) {
            emptyFeedbackCooldown--;
        }
        if (programTicks <= 0) {
            return;
        }
        if (pulseTimer <= 0) {
            firePulse(unit, planeVelocity);
            pulseTimer = Math.max(1, ModConfig.flareBurstIntervalTicks);
        }
        pulseTimer--;
        if (--programTicks <= 0) {
            stop();
        }
    }

    void stop() {
        programTicks = 0;
        pulseTimer = 0;
    }

    private void firePulse(EntityRampUnit unit, Vec3d planeVelocity) {
        Random rand = unit.world.rand;
        Vec3d nose = Vec3d.fromPitchYaw(unit.rotationPitch, unit.rotationYaw);
        Vec3d right = nose.crossProduct(new Vec3d(0, 1, 0));
        right = right.lengthSquared() > 1.0E-6 ? right.normalize() : new Vec3d(1, 0, 0);
        Vec3d belly = new Vec3d(unit.posX, unit.posY + unit.height * 0.2, unit.posZ).subtract(nose.scale(unit.width * 0.4));
        int lifetime = (int) Math.round(ModConfig.flareLifetimeSeconds * 20);
        double speed = 0.44 + (pulseIndex % 2 == 0 ? 0.06 : -0.04);
        List<Vec3d> velocities = FlareDecoy.burstVelocities(planeVelocity, nose, ModConfig.flareBurstCount, speed);
        int count = velocities.size();
        double halfSpread = Math.max(0.4, unit.width * 0.34);
        for (int index = 0; index < count; index++) {
            double sideOffset = count == 1 ? (pulseIndex % 2 == 0 ? halfSpread * 0.7 : -halfSpread * 0.7)
                    : (-1.0 + 2.0 * index / (count - 1)) * halfSpread;
            Vec3d spawnAt = belly.add(right.scale(sideOffset));
            Vec3d jitter = new Vec3d((rand.nextDouble() - 0.5) * 0.08, (rand.nextDouble() - 0.5) * 0.05, (rand.nextDouble() - 0.5) * 0.08);
            unit.world.spawnEntity(new EntityFlare(unit.world, spawnAt, velocities.get(index).add(jitter), lifetime));
        }
        pulseIndex++;
        EffectPacket.flarePulse(unit.world, belly, nose);
    }
}
