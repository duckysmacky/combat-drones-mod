package io.github.duckysmacky.combatdrones.client.cache;


import io.github.duckysmacky.combatdrones.client.input.PilotController;
import io.github.duckysmacky.combatdrones.client.input.RemoteController;
import io.github.duckysmacky.combatdrones.client.gui.hud.UiSounds;
import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.registry.ModSounds;
import io.github.duckysmacky.combatdrones.common.network.toclient.IntelPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.LockWarningPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.relauncher.Side;

import javax.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What this player's (or their team's) recon UAVs track, as last sent by the server: tracking dots and lock-ons for the
 * planner map and the in-world markers, plus the lock-on progress in the UAV or Recon Drone camera.
 */
@Mod.EventBusSubscriber(modid = CombatDrones.MOD_ID, value = Side.CLIENT)
public final class ClientIntel {
    private static List<IntelPacket.Entry> marks = Collections.emptyList();
    private static long marksReceived;
    /** Lock-on progress from the UAV or Recon Drone camera, 0..1 (0 = no attempt, 1 = just locked on). */
    private static float lockProgress;
    /** Ticks to the next lock-on beep. */
    private static int beepDelay;
    /** Lock-on beeps speed up from this many ticks apart to MIN_BEEP_TICKS as the lock builds. */
    private static final int MAX_BEEP_TICKS = 10;
    private static final int MIN_BEEP_TICKS = 2;
    /** Lock-ons on this player or on one of their aircraft, one per launcher and target (see {@link #key}), oldest first. */
    private static final Map<Long, Warning> warnings = new LinkedHashMap<>();
    /** The vehicle id of a lock-on on the player themself. */
    public static final int SELF = -1;
    private static int warningBeepDelay;
    /** How long a "being locked" warning outlives its last update, in case the end never arrives. */
    private static final long WARNING_TIMEOUT_MILLIS = 600;
    /** When the Pilot Detector dot on this player's stand-in body runs out (ms), or 0. Apart from lock-ons, so neither clears the other. */
    private static long scannedUntil;
    /** Pilots found by Pilot Detector scans (own or a teammate's), each until its time runs out (ms). */
    private static final List<IntelPacket.Entry> detections = new ArrayList<>();
    private static final List<Long> detectionsUntil = new ArrayList<>();

    private ClientIntel() {
    }

    public static List<IntelPacket.Entry> getMarks() {
        return marks;
    }

    public static void set(List<IntelPacket.Entry> newMarks) {
        marks = newMarks;
        marksReceived = Minecraft.getSystemTime();
    }

    /** Pilot Detector dots still up (live: drawn on the body where this client has it). */
    public static List<IntelPacket.Entry> getDetections() {
        long now = Minecraft.getSystemTime();
        Iterator<Long> until = detectionsUntil.iterator();
        Iterator<IntelPacket.Entry> entry = detections.iterator();
        while (until.hasNext()) {
            entry.next();
            if (until.next() <= now) {
                until.remove();
                entry.remove();
            }
        }
        return detections;
    }

    /** A scan's finds: a dot each for {@code ticks}, replacing an older dot on the same body. A beep if this player found someone. */
    public static void addDetections(List<IntelPacket.Entry> found, int ticks, boolean own) {
        long until = Minecraft.getSystemTime() + ticks * 50L;
        for (IntelPacket.Entry entry : found) {
            for (int index = detections.size() - 1; index >= 0; index--) {
                if (detections.get(index).entityId == entry.entityId) {
                    detections.remove(index);
                    detectionsUntil.remove(index);
                }
            }
            detections.add(entry);
            detectionsUntil.add(until);
        }
        if (own && !found.isEmpty()) {
            Minecraft.getMinecraft().getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(ModSounds.DETECTOR_CONTACT, 1.0F));
        }
    }

    /** Milliseconds left on a lock-on mark, counting down from when the server sent it. */
    public static long millisLeft(IntelPacket.Entry mark) {
        return Math.max(0, mark.ticksLeft * 50L - (Minecraft.getSystemTime() - marksReceived));
    }

    public static float getLockProgress() {
        return inCamera() ? lockProgress : 0;
    }

    /** Watching a remote unit's camera or flying an FPV drone: where a lock-on can run. */
    private static boolean inCamera() {
        return RemoteController.getUnit() != null || PilotController.getPilotedDrone() != null;
    }

    public static void setLockProgress(float progress) {
        boolean inCamera = inCamera();
        if (progress >= 1 && lockProgress < 1) {
            Minecraft.getMinecraft().getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(ModSounds.DRONE_BEEP, 1.8F));
        } else if (progress <= 0 && lockProgress > 0 && lockProgress < 1 && inCamera) {
            // An attempt that ended without locking on
            UiSounds.play(UiSounds.LOCK_LOST);
        } else if (progress > 0 && lockProgress <= 0) {
            beepDelay = 0;
        }
        lockProgress = progress;
    }

    /**
     * From the server: a lock-on on this player or one of their aircraft ({@code vehicleId}, or {@link #SELF}) is building
     * ({@code locked} false) or holds ({@code locked} true), by the launcher {@code launcherId}.
     */
    public static void setWarning(boolean locked, float value, int source, int vehicleId, String vehicleType, int launcherId) {
        long now = Minecraft.getSystemTime();
        if (source == LockWarningPacket.DETECTOR) {
            scannedUntil = value > 0 ? Math.max(scannedUntil, now + (long) (value * 1000)) : 0;
            return;
        }
        long key = key(launcherId, vehicleId);
        Warning warning = warnings.get(key);
        if (warning == null) {
            if (value <= 0) {
                return;
            }
            warning = new Warning(vehicleId);
            warnings.put(key, warning);
        }
        if (value > 0) {
            warning.source = source;
            if (!vehicleType.isEmpty()) {
                warning.vehicleType = vehicleType;
            }
        }
        if (locked) {
            if (value > 0 && now >= warning.lockedUntil) {
                Minecraft.getMinecraft().getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(ModSounds.DRONE_BEEP, 0.6F));
            }
            warning.lockedUntil = value > 0 ? now + (long) (value * 1000) : 0;
        } else {
            warning.progress = value;
            warning.progressUntil = value > 0 ? now + WARNING_TIMEOUT_MILLIS : 0;
        }
    }

    /** Lock-on warnings up now, oldest first. */
    public static List<Warning> getWarnings() {
        warnings.values().removeIf(warning -> !warning.isActive());
        return new ArrayList<>(warnings.values());
    }

    /** The most urgent warning up on the aircraft {@code vehicleId} (a lock that holds over one building), or null. */
    @Nullable
    public static Warning getWarning(int vehicleId) {
        Warning worst = null;
        for (Warning warning : warnings.values()) {
            if (warning.vehicleId == vehicleId && warning.isActive()
                    && (worst == null || warning.getLockedMillisLeft() > 0 && worst.getLockedMillisLeft() <= 0)) {
                worst = warning;
            }
        }
        return worst;
    }

    private static long key(int launcherId, int vehicleId) {
        return (long) launcherId << 32 | vehicleId & 0xFFFFFFFFL;
    }

    /** Milliseconds left on the Pilot Detector dot on this player's stand-in body, or 0. */
    public static long getScannedMillisLeft() {
        return Math.max(0, scannedUntil - Minecraft.getSystemTime());
    }

    /** A new camera session: no attempt carried over from the last one. */
    public static void resetLock() {
        lockProgress = 0;
    }

    /** While a lock-on builds: ticks that climb in pitch and come faster and faster. */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (getLockProgress() > 0 && lockProgress < 1 && --beepDelay <= 0) {
            UiSounds.play(UiSounds.LOCK_TICK, 0.8F + lockProgress * 0.6F);
            beepDelay = beepTicks(lockProgress);
        }
        float building = 0;
        boolean missileLocked = false;
        for (Warning warning : getWarnings()) {
            building = Math.max(building, warning.getProgress());
            missileLocked |= warning.isMissile() && warning.getLockedMillisLeft() > 0;
        }
        // Being locked on: lower, harsher ticks, the same quickening
        if (building > 0 && --warningBeepDelay <= 0) {
            UiSounds.play(UiSounds.DENY, 0.7F + building * 0.4F);
            warningBeepDelay = beepTicks(building);
        }
        // A missile launcher locked on their aircraft: a fast, steady alarm for as long as it holds
        if (missileLocked && --warningBeepDelay <= 0) {
            UiSounds.play(UiSounds.DENY, 1.3F);
            warningBeepDelay = 3;
        }
    }

    private static int beepTicks(float progress) {
        return Math.round(MAX_BEEP_TICKS - (MAX_BEEP_TICKS - MIN_BEEP_TICKS) * progress);
    }

    @SubscribeEvent
    public static void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        marks = Collections.emptyList();
        scannedUntil = 0;
        detections.clear();
        detectionsUntil.clear();
        lockProgress = 0;
        warnings.clear();
    }

    /** One lock-on warning: on the player ({@link #SELF}) or on one of their aircraft. */
    public static final class Warning {
        public final int vehicleId;
        /** The aircraft's type id, empty for {@link #SELF}. */
        public String vehicleType = "";
        private int source;
        private float progress;
        private long progressUntil;
        private long lockedUntil;

        private Warning(int vehicleId) {
            this.vehicleId = vehicleId;
        }

        /** Progress of a lock-on still building, or 0. */
        public float getProgress() {
            return Minecraft.getSystemTime() < progressUntil ? progress : 0;
        }

        /** Milliseconds left on a lock-on that holds (or a missile on its way), or 0. */
        public long getLockedMillisLeft() {
            return Math.max(0, lockedUntil - Minecraft.getSystemTime());
        }

        /** A Stinger, SAM or fighter after the aircraft, rather than a UAV or Recon Drone after the player. */
        public boolean isMissile() {
            return source == LockWarningPacket.STINGER;
        }

        public boolean isReconDrone() {
            return source == LockWarningPacket.RECON_DRONE;
        }

        boolean isActive() {
            return getProgress() > 0 || getLockedMillisLeft() > 0;
        }
    }
}
