package io.github.duckysmacky.combatdrones.common.entity.base;

/** Something the Repair Tool can work on. */
public interface Repairable {
    /** Share of max HP left (1 = undamaged), or a negative value when it can't be repaired now. */
    float repairableHealth();

    /** Server: restores {@code fraction} of max HP, capped at full. */
    void repair(float fraction);
}
