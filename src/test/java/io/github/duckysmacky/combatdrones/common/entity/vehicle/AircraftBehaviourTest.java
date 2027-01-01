package io.github.duckysmacky.combatdrones.common.entity.vehicle;

import io.github.duckysmacky.combatdrones.common.data.AerialBombType;
import io.github.duckysmacky.combatdrones.common.data.Loadout;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.data.VehicleTypes;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityRunway;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityLaunchRamp;
import io.github.duckysmacky.combatdrones.common.item.ItemVehicle;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import io.github.duckysmacky.combatdrones.common.physics.Route;
import io.github.duckysmacky.combatdrones.server.system.Emp;
import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class AircraftBehaviourTest {
    private static final Path VEHICLES = Paths.get("src/main/resources/assets/combat_drones/vehicles");

    private static VehicleType load(String id) throws IOException {
        try (Reader reader = Files.newBufferedReader(VEHICLES.resolve(id + ".json"))) {
            return VehicleType.parse(id, reader);
        }
    }

    @Test
    void linkFollowsParkedMunitionIntoFlightAndRecoveryButNotAReplacement() throws IOException {
        Bootstrap.register();
        VehicleType type = load("loitering_light");
        Map<String, VehicleType> previous = VehicleTypes.snapshot();
        VehicleTypes.restore(Collections.singletonMap(type.getId(), type));
        try {
            Route route = Route.empty(Route.TerminalAction.LOITER);
            EntityLaunchRamp ramp = new EntityLaunchRamp(null) {
                {
                    putUnit(type, null, 100, 1, new Loadout(), route);
                }
            };
            UUID link = ramp.getLoadout().ensureVehicleId();
            assertEquals(link, ramp.getLoadout().ensureVehicleId());
            EntityAircraft unit = new EntityAircraft(null, type, null, route, 100, ramp.getLoadout(), 1, 0, 0, 0, 0);
            unit.parkOn(ramp);
            assertTrue(unit.isParked());
            assertEquals(0, unit.getSyncedSpeed());
            unit.startTakeoff(null);
            assertFalse(unit.isParked());
            assertEquals(type.getMaxSpeed() * 0.8, unit.getSyncedSpeed(), 0.001);
            ramp.clearUnit();
            assertNotEquals(link, ramp.getLoadout().ensureVehicleId());

            NBTTagCompound tag = new NBTTagCompound();
            unit.writeEntityToNBT(tag);
            EntityAircraft loaded = new EntityAircraft(null);
            loaded.readEntityFromNBT(tag);
            assertEquals(link, loaded.getVehicleId());
            ItemStack recovered = ItemVehicle.withLoadout(new ItemStack(Items.STICK), loaded.getLoadout());
            assertEquals(link, ItemVehicle.getLoadout(recovered).clampTo(type).vehicleId);
        } finally {
            VehicleTypes.restore(previous);
        }
    }

    @Test
    void controllerKeepsTheRunwayLinkAndRouteThroughFlightAndDocking() throws IOException {
        Bootstrap.register();
        VehicleType type = load("gunship");
        Map<String, VehicleType> previous = VehicleTypes.snapshot();
        VehicleTypes.restore(Collections.singletonMap(type.getId(), type));
        try {
            class Runway extends EntityRunway {
                Runway() {
                    super(null);
                }

                void store(EntityAircraft plane) {
                    putUnit(type, plane.getOwner(), plane.fuel, plane.getHealthFraction(), plane.getLoadout(), plane.getRoute());
                }

                EntityAircraft reloadAndLaunch() {
                    NBTTagCompound saved = new NBTTagCompound();
                    writeEntityToNBT(saved);
                    clearUnit();
                    readEntityFromNBT(saved);
                    EntityAircraft plane = createUnit();
                    clearUnit();
                    return plane;
                }
            }
            Runway runway = new Runway();
            Route route = new Route(Collections.singletonList(new Route.Waypoint(100, 200, 80)), Route.TerminalAction.RETURN);
            runway.store(new EntityAircraft(null, type, null, route, 100, new Loadout(), 1, 0, 0, 0, 0));
            UUID link = runway.getLoadout().ensureVehicleId();
            EntityAircraft plane = runway.reloadAndLaunch();
            assertEquals(link, plane.getVehicleId());
            plane.setControllerFlight(true);
            plane.ensureLoiterOrbit(type);
            plane.endControl();
            runway.store(plane);
            assertEquals(link, runway.getLoadout().vehicleId);
            assertEquals(Route.TerminalAction.RETURN, runway.getRoute().getTerminal());
            assertEquals(1, runway.getRoute().size());
            assertEquals(100, runway.getRoute().get(0).x);
            assertEquals(200, runway.getRoute().get(0).z);

            plane.setRoute(Route.empty(Route.TerminalAction.LOITER));
            plane.setControllerFlight(true);
            plane.ensureLoiterOrbit(type);
            plane.endControl();
            assertEquals(0, plane.getRoute().size());
        } finally {
            VehicleTypes.restore(previous);
        }
    }

    @Test
    void parkedPlaneIsGroundedUntilTakeoff() throws IOException {
        Bootstrap.register();
        VehicleType type = load("striker");
        Map<String, VehicleType> previous = VehicleTypes.snapshot();
        VehicleTypes.restore(Collections.singletonMap(type.getId(), type));
        try {
            Route route = Route.empty(Route.TerminalAction.LOITER);
            EntityRunway runway = new EntityRunway(null) {
                {
                    putUnit(type, null, 100, 1, new Loadout(), route);
                }
            };
            EntityAircraft plane = new EntityAircraft(null, type, null, route, 100, new Loadout(), 1, 0, 0, 0, 0);
            plane.parkOn(runway);
            assertTrue(plane.isParked());
            assertFalse(Emp.isVehicle(plane));
            assertFalse(plane.isEngineRunning());
            assertFalse(plane.writeToNBTOptional(new NBTTagCompound()));
            assertEquals(0, plane.getSyncedSpeed());

            plane.startTakeoff(runway.geometry());
            assertFalse(plane.isParked());
            assertTrue(Emp.isVehicle(plane));
            assertTrue(plane.isEngineRunning());
            assertEquals(100, plane.fuel);
        } finally {
            VehicleTypes.restore(previous);
        }
    }

    @Test
    void takingTheTypesHitboxKeepsAParkedPlaneOnTheCentreline() throws Exception {
        Bootstrap.register();
        VehicleType type = load("cargo_plane");
        Map<String, VehicleType> previous = VehicleTypes.snapshot();
        VehicleTypes.restore(Collections.singletonMap(type.getId(), type));
        try {
            Field unsafe = Unsafe.class.getDeclaredField("theUnsafe");
            unsafe.setAccessible(true);
            World serverWorld = (World) ((Unsafe) unsafe.get(null)).allocateInstance(WorldServer.class);

            EntityAircraft plane = new EntityAircraft(null, type, null, Route.empty(Route.TerminalAction.LOITER), 100, new Loadout(), 1,
                    10.5, 64, -20.5, 90) {
                {
                    // Vanilla setSize only moves a growing entity after its first tick on a server
                    world = serverWorld;
                    firstUpdate = false;
                    noClip = true;
                    fitHitbox(type);
                }
            };
            assertEquals(type.getHitboxWidth(), plane.width);
            assertEquals(10.5, plane.posX, 1e-6);
            assertEquals(64, plane.posY, 1e-6);
            assertEquals(-20.5, plane.posZ, 1e-6);
            assertEquals(10.5, plane.getEntityBoundingBox().getCenter().x, 1e-6);
        } finally {
            VehicleTypes.restore(previous);
        }
    }

    @Test
    void engineRequiresFuelAndOldSavesDefaultToOn() {
        NBTTagCompound tag = new NBTTagCompound();
        EntityAircraft.Power running = EntityAircraft.Power.read(tag);
        assertEquals(EntityAircraft.Power.ON, running);
        EntityAircraft.Power stopped = running.toggle(100);
        assertEquals(EntityAircraft.Power.OFF, stopped);
        assertEquals(stopped, stopped.toggle(0));
        assertEquals(running, stopped.toggle(1));
        tag.setBoolean("EngineOff", true);
        assertEquals(stopped, EntityAircraft.Power.read(tag));
    }

    @Test
    void stoppedEngineSurvivesSaveAndRestartsOnHandover() throws IOException {
        Bootstrap.register();
        VehicleType type = load("viper");
        Map<String, VehicleType> previous = VehicleTypes.snapshot();
        VehicleTypes.restore(Collections.singletonMap(type.getId(), type));
        try {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("Type", type.getId());
            tag.setFloat("Health", type.getMaxHP());
            tag.setDouble("Fuel", 100);
            EntityAircraft plane = new EntityAircraft(null);
            plane.readEntityFromNBT(tag);
            assertTrue(plane.isEngineRunning());

            tag.setBoolean("EngineOff", true);
            plane.readEntityFromNBT(tag);
            plane.setBoosting(true);
            assertFalse(plane.hasPower());
            assertFalse(plane.isEngineRunning());
            assertFalse(plane.isBoosting());

            NBTTagCompound saved = new NBTTagCompound();
            plane.writeEntityToNBT(saved);
            EntityAircraft loaded = new EntityAircraft(null);
            loaded.readEntityFromNBT(saved);
            assertFalse(loaded.isEngineRunning());
            assertEquals(100, loaded.fuel);
            loaded.endControl();
            assertTrue(loaded.isEngineRunning());
        } finally {
            VehicleTypes.restore(previous);
        }
    }

    @Test
    void dualModeAircraftKeepExactModesAndDefaults() throws IOException {
        VehicleType gunship = load("gunship");
        assertTrue(gunship.hasDualModes());
        assertTrue(gunship.defaultSecondaryOnAutoLaunch());
        assertEquals("gunner", gunship.secondaryModeKey());

        VehicleType recon = load("recon_uav");
        assertTrue(recon.hasDualModes());
        assertTrue(recon.defaultSecondaryOnAutoLaunch());
        assertEquals("scan", recon.secondaryModeKey());

        VehicleType bomber = load("stealth_bomber");
        assertTrue(bomber.hasDualModes());
        assertTrue(bomber.defaultSecondaryOnAutoLaunch());
        assertEquals("bombsight", bomber.secondaryModeKey());

        VehicleType cargo = load("cargo_plane");
        assertTrue(cargo.hasDualModes());
        assertTrue(cargo.defaultSecondaryOnAutoLaunch());
        assertEquals("drop_sight", cargo.secondaryModeKey());

        for (String id : new String[]{"striker", "spitfire", "viper", "loitering_light", "loitering_heavy"}) {
            VehicleType type = load(id);
            assertFalse(type.hasDualModes(), id);
            assertFalse(type.defaultSecondaryOnAutoLaunch(), id);
        }
    }

    @Test
    void weaponCooldownsAndStationsMatchCurrentValues() throws IOException {
        VehicleType striker = load("striker");
        assertEquals(15.0, striker.getWeaponCooldownTicks(0, new Loadout()), 1e-9);
        assertEquals(192, striker.getStationCapacity(0));

        VehicleType gunship = load("gunship");
        assertEquals(40.0, gunship.getWeaponCooldownTicks(1, new Loadout()), 1e-9);
        assertEquals(VehicleType.WeaponType.CANNON, gunship.getWeapon(0));
        assertEquals(128, gunship.getStationCapacity(0));
        assertEquals(VehicleType.WeaponType.ROCKET_POD, gunship.getWeapon(1));
        assertEquals(96, gunship.getStationCapacity(1));
        assertEquals(VehicleType.WeaponType.HOWITZER, gunship.getWeapon(2));
        assertEquals(8, gunship.getStationCapacity(2));
        assertEquals(10, gunship.getStationCapacity(Loadout.FLARES));

        VehicleType bomber = load("stealth_bomber");
        Loadout small = new Loadout();
        small.setBombKind(AerialBombType.SMALL);
        Loadout medium = new Loadout();
        medium.setBombKind(AerialBombType.MEDIUM);
        Loadout large = new Loadout();
        large.setBombKind(AerialBombType.LARGE);
        assertEquals(5.0, bomber.getWeaponCooldownTicks(0, small), 1e-9);
        assertEquals(20.0, bomber.getWeaponCooldownTicks(0, medium), 1e-9);
        assertEquals(40.0, bomber.getWeaponCooldownTicks(0, large), 1e-9);
        assertEquals(4.0, bomber.getCarpetIntervalTicks(small), 1e-9);
        assertEquals(10.0, bomber.getCarpetIntervalTicks(medium), 1e-9);
        assertEquals(20.0, bomber.getCarpetIntervalTicks(large), 1e-9);

        assertEquals(4.0, EntityAircraft.carpetIntervalTicks(bomber, small), 1e-9);
        assertEquals(20.0, EntityAircraft.carpetIntervalTicks(bomber, large), 1e-9);

        VehicleType cargo = load("cargo_plane");
        assertEquals(20.0, EntityAircraft.carpetIntervalTicks(cargo, new Loadout()), 1e-9);
    }

    @Test
    void bomberAndViperSpecialFlags() throws IOException {
        VehicleType bomber = load("stealth_bomber");
        assertTrue(bomber.isBomber());
        assertTrue(bomber.isRadarImmune());
        assertTrue(bomber.isHeavyRunway());

        VehicleType viper = load("viper");
        assertTrue(viper.hasAfterburner());
        assertTrue(viper.isHeavyRunway());
        assertFalse(viper.isRadarImmune());
    }
}
