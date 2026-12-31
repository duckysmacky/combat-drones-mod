package io.github.duckysmacky.combatdrones.common.component;

import io.github.duckysmacky.combatdrones.common.config.GeneralConfig;
import io.github.duckysmacky.combatdrones.common.config.StationsConfig;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityRunway;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.github.duckysmacky.combatdrones.common.network.RouteCodec;
import io.github.duckysmacky.combatdrones.common.physics.FixedWingFlight;
import io.github.duckysmacky.combatdrones.common.physics.Route;
import io.github.duckysmacky.combatdrones.common.physics.RouteAutopilot;
import io.github.duckysmacky.combatdrones.common.physics.RunwayOps;
import io.github.duckysmacky.combatdrones.common.rules.DroneSystems;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldServer;

import javax.annotation.Nullable;

/** Manages an aircraft's route, waypoint progression, takeoff roll, runway landing/roll-out, and recall state. */
public final class RouteNavigator {
    private static final double RUNWAY_CHECK_RANGE = 160;

    private final EntityAircraft host;
    public Route route = Route.empty(Route.TerminalAction.LOITER);
    public int waypointIndex;
    public double launchY;
    @Nullable
    public Route.Runway homeRunway;
    public boolean takingOff;
    public int takeoffTicks;
    public boolean climbingOut;
    public boolean recalling;
    public boolean controllerFlight;
    @Nullable
    public Route.Runway rollingOutOn;
    public boolean runwayFree = true;
    public boolean landingApproach;

    public RouteNavigator(EntityAircraft host) {
        this.host = host;
    }

    @Nullable
    public Route.Runway landingRunway() {
        return route.getRunway() != null ? route.getRunway() : homeRunway;
    }

    public boolean checkRunway(VehicleType type) {
        Route.Runway runway = landingRunway();
        if (runway == null || Math.hypot(runway.x - host.posX, runway.z - host.posZ) > RUNWAY_CHECK_RANGE) {
            return true;
        }
        BlockPos threshold = new BlockPos(runway.x, runway.y, runway.z);
        if (!host.world.isBlockLoaded(threshold)) {
            return true;
        }
        Entity entity = ((WorldServer) host.world).getEntityFromUuid(runway.id);
        return entity instanceof EntityRunway && ((EntityRunway) entity).canTake(type, host.getOwner()) && !((EntityRunway) entity).isEmpDisabled();
    }

    public void startTakeoff(Route.Runway runway, FixedWingFlight.State flight) {
        homeRunway = runway;
        takingOff = true;
        takeoffTicks = 0;
        flight.speed = 0;
        flight.pitch = 0;
    }

    public boolean takeoffRoll(VehicleType type, FixedWingFlight.State flight) {
        flight.position.set(host.posX, host.posY, host.posZ);
        boolean airborne = RunwayOps.takeoffRoll(flight, homeRunway, type.getMaxSpeed(), takeoffTicks++,
                (int) Math.round(StationsConfig.runwaySpoolUpSeconds * 20), StationsConfig.runwayLiftoffSpeed);
        host.fuel = Math.max(0, host.fuel - DroneSystems.drainPerTick(type.getDrainRatePerTick(), 1));
        host.setPosition(flight.position.x, flight.position.y, flight.position.z);
        if (airborne) {
            takingOff = false;
            climbingOut = true;
        }
        return airborne;
    }

    public boolean rollOut(VehicleType type, FixedWingFlight.State flight) {
        flight.position.set(host.posX, host.posY, host.posZ);
        boolean stopped = RunwayOps.rollout(flight, rollingOutOn);
        host.setPosition(flight.position.x, flight.position.y, flight.position.z);
        if (!stopped) {
            return false;
        }
        Entity entity = ((WorldServer) host.world).getEntityFromUuid(rollingOutOn.id);
        if (entity instanceof EntityRunway && ((EntityRunway) entity).canTake(type, host.getOwner())) {
            ((EntityRunway) entity).dock(type, host);
            host.setDead();
        } else {
            return true; // signal caller to detonate
        }
        return false;
    }

    public RouteAutopilot.Command command(VehicleType type, FixedWingFlight.State flight, FixedWingFlight.Params params,
                                          double terrainFloor, double strikeGroundY, double fixedSpeedFraction, WeaponSystem weapons) {
        RouteAutopilot.Situation situation = new RouteAutopilot.Situation(launchY, terrainFloor, host.hasPower(),
                host.fuel / type.getBatteryOrFuelCapacity(), GeneralConfig.lowFuelFraction,
                type.isArmed() && type.getCategory() == VehicleType.Category.MUNITION,
                strikeGroundY, landingRunway(), runwayFree, fixedSpeedFraction);
        if (recalling) {
            return RouteAutopilot.returnToRunway(flight, situation, params, waypointIndex);
        }
        if (controllerFlight && route.size() == 0 && route.getTerminal() != Route.TerminalAction.RETURN
                && type.getCategory() == VehicleType.Category.PLANE) {
            return RouteAutopilot.circle(flight, situation, params);
        }
        RouteAutopilot.Command cmd = RouteAutopilot.guide(flight, route, waypointIndex, situation, params);
        // Any change is a waypoint passed: a loop wraps from its last one back to 0
        if (cmd.waypointIndex != waypointIndex && waypointIndex < route.size()) {
            weapons.passDropPoint(type, route, waypointIndex, flight.heading);
        }
        waypointIndex = cmd.waypointIndex;
        return cmd;
    }

    @Nullable
    public Vec3d strikePoint(double strikeGroundY) {
        Route.Target target = route.getTarget();
        if (route.getTerminal() == Route.TerminalAction.DESTROY && target != null && !Double.isNaN(target.y)) {
            return new Vec3d(target.x, target.y, target.z);
        }
        if (route.size() == 0) {
            return null;
        }
        Route.Waypoint last = route.get(route.size() - 1);
        return new Vec3d(last.x, Double.isNaN(strikeGroundY) ? launchY : strikeGroundY, last.z);
    }

    public void ensureLoiter(VehicleType type, FixedWingFlight.State flight, FixedWingFlight.Params params) {
        double defaultRadius = Math.max(GeneralConfig.minLoiterRadius, Math.max(Route.DEFAULT_LOITER_RADIUS, type.getMinLoiterRadius()));
        flight.position.set(host.posX, host.posY, host.posZ);
        route = RouteAutopilot.createLoiterRoute(flight, launchY, defaultRadius, params, route.getRunway());
        waypointIndex = route.size();
        recalling = false;
    }

    public void write(NBTTagCompound compound) {
        compound.setTag("Route", RouteCodec.toNbt(route));
        compound.setInteger("WaypointIndex", waypointIndex);
        compound.setDouble("LaunchY", launchY);
        if (homeRunway != null) {
            compound.setTag("HomeRunway", RouteCodec.runwayToNbt(homeRunway));
        }
        compound.setBoolean("TakingOff", takingOff);
        compound.setInteger("TakeoffTicks", takeoffTicks);
        compound.setBoolean("ClimbingOut", climbingOut);
        compound.setBoolean("Recalling", recalling);
        compound.setBoolean("ControllerFlight", controllerFlight);
        if (rollingOutOn != null) {
            compound.setTag("RollingOutOn", RouteCodec.runwayToNbt(rollingOutOn));
        }
    }

    public void read(NBTTagCompound compound) {
        route = RouteCodec.fromNbt(compound.getCompoundTag("Route"), Route.TerminalAction.LOITER);
        waypointIndex = compound.getInteger("WaypointIndex");
        launchY = compound.hasKey("LaunchY") ? compound.getDouble("LaunchY") : host.posY;
        homeRunway = RouteCodec.runwayFromNbt(compound.getCompoundTag("HomeRunway"));
        takingOff = homeRunway != null && compound.getBoolean("TakingOff");
        takeoffTicks = compound.getInteger("TakeoffTicks");
        climbingOut = compound.getBoolean("ClimbingOut");
        recalling = compound.getBoolean("Recalling");
        controllerFlight = compound.getBoolean("ControllerFlight");
        rollingOutOn = RouteCodec.runwayFromNbt(compound.getCompoundTag("RollingOutOn"));
    }
}
