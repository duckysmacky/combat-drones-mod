package io.github.duckysmacky.combatdrones.server.system;

import io.github.duckysmacky.combatdrones.common.config.GeneralConfig;

import io.github.duckysmacky.combatdrones.common.network.ModNetwork;
import io.github.duckysmacky.combatdrones.common.network.toclient.PlannerOpenPacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.PlannerMarkPacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.PlannerSubmitPacket;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityCruiseMissile;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityLaunchRamp;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityRunway;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.github.duckysmacky.combatdrones.common.util.Raytrace;
import io.github.duckysmacky.combatdrones.server.system.RemoteSessions;
import io.github.duckysmacky.combatdrones.common.physics.Route;
import io.github.duckysmacky.combatdrones.common.rules.RouteValidator;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.data.Loadout;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Server side of the Mission Planner: what a player may see and change, all validated here. */
public final class PlannerServer {
    /** How long an armed "Mark target" waits for the right-click, in ticks. */
    private static final int MARK_TIMEOUT_TICKS = 30 * 20;

    /** An armed "Mark target": which ramp or unit it's for, the route draft to put the target on, and its deadline. */
    private static final class PendingMark {
        final int rampId;
        final int unitId;
        final Route draft;
        final long expiresAt;

        PendingMark(int rampId, int unitId, Route draft, long expiresAt) {
            this.rampId = rampId;
            this.unitId = unitId;
            this.draft = draft;
            this.expiresAt = expiresAt;
        }
    }

    private static final Map<UUID, PendingMark> PENDING_MARKS = new HashMap<>();

    private PlannerServer() {
    }

    public static void clearPendingMarks() {
        PENDING_MARKS.clear();
    }

    public static Set<Route.TerminalAction> allowedTerminals(VehicleType type) {
        return RouteValidator.allowedTerminals(type.isArmed(), type.getWeaponType() != VehicleType.WeaponType.NONE);
    }

    /** Right-click a ramp with the planner: the first click links it (owner only), later ones open the planner on it. */
    public static void linkAndOpen(EntityPlayer player, EntityLaunchRamp ramp) {
        if (ramp.isLinked() && ramp.isOwnedBy(player)) {
            openAll((EntityPlayerMP) player, ramp.getEntityId());
        } else {
            ramp.link(player);
        }
    }

    /**
     * Opens (or refreshes) the planner: every unit this player owns in their world, grounded on a linked ramp or in
     * flight. {@code selectId} preselects the unit with that entity ID, or on the ramp with that ID (-1: keep the
     * screen's selection).
     */
    public static void openAll(EntityPlayerMP player, int selectId) {
        send(player, selectId, false);
    }

    /** Like {@link #openAll}, but leaves a planner the player has since closed shut. */
    public static void refresh(EntityPlayerMP player, int selectId) {
        send(player, selectId, true);
    }

    private static void send(EntityPlayerMP player, int selectId, boolean refresh) {
        if (!RemoteSessions.canUsePlanner(player)) {
            return;
        }
        PlannerOpenPacket packet = new PlannerOpenPacket();
        packet.selectId = selectId;
        packet.refresh = refresh;
        for (Entity entity : player.world.loadedEntityList) {
            if (entity instanceof EntityLaunchRamp && !entity.isDead) {
                EntityLaunchRamp ramp = (EntityLaunchRamp) entity;
                if (ramp.isLinked() && ramp.isOwnedBy(player)) {
                    if (ramp.isLoaded()) {
                        packet.units.add(rampView(ramp));
                    }
                    if (ramp instanceof EntityRunway) {
                        PlannerOpenPacket.RunwayView runway = new PlannerOpenPacket.RunwayView();
                        runway.entityId = ramp.getEntityId();
                        runway.runway = ((EntityRunway) ramp).geometry();
                        runway.kind = ramp.getKind().ordinal();
                        runway.free = !ramp.isLoaded() && !ramp.isEmpDisabled();
                        packet.runways.add(runway);
                    }
                }
                continue;
            }
            if (!(entity instanceof EntityAircraft) || entity instanceof EntityCruiseMissile || entity.isDead || !player.getUniqueID().equals(((EntityAircraft) entity).getOwner())) {
                continue;
            }
            EntityAircraft unit = (EntityAircraft) entity;
            VehicleType type = unit.getVehicleType();
            if (type == null || unit.isParked()) {
                continue;
            }
            PlannerOpenPacket.UnitView view = new PlannerOpenPacket.UnitView();
            view.entityId = unit.getEntityId();
            view.typeId = type.getId();
            view.x = unit.posX;
            view.y = unit.posY;
            view.z = unit.posZ;
            view.heading = unit.rotationYaw;
            view.fuelFraction = unit.getFuelFraction();
            view.loadout = unit.getLoadout();
            view.waypointIndex = unit.getWaypointIndex();
            view.originY = unit.getLaunchY();
            view.route = unit.getRoute();
            view.allowedTerminals = allowedTerminals(type);
            view.homeRunway = unit.getHomeRunway();
            view.recalling = unit.isRecalling();
            view.secondaryMode = unit.isSecondaryMode();
            view.modeSwitching = unit.isModeSwitching();
            view.switchingToSecondary = unit.isSwitchingToSecondary();
            view.modeSwitchSecondsLeft = unit.getModeSwitchSecondsLeft(0);
            view.flareCooldownTicks = unit.getCooldownTicks(Loadout.FLARES);
            view.flareCooldownLength = unit.getCooldownLength(Loadout.FLARES);
            packet.units.add(view);
        }
        ModNetwork.CHANNEL.sendTo(packet, player);
    }

    /** Shift+right-click fallback: the first of the player's units in flight that can be flown by hand, or null. */
    public static EntityAircraft firstFlyable(EntityPlayerMP player) {
        for (Entity entity : player.world.loadedEntityList) {
            if (entity instanceof EntityAircraft && isFlyable(player, entity)) {
                return (EntityAircraft) entity;
            }
        }
        return null;
    }

    /** A flyable airborne unit or a linked runway holding the player's plane. */
    public static boolean isFlyable(EntityPlayerMP player, Entity entity) {
        if (entity instanceof EntityRunway) {
            EntityRunway runway = (EntityRunway) entity;
            VehicleType type = runway.getUnitType();
            return !runway.isDead && runway.world == player.world && runway.isOwnedBy(player) && runway.isLinked()
                    && type != null && type.getCategory() == VehicleType.Category.PLANE && type.getControl() != null;
        }
        if (!(entity instanceof EntityAircraft) || entity instanceof EntityCruiseMissile || entity.isDead
                || !player.getUniqueID().equals(((EntityAircraft) entity).getOwner())) {
            return false;
        }
        VehicleType type = ((EntityAircraft) entity).getVehicleType();
        return type != null && type.hasPlanner() && type.getControl() != null && !((EntityAircraft) entity).isParked();
    }

    /** A linked ramp's unit, still on the ground. */
    private static PlannerOpenPacket.UnitView rampView(EntityLaunchRamp ramp) {
        VehicleType type = ramp.getUnitType();
        PlannerOpenPacket.UnitView view = new PlannerOpenPacket.UnitView();
        view.rampId = ramp.getEntityId();
        view.typeId = type.getId();
        view.x = ramp.posX;
        view.y = ramp instanceof EntityRunway ? ((EntityRunway) ramp).geometry().y : ramp.posY + 1; // where it takes off
        view.z = ramp.posZ;
        view.heading = ramp.rotationYaw;
        view.fuelFraction = ramp.getFuelFraction();
        view.loadout = ramp.getLoadout();
        view.originY = view.y;
        view.route = ramp.getRoute();
        view.allowedTerminals = allowedTerminals(type);
        view.homeRunway = ramp instanceof EntityRunway ? ((EntityRunway) ramp).geometry() : null;
        return view;
    }

    public static void submit(EntityPlayerMP player, PlannerSubmitPacket packet) {
        if (!RemoteSessions.canUsePlanner(player)) {
            return;
        }
        EntityAircraft activeUnit = RemoteSessions.plannerUnit(player);
        if (activeUnit != null && (activeUnit.isParked() || !packet.allowedDuringSession(RemoteSessions.controllerOf(activeUnit) == player))) {
            return;
        }
        if (packet.rampId >= 0) {
            submitToRamp(player, packet);
        } else {
            submitToUnit(player, packet);
        }
    }

    /**
     * Save a route, launch it, or take control. Manual control accepts an empty route and starts planes on
     * the runway and stick munitions in flight.
     */
    private static void submitToRamp(EntityPlayerMP player, PlannerSubmitPacket packet) {
        Entity entity = player.world.getEntityByID(packet.rampId);
        if (!(entity instanceof EntityLaunchRamp) || entity.isDead) {
            status(player, "message.combat_drones.planner.unit_gone");
            return;
        }
        EntityLaunchRamp ramp = (EntityLaunchRamp) entity;
        VehicleType type = ramp.getUnitType();
        if (type == null) {
            status(player, "message.combat_drones.planner.unit_gone");
            return;
        }
        if (!ramp.isOwnedBy(player)) {
            status(player, "message.combat_drones.ramp.not_owner");
            return;
        }
        if (!ramp.isLinked()) {
            status(player, "message.combat_drones.ramp.not_linked");
            return;
        }
        boolean fly = packet.launch && packet.fly;
        if (fly && type.getControl() != VehicleType.Control.STICK && !type.hasDualModes()) {
            return; // the GUI never offers it for these
        }
        Route route = prepare(player, type, packet.route);
        if (!(fly && route.size() == 0)) {
            String problem = RouteValidator.validate(route, ramp.posX, ramp.posZ, GeneralConfig.routeLimits(), allowedTerminals(type));
            if (problem != null) {
                status(player, problem);
                return;
            }
        }
        ramp.setRoute(route);
        if (!packet.launch) {
            status(player, "message.combat_drones.planner.route_saved");
            refresh(player, ramp.getEntityId());
            return;
        }
        if (fly && ramp instanceof EntityRunway) {
            String problem = RemoteSessions.startParked(player, (EntityRunway) ramp);
            if (problem != null) {
                status(player, problem);
            }
            return;
        }
        String problem = ramp.launchProblem(player);
        if (problem != null) {
            status(player, problem);
            refresh(player, ramp.getEntityId());
            return;
        }
        EntityAircraft unit = ramp.launch();
        if (unit == null) {
            status(player, "message.combat_drones.planner.blocked");
            refresh(player, ramp.getEntityId());
            return;
        }
        if (type.hasDualModes()) {
            unit.setInitialMode(!fly && type.defaultSecondaryOnAutoLaunch());
        }
        problem = fly ? RemoteSessions.start(player, unit, true) : null;
        status(player, problem != null ? problem : "message.combat_drones.planner.launched");
        if (!fly) {
            refresh(player, unit.getEntityId()); // the open planner follows it into the air
        }
    }

    private static void submitToUnit(EntityPlayerMP player, PlannerSubmitPacket packet) {
        Entity entity = player.world.getEntityByID(packet.unitId);
        if (!(entity instanceof EntityAircraft) || entity instanceof EntityCruiseMissile || entity.isDead || !player.getUniqueID().equals(((EntityAircraft) entity).getOwner())) {
            status(player, "message.combat_drones.planner.unit_gone");
            return;
        }
        EntityAircraft unit = (EntityAircraft) entity;
        VehicleType type = unit.getVehicleType();
        if (type == null) {
            return;
        }
        if (unit.isDisabled()) {
            status(player, unit.disabledMessage());
            return;
        }
        if (packet.recall) {
            status(player, unit.recall() ? "message.combat_drones.planner.returning" : "message.combat_drones.planner.no_runway");
            refresh(player, -1);
            return;
        }
        Route route = prepare(player, type, packet.route);
        String problem = RouteValidator.validate(route, unit.posX, unit.posZ, GeneralConfig.routeLimits(), allowedTerminals(type));
        if (problem != null) {
            status(player, problem);
            return;
        }
        unit.setRoute(route);
        status(player, "message.combat_drones.planner.route_applied");
        refresh(player, -1);
    }

    /**
     * A submitted route made fit for the unit, the way the planner shows it: target on the ground, orbit at the type's
     * (and the global) minimums, drop points only for a bomb or cargo bay and no longer than the carpet limit, the runway to land on checked.
     * Never a reason to reject.
     */
    private static Route prepare(EntityPlayer player, VehicleType type, Route route) {
        return resolveRunway(player, type, resolveTarget(player.world, route))
                .withLoiterMinimums(type.getMinLoiterAltitude(), Math.max(GeneralConfig.minLoiterRadius, type.getMinLoiterRadius()))
                .withDropLimit(type.hasDropBay() ? GeneralConfig.maxCarpetLength : Route.NO_DROP);
    }

    /**
     * The runway a route lands on, as the server knows it: one of the player's that takes this type, with its real
     * position. Anything else is dropped, so the plane lands where it took off.
     */
    private static Route resolveRunway(EntityPlayer player, VehicleType type, Route route) {
        Route.Runway picked = route.getRunway();
        if (picked == null || picked.id == null) {
            return route.withRunway(null);
        }
        Entity entity = player.world instanceof WorldServer ? ((WorldServer) player.world).getEntityFromUuid(picked.id) : null;
        if (!(entity instanceof EntityRunway) || entity.isDead || !((EntityRunway) entity).isOwnedBy(player)
                || !((EntityRunway) entity).getKind().accepts(type)) {
            return route.withRunway(null);
        }
        return route.withRunway(((EntityRunway) entity).geometry());
    }

    /** A target picked on the map has no height yet: put it on the ground there. */
    private static Route resolveTarget(World world, Route route) {
        Route.Target target = route.getTarget();
        if (target == null || !Double.isNaN(target.y) || !Double.isFinite(target.x) || !Double.isFinite(target.z)) {
            return route;
        }
        int groundY = world.getHeight(new BlockPos(target.x, 0, target.z)).getY();
        return route.withTarget(new Route.Target(target.x, groundY, target.z));
    }

    /** "Mark target" pressed: remember what it's for (ownership checked now and again on marking). */
    public static void armMark(EntityPlayerMP player, PlannerMarkPacket packet) {
        if (!RemoteSessions.canUsePlanner(player) || RemoteSessions.isRemote(player)) {
            return;
        }
        if (packet.rampId >= 0) {
            Entity entity = player.world.getEntityByID(packet.rampId);
            if (!(entity instanceof EntityLaunchRamp) || !((EntityLaunchRamp) entity).isOwnedBy(player)) {
                status(player, "message.combat_drones.ramp.not_owner");
                return;
            }
        } else if (findOwnedUnit(player, packet.unitId) == null) {
            status(player, "message.combat_drones.planner.unit_gone");
            return;
        }
        PENDING_MARKS.put(player.getUniqueID(), new PendingMark(packet.rampId, packet.unitId, packet.draft,
                player.world.getTotalWorldTime() + MARK_TIMEOUT_TICKS));
        status(player, "message.combat_drones.planner.mark_armed");
    }

    /**
     * Right-click with the planner while a mark is armed: raytrace from the player's eyes (blocks and entities, up to
     * maxMarkDistance) and make the hit the Destroy target. An entity is marked where it stands right now; the strike
     * never follows it. Returns false if no mark was armed, so the click does its usual thing.
     */
    public static boolean tryMark(EntityPlayerMP player) {
        PendingMark mark = PENDING_MARKS.get(player.getUniqueID());
        if (mark == null || !RemoteSessions.canUsePlanner(player) || RemoteSessions.isRemote(player)) {
            return false;
        }
        if (player.world.getTotalWorldTime() > mark.expiresAt) {
            PENDING_MARKS.remove(player.getUniqueID());
            return false;
        }
        Vec3d eyes = player.getPositionEyes(1.0F);
        Vec3d end = eyes.add(player.getLook(1.0F).scale(GeneralConfig.maxMarkDistance));
        RayTraceResult hit = Raytrace.firstResult(player.world, eyes, end, player);
        if (hit == null) {
            status(player, "message.combat_drones.planner.mark_missed");
            return true;
        }
        PENDING_MARKS.remove(player.getUniqueID());
        Vec3d point = hit.entityHit != null ? new Vec3d(hit.entityHit.posX, hit.entityHit.posY, hit.entityHit.posZ) : hit.hitVec;
        Route draft = mark.draft;
        Route route = new Route(draft.getWaypoints(), Route.TerminalAction.DESTROY, draft.getLoiterRadius(), new Route.Target(point.x, point.y, point.z));
        player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.planner.target_marked", Math.round(point.distanceTo(eyes))), true);
        if (mark.rampId >= 0) {
            Entity entity = player.world.getEntityByID(mark.rampId);
            if (entity instanceof EntityLaunchRamp && ((EntityLaunchRamp) entity).isOwnedBy(player)) {
                // Saved unvalidated, like an unsent draft: Send and Launch validate it
                ((EntityLaunchRamp) entity).setRoute(route);
                openAll(player, mark.rampId);
            }
            return true;
        }
        EntityAircraft unit = findOwnedUnit(player, mark.unitId);
        VehicleType type = unit == null ? null : unit.getVehicleType();
        if (unit != null && unit.isDisabled()) {
            status(player, unit.disabledMessage());
        } else if (type != null) {
            // A unit in flight only ever gets a valid route
            String problem = RouteValidator.validate(route, unit.posX, unit.posZ, GeneralConfig.routeLimits(), allowedTerminals(type));
            if (problem != null) {
                status(player, problem);
            } else {
                unit.setRoute(route);
            }
        }
        openAll(player, -1);
        return true;
    }

    private static EntityAircraft findOwnedUnit(EntityPlayer player, int unitId) {
        Entity entity = player.world.getEntityByID(unitId);
        return entity instanceof EntityAircraft && !(entity instanceof EntityCruiseMissile) && !entity.isDead && player.getUniqueID().equals(((EntityAircraft) entity).getOwner())
                ? (EntityAircraft) entity : null;
    }

    private static void status(EntityPlayer player, String key) {
        player.sendStatusMessage(new TextComponentTranslation(key), true);
    }
}
