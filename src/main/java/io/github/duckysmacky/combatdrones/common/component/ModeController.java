package io.github.duckysmacky.combatdrones.common.component;

import io.github.duckysmacky.combatdrones.common.config.ModConfig;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.github.duckysmacky.combatdrones.common.physics.FixedWingFlight;
import io.github.duckysmacky.combatdrones.common.rules.ModeSwitch;
import io.github.duckysmacky.combatdrones.server.system.PlannerServer;
import io.github.duckysmacky.combatdrones.server.system.RemoteSessions;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.EntityDataManager;

/** Manages dual-mode switching (primary Flight <-> secondary focus mode) and synced transition state. */
public final class ModeController {
    private final EntityAircraft host;
    private final DataParameter<Boolean> secondaryKey;
    private final DataParameter<Integer> readyTickKey;
    private final DataParameter<Integer> lengthKey;
    private final DataParameter<Boolean> targetKey;

    private final ModeSwitch state = new ModeSwitch();
    private double holdHeading;
    private double holdAltitude;
    private boolean autoLoiter;

    public ModeController(EntityAircraft host, DataParameter<Boolean> secondaryKey,
                          DataParameter<Integer> readyTickKey, DataParameter<Integer> lengthKey,
                          DataParameter<Boolean> targetKey) {
        this.host = host;
        this.secondaryKey = secondaryKey;
        this.readyTickKey = readyTickKey;
        this.lengthKey = lengthKey;
        this.targetKey = targetKey;
    }

    public boolean isSecondary() {
        return host.getDataManager().get(secondaryKey);
    }

    public boolean isSwitching() {
        return host.getDataManager().get(lengthKey) > 0;
    }

    public boolean isSwitchingToSecondary() {
        return isSwitching() && host.getDataManager().get(targetKey);
    }

    public float getProgress(float partialTicks) {
        EntityDataManager manager = host.getDataManager();
        return ModeSwitch.progress(manager.get(readyTickKey), manager.get(lengthKey),
                (int) host.world.getTotalWorldTime(), partialTicks);
    }

    public float getSecondsLeft(float partialTicks) {
        EntityDataManager manager = host.getDataManager();
        return ModeSwitch.secondsLeft(manager.get(readyTickKey), manager.get(lengthKey),
                (int) host.world.getTotalWorldTime(), partialTicks);
    }

    public float getDurationSeconds() {
        return host.getDataManager().get(lengthKey) / 20.0F;
    }

    public double getHoldHeading() {
        return holdHeading;
    }

    public double getHoldAltitude() {
        return holdAltitude;
    }

    public boolean isAutoLoiter() {
        return autoLoiter;
    }

    public void setAutoLoiter(boolean value) {
        this.autoLoiter = value;
    }

    public double restoreSpeed(double maxSpeed) {
        return state.restoreSpeed(maxSpeed);
    }

    public void setInitialMode(boolean secondary) {
        state.setMode(secondary);
        EntityDataManager manager = host.getDataManager();
        manager.set(secondaryKey, secondary);
        manager.set(lengthKey, 0);
        manager.set(readyTickKey, 0);
    }

    public static int durationTicks(VehicleType type) {
        if (type.getControlScheme() == VehicleType.ControlScheme.GIMBAL_OBSERVE) {
            return (int) Math.round(ModConfig.uavModeSwitchSeconds * 20);
        }
        if (type.hasDropBay()) {
            return (int) Math.round(ModConfig.bomberModeSwitchSeconds * 20);
        }
        return (int) Math.round(ModConfig.gunshipModeSwitchSeconds * 20);
    }

    public void requestToggle(EntityPlayerMP sender, boolean fromPlanner, FixedWingFlight.State flight, boolean blocked) {
        VehicleType type = host.getVehicleType();
        boolean allowed = RemoteSessions.controllerOf(host) == sender || (fromPlanner && sender.getUniqueID().equals(host.getOwner()));
        if (!allowed || type == null || !type.hasDualModes() || blocked || state.isSwitching()) {
            return;
        }
        boolean target = !isSecondary();
        holdHeading = flight.heading;
        holdAltitude = host.posY;
        int switchTicks = durationTicks(type);
        ModeSwitch.Event event = state.start(target, switchTicks, flight.speed);
        if (event == ModeSwitch.Event.INSTANT) {
            applyMidpoint(type, flight);
            clearSync();
        } else if (state.isSwitching()) {
            EntityDataManager manager = host.getDataManager();
            manager.set(targetKey, target);
            manager.set(lengthKey, switchTicks);
            manager.set(readyTickKey, (int) host.world.getTotalWorldTime() + switchTicks);
        }
        if (fromPlanner) {
            PlannerServer.refresh(sender, host.getEntityId());
        }
    }

    public void tick(VehicleType type, FixedWingFlight.State flight, boolean disabled) {
        if (!state.isSwitching()) {
            return;
        }
        if (disabled) {
            state.cancel();
            clearSync();
            return;
        }
        ModeSwitch.Event event = state.tick();
        if (event == ModeSwitch.Event.MIDPOINT) {
            applyMidpoint(type, flight);
        } else if (event == ModeSwitch.Event.FINISHED) {
            clearSync();
        } else if (event == ModeSwitch.Event.INSTANT) {
            applyMidpoint(type, flight);
            clearSync();
        }
    }

    private void applyMidpoint(VehicleType type, FixedWingFlight.State flight) {
        boolean secondary = state.isSecondary();
        host.getDataManager().set(secondaryKey, secondary);
        if (secondary) {
            if (type.getControlScheme() == VehicleType.ControlScheme.GUNNER
                    || type.getControlScheme() == VehicleType.ControlScheme.GIMBAL_OBSERVE) {
                host.ensureLoiterOrbit(type);
            }
        } else {
            double restored = state.restoreSpeed(type.getMaxSpeed());
            if (restored > 0) {
                flight.speed = restored;
            }
            holdHeading = flight.heading;
            holdAltitude = host.posY;
        }
    }

    private void clearSync() {
        EntityDataManager manager = host.getDataManager();
        manager.set(lengthKey, 0);
        manager.set(readyTickKey, 0);
    }

    public void write(NBTTagCompound compound) {
        compound.setBoolean("GunneryMode", isSecondary());
        compound.setBoolean("AutoLoiter", autoLoiter);
        compound.setDouble("SavedFlightSpeed", state.getSavedPrimarySpeed());
    }

    public void read(NBTTagCompound compound) {
        boolean secondary = compound.getBoolean("GunneryMode");
        state.setMode(secondary);
        host.getDataManager().set(secondaryKey, secondary);
        autoLoiter = compound.getBoolean("AutoLoiter");
        state.setSavedPrimarySpeed(compound.hasKey("SavedFlightSpeed") ? compound.getDouble("SavedFlightSpeed") : -1);
    }
}
