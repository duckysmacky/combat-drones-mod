package io.github.duckysmacky.combatdrones.entity;

/** Something the Repair Tool can work on: a vehicle, or a ramp holding one. */
public interface Repairable {
    /** Server: share of max HP left (1 = undamaged), or a negative value when it can't be repaired now. */
    float repairableHealth();

    /** Server: restores {@code fraction} of max HP, capped at full. */
    void repair(float fraction);
}
