package io.github.duckysmacky.combatdrones.common.entity.base;

import javax.annotation.Nullable;
import java.util.UUID;

/** Opt-in marker for entities affected by EMP fields. */
public interface EmpTarget {
    default boolean canBeEmped() {
        return true;
    }

    @Nullable
    UUID getOwner();

    boolean isEmpDisabled();

    void empDisable(int disableTicks);

    void empDestroy(float destroyBlastPower);

    /** Whether EMP fields should check {@code [state.emped]} disable rules instead of always disabling (stations/missiles override). */
    default boolean isEmpVehicle() {
        return false;
    }
}
