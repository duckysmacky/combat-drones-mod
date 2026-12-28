package io.github.duckysmacky.combatdrones.server.system;

import io.github.duckysmacky.combatdrones.common.config.ModConfig;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmpRulesTest {
    private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID BOB = UUID.fromString("00000000-0000-0000-0000-000000000002");

    @Test
    void sparedRulesMatchCurrentBehaviour() {
        assertFalse(Emp.spared(null, ALICE, "owner"));
        assertFalse(Emp.spared(ALICE, null, "owner"));
        assertFalse(Emp.spared(ALICE, ALICE, "none"));
        assertTrue(Emp.spared(ALICE, ALICE, "owner"));
        assertFalse(Emp.spared(ALICE, BOB, "owner"));
        assertTrue(Emp.spared(ALICE, ALICE, "team"));
    }

    @Test
    void currentDefaultSparesValues() {
        assertEquals("owner", ModConfig.stationSpares);
        assertEquals("owner", ModConfig.blastSpares);
        assertEquals("team", ModConfig.gunSpares);
        assertEquals("team", ModConfig.stingerSpares);
        assertEquals("team", ModConfig.samSpares);
        assertEquals("team", ModConfig.airMissileSpares);
    }

    @Test
    void shotDownAndEmpSwitchesByCategory() {
        assertTrue(ModConfig.isShotDownEnabled(VehicleType.Category.PLANE));
        assertFalse(ModConfig.isShotDownEnabled(VehicleType.Category.DRONE));
        assertFalse(ModConfig.isShotDownEnabled(VehicleType.Category.MUNITION));
        assertFalse(ModConfig.isShotDownEnabled(VehicleType.Category.MISSILE));

        assertTrue(ModConfig.isEmpedEnabled(VehicleType.Category.PLANE));
        assertTrue(ModConfig.isEmpedEnabled(VehicleType.Category.DRONE));
        assertTrue(ModConfig.isEmpedEnabled(VehicleType.Category.MUNITION));
        assertTrue(ModConfig.isEmpedEnabled(VehicleType.Category.MISSILE));
    }
}
