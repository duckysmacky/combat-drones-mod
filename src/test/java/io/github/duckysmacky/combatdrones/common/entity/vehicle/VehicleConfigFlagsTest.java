package io.github.duckysmacky.combatdrones.common.entity.vehicle;

import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.data.VehicleTypes;
import io.github.duckysmacky.combatdrones.server.system.Emp;
import net.minecraft.init.Bootstrap;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VehicleConfigFlagsTest {
    @Test
    void flagsFollowConfigAndStayIndependent() throws IOException {
        Bootstrap.register();
        VehicleType type;
        try (Reader reader = Files.newBufferedReader(Paths.get("src/main/resources/assets/combat_drones/vehicles/dji_drone.json"))) {
            type = VehicleType.parse("dji_drone", reader);
        }

        Map<String, VehicleType> previous = VehicleTypes.snapshot();
        VehicleTypes.restore(Collections.singletonMap(type.getId(), type));
        try {
            EntityHandFlownDrone drone = new EntityHandFlownDrone(null, type, 0, 0, 0, 0);
            assertTrue(drone.canBeEmped());

            VehicleTypes.overrideAll(type.getId(), Collections.singletonMap("affectedByEmp", false));
            assertFalse(drone.canBeEmped());
            assertTrue(Emp.isVehicle(drone));

            assertFalse(EntityAircraft.isRadarImmune(drone));

            VehicleTypes.overrideAll(type.getId(), Collections.singletonMap("radarImmunity", true));
            assertTrue(EntityAircraft.isRadarImmune(drone));
            assertTrue(Emp.isVehicle(drone));

            drone.onGround = true;
            assertFalse(Emp.isVehicle(drone));
        } finally {
            VehicleTypes.restore(previous);
        }
    }
}
