package io.github.duckysmacky.combatdrones.common.entity.base;

import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.data.VehicleTypes;
import io.github.duckysmacky.combatdrones.common.world.ChunkAnchor;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeChunkManager;

import javax.annotation.Nullable;

/** Base for owned, chunk-loading, EMP-eligible vehicles (hand-flown drones, aircraft, cruise missile). */
public abstract class VehicleEntity extends OwnedEntity implements ChunkAnchor.Holder, EmpTarget {
    private static final DataParameter<String> TYPE_ID = EntityDataManager.createKey(VehicleEntity.class, DataSerializers.STRING);
    private static final DataParameter<Byte> STATE = EntityDataManager.createKey(VehicleEntity.class, DataSerializers.BYTE);

    protected final ChunkAnchor anchor = new ChunkAnchor(this);
    protected int empTicks;
    /** Client: ticks left on the red hit flash. */
    public int hitFlashTicks;

    public VehicleEntity(World world) {
        super(world);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(TYPE_ID, "");
        dataManager.register(STATE, (byte) VehicleState.FLYING.ordinal());
    }

    protected final void setTypeId(String id) {
        dataManager.set(TYPE_ID, id);
    }

    protected final String getTypeId() {
        return dataManager.get(TYPE_ID);
    }

    @Nullable
    public VehicleType getVehicleType() {
        String id = getTypeId();
        return id.isEmpty() ? null : VehicleTypes.get(id);
    }

    public VehicleState getState() {
        int ordinal = dataManager.get(STATE) & 0xFF;
        VehicleState[] states = VehicleState.values();
        return ordinal < states.length ? states[ordinal] : VehicleState.FLYING;
    }

    protected final void setState(VehicleState state) {
        dataManager.set(STATE, (byte) state.ordinal());
    }

    public boolean isShotDown() {
        return getState() == VehicleState.SHOT_DOWN;
    }

    @Override
    public boolean isEmpDisabled() {
        return getState() == VehicleState.EMPED;
    }

    public boolean isDisabled() {
        return getState() != VehicleState.FLYING;
    }

    @Override
    public boolean isEmpVehicle() {
        return true;
    }

    /** False for a hand-flown drone sitting on the ground. */
    public boolean isOffGround() {
        return true;
    }

    public boolean isAffectedByEmp() {
        VehicleType type = getVehicleType();
        return type == null || type.isAffectedByEmp();
    }

    @Override
    public boolean canBeEmped() {
        return isOffGround() && isAffectedByEmp();
    }

    protected void fitHitbox(@Nullable VehicleType type) {
        if (type != null && (width != type.getHitboxWidth() || height != type.getHitboxHeight())) {
            // Vanilla setSize shoves an entity that grows after its first tick sideways
            double x = posX;
            double y = posY;
            double z = posZ;
            setSize(type.getHitboxWidth(), type.getHitboxHeight());
            setPosition(x, y, z);
        }
    }

    @Override
    public double maxHealth() {
        VehicleType type = getVehicleType();
        return type == null ? 1.0 : type.getMaxHP();
    }

    public boolean hasChunkTicket() {
        return anchor.hasTicket();
    }

    @Override
    public void adoptChunkTicket(ForgeChunkManager.Ticket ticket) {
        anchor.adopt(ticket);
    }

    @Override
    public void setDead() {
        super.setDead();
        if (!world.isRemote) {
            anchor.release();
        }
    }
}
