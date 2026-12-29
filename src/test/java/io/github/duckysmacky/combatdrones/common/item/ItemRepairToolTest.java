package io.github.duckysmacky.combatdrones.common.item;

import io.github.duckysmacky.combatdrones.common.config.ItemsConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemRepairToolTest {
    private static final float EPSILON = 1e-4F;

    @Test
    void steadyUseHeatsUpToOverheatInHeatSeconds() {
        float heat = 0;
        int ticks = 0;
        while (heat < 1) {
            // Burning every tick: one tick since the last stamp, which doesn't cool
            heat = Math.min(1, ItemRepairTool.cooled(heat, 1, false) + ItemRepairTool.heatPerTick());
            ticks++;
        }
        assertEquals(Math.round(ItemsConfig.repairHeatSeconds * 20), ticks, 1);
    }

    @Test
    void coolsOverCoolSecondsOrTheLongerLockout() {
        long cool = Math.round(ItemsConfig.repairCoolSeconds * 20);
        long lockout = Math.round(ItemsConfig.repairOverheatCooldownSeconds * 20);
        assertEquals(0, ItemRepairTool.cooled(1, cool + 1, false), EPSILON);
        assertEquals(0.5F, ItemRepairTool.cooled(1, cool / 2 + 1, false), 0.01F);
        assertTrue(ItemRepairTool.cooled(1, cool + 1, true) > 0, "an overheated torch is still hot when a normal one is cold");
        assertEquals(0, ItemRepairTool.cooled(1, lockout + 1, true), EPSILON);
    }
}
