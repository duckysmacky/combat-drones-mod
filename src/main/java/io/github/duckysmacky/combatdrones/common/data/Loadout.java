package io.github.duckysmacky.combatdrones.common.data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * What a ramp unit carries into a fight: rounds or rockets left in each weapon station, and which rocket size its
 * rocket pod holds (one size at a time), or the crates in its cargo bay. Travels between the unit's item, its ramp and
 * the flying unit; crates never go into the item.
 */
public final class Loadout {
    /** Stations per airframe: the primary weapon, optional secondary and tertiary ones, and the flare dispenser. */
    public static final int STATIONS = 4;
    /** The countermeasure flare dispenser's station, present on any type with a 'flareCapacity'. */
    public static final int FLARES = 3;

    /** Assigned on first controller link. Travels with the vehicle even when all stations are empty. */
    public UUID vehicleId;

    public UUID ensureVehicleId() {
        if (vehicleId == null) {
            vehicleId = UUID.randomUUID();
        }
        return vehicleId;
    }

    private final int[] ammo = new int[STATIONS];
    private RocketType rocketKind = RocketType.LIGHT;
    /** Which bomb size a bomb bay holds (one size at a time, like a rocket pod). */
    private AerialBombType bombKind = AerialBombType.SMALL;
    /** Crates in a cargo bay, the first one out first. The primary station's ammo is how many there are. */
    private List<CargoCrate> crates = new ArrayList<>();

    public int getAmmo(int station) {
        return ammo[station];
    }

    public void setAmmo(int station, int count) {
        ammo[station] = Math.max(0, count);
    }

    public RocketType getRocketKind() {
        return rocketKind;
    }

    public void setRocketKind(RocketType kind) {
        rocketKind = kind;
    }

    public AerialBombType getBombKind() {
        return bombKind;
    }

    public void setBombKind(AerialBombType kind) {
        bombKind = kind;
    }

    /** The live list. Clients never get it, only the count. */
    public List<CargoCrate> getCrates() {
        return crates;
    }

    /** Carries {@code crates} itself, not a copy. */
    public void setCrates(List<CargoCrate> crates) {
        this.crates = crates;
        ammo[0] = crates.size();
    }

    public void addCrate(CargoCrate crate) {
        crates.add(crate);
        ammo[0] = crates.size();
    }

    public CargoCrate takeCrate(int index) {
        CargoCrate crate = crates.remove(index);
        ammo[0] = crates.size();
        return crate;
    }

    public void swapCrates(int first, int second) {
        Collections.swap(crates, first, second);
    }

    public boolean isEmpty() {
        for (int count : ammo) {
            if (count > 0) {
                return false;
            }
        }
        return true;
    }

    /** Rounds or rockets {@code station} holds when full, with the rocket size currently loaded. */
    public int capacity(VehicleType type, int station) {
        VehicleType.WeaponType weapon = type.getWeapon(station);
        int units = type.getStationCapacity(station);
        switch (weapon) {
            case NONE:
                return 0;
            case ROCKET_POD:
                return rocketKind.capacityIn(units);
            case BOMB_BAY:
                return bombKind.capacityIn(units);
            default:
                return units;
        }
    }

    /** Trims every station to what fits (after a config change or a type switch). Crates stay aboard, even past the limit. */
    public Loadout clampTo(VehicleType type) {
        for (int station = 0; station < STATIONS; station++) {
            ammo[station] = type.getWeapon(station) == VehicleType.WeaponType.CARGO_BAY ? crates.size()
                    : Math.min(ammo[station], capacity(type, station));
        }
        return this;
    }
}
