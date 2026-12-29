package io.github.duckysmacky.combatdrones.common.data;

import java.util.Locale;

/**
 * Bomb sizes a bomber's bay can carry, one size at a time (a 96-unit bay holds 96 small, 48 medium or 24 large).
 * Values come from {@code [ammunition.aerial_bomb.<name>]} and are synced to clients. Per-bomber cooldowns and
 * carpet intervals live on the bomber vehicle definition.
 */
public enum AerialBombType {
    SMALL("aerial_bomb_small", 1, 4.0),
    MEDIUM("aerial_bomb_medium", 2, 8.25),
    LARGE("aerial_bomb_large", 4, 12.5);

    private final String itemName;
    private final int defaultBayUnits;
    private final double defaultBlastPower;
    private int bayUnits;
    private double blastPower;

    AerialBombType(String itemName, int bayUnits, double blastPower) {
        this.itemName = itemName;
        this.defaultBayUnits = bayUnits;
        this.defaultBlastPower = blastPower;
        set(bayUnits, blastPower);
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String itemName() {
        return itemName;
    }

    public int getBayUnits() {
        return bayUnits;
    }

    public double getBlastPower() {
        return blastPower;
    }

    public int getDefaultBayUnits() {
        return defaultBayUnits;
    }

    public double getDefaultBlastPower() {
        return defaultBlastPower;
    }

    public void set(int bayUnits, double blastPower) {
        this.bayUnits = bayUnits;
        this.blastPower = blastPower;
    }

    public int capacityIn(int bayCapacity) {
        return bayCapacity / Math.max(1, bayUnits);
    }

    public static AerialBombType byIndex(int index) {
        AerialBombType[] types = values();
        return index >= 0 && index < types.length ? types[index] : SMALL;
    }
}
