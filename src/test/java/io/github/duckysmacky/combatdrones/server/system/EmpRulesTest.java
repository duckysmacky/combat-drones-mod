package io.github.duckysmacky.combatdrones.server.system;

import io.github.duckysmacky.combatdrones.common.config.ItemsConfig;
import io.github.duckysmacky.combatdrones.common.config.StatesConfig;
import io.github.duckysmacky.combatdrones.common.config.StationsConfig;
import io.github.duckysmacky.combatdrones.common.config.WeaponsConfig;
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
    void defaultSparesAreTeamAcrossEmpAndWeapons() {
        assertEquals("team", StatesConfig.empedSpares);
        assertEquals("team", Emp.Rules.station().spares);
        assertEquals("team", Emp.Rules.blast().spares);
        assertEquals("team", Emp.Rules.gun().spares);
        assertEquals("team", ItemsConfig.stingerSpares);
        assertEquals("team", StationsConfig.samSpares);
        assertEquals("team", WeaponsConfig.airMissileSpares);
    }

    @Test
    void empTargetInterfaceIsStrictlyOptIn() {
        Class<?> empTarget = io.github.duckysmacky.combatdrones.common.entity.base.EmpTarget.class;
        assertTrue(empTarget.isAssignableFrom(io.github.duckysmacky.combatdrones.common.entity.station.EntityLaunchRamp.class));
        assertTrue(empTarget.isAssignableFrom(io.github.duckysmacky.combatdrones.common.entity.station.EntityRunway.class));
        assertTrue(empTarget.isAssignableFrom(io.github.duckysmacky.combatdrones.common.entity.station.EntitySamLauncher.class));
        assertTrue(empTarget.isAssignableFrom(io.github.duckysmacky.combatdrones.common.entity.base.VehicleEntity.class));
        assertTrue(empTarget.isAssignableFrom(io.github.duckysmacky.combatdrones.common.entity.projectile.EntityProjectile.class));

        assertFalse(empTarget.isAssignableFrom(io.github.duckysmacky.combatdrones.common.entity.station.EntityMissilePad.class));
        assertFalse(empTarget.isAssignableFrom(io.github.duckysmacky.combatdrones.common.entity.station.EntityRocketArtillery.class));
        assertFalse(empTarget.isAssignableFrom(io.github.duckysmacky.combatdrones.common.entity.station.EntityEmpStation.class));
    }

    @Test
    void shotDownAndEmpSwitchesByCategory() {
        assertTrue(StatesConfig.isShotDownEnabled(VehicleType.Category.PLANE));
        assertFalse(StatesConfig.isShotDownEnabled(VehicleType.Category.DRONE));
        assertFalse(StatesConfig.isShotDownEnabled(VehicleType.Category.MUNITION));
        assertFalse(StatesConfig.isShotDownEnabled(VehicleType.Category.MISSILE));

        assertTrue(StatesConfig.isEmpedEnabled(VehicleType.Category.PLANE));
        assertTrue(StatesConfig.isEmpedEnabled(VehicleType.Category.DRONE));
        assertTrue(StatesConfig.isEmpedEnabled(VehicleType.Category.MUNITION));
        assertTrue(StatesConfig.isEmpedEnabled(VehicleType.Category.MISSILE));
    }
}
