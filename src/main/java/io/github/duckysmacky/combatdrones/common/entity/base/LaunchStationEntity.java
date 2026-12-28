package io.github.duckysmacky.combatdrones.common.entity.base;

import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.data.VehicleTypes;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.world.World;

import javax.annotation.Nullable;

/** Base for stations that hold one fuelled vehicle ready to launch (ramps, runways, missile pad). */
public abstract class LaunchStationEntity extends StationEntity {
    private static final DataParameter<String> HELD_TYPE = EntityDataManager.createKey(LaunchStationEntity.class, DataSerializers.STRING);
    private static final DataParameter<Float> FUEL_FRACTION = EntityDataManager.createKey(LaunchStationEntity.class, DataSerializers.FLOAT);

    protected double fuel;

    public LaunchStationEntity(World world) {
        super(world);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(HELD_TYPE, "");
        dataManager.register(FUEL_FRACTION, 0.0F);
    }

    protected final String getHeldTypeId() {
        return dataManager.get(HELD_TYPE);
    }

    protected final void setHeldTypeId(String id) {
        dataManager.set(HELD_TYPE, id);
    }

    @Nullable
    public final VehicleType getHeldType() {
        String id = getHeldTypeId();
        return id.isEmpty() ? null : VehicleTypes.get(id);
    }

    public boolean isLoaded() {
        return getHeldType() != null;
    }

    public double getFuel() {
        return fuel;
    }

    public float getFuelFraction() {
        return dataManager.get(FUEL_FRACTION);
    }

    protected final void setFuel(double value) {
        fuel = value;
        VehicleType type = getHeldType();
        dataManager.set(FUEL_FRACTION, type == null ? 0.0F : (float) Math.min(1.0, value / type.getBatteryOrFuelCapacity()));
    }

    protected void clearHeldUnit() {
        setHeldTypeId("");
        setFuel(0);
    }
}
