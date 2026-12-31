package io.github.duckysmacky.combatdrones.server.system;


import io.github.duckysmacky.combatdrones.common.entity.base.LockOnCarrier;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityRunway;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityLaunchRamp;
import io.github.duckysmacky.combatdrones.common.item.ItemRemoteController;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityCruiseMissile;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityHandFlownDrone;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityPilotBody;
import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.registry.ModItems;
import io.github.duckysmacky.combatdrones.common.config.LockOnSettings;
import io.github.duckysmacky.combatdrones.common.item.ItemMissileTablet;
import io.github.duckysmacky.combatdrones.common.network.toclient.LockProgressPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.LockWarningPacket;
import io.github.duckysmacky.combatdrones.common.network.ModNetwork;
import io.github.duckysmacky.combatdrones.common.network.toclient.RemoteSessionPacket;
import io.github.duckysmacky.combatdrones.common.rules.CameraView;
import io.github.duckysmacky.combatdrones.common.rules.LockOnAttempt;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import net.minecraft.command.CommandEffect;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAreaEffectCloud;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityTracker;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.projectile.EntityPotion;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.SPacketSetPassengers;
import net.minecraft.server.MinecraftServer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingSetAttackTargetEvent;
import net.minecraftforge.event.entity.living.PotionEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerPickupXpEvent;
import net.minecraftforge.event.world.ChunkWatchEvent;
import net.minecraftforge.event.world.ExplosionEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Server side of remote view and "Take control" for ramp units. Vanilla only streams chunks and entities around a
 * player's own entity, so during a session the real player rides the unit, invisible, while an
 * {@link EntityPilotBody} stands in for them at home and takes their hits. Ending a session (exit, death, logout,
 * the unit dying, dropping the Mission Planner) always puts the player back at home first. Meanwhile nothing around
 * the unit may affect the rider.
 *
 * <p>The player's home is also written to their persistent NBT, so a server crash mid-session still returns them
 * home on their next login.
 */
@Mod.EventBusSubscriber(modid = CombatDrones.MOD_ID)
public final class RemoteSessions {
    private static final String HOME_TAG = CombatDrones.MOD_ID + ":RemoteHome";

    enum Source {
        PLANNER, CONTROLLER, ADVANCED, DRONE, TABLET;

        boolean controller() {
            return this == CONTROLLER || this == ADVANCED;
        }

        @Nullable
        String problem(EntityPlayer player, @Nullable UUID vehicleId) {
            return problem(player.getHeldItemMainhand(), player.getHeldItemOffhand(),
                    player.getItemStackFromSlot(EntityEquipmentSlot.HEAD), vehicleId);
        }

        @Nullable
        String problem(ItemStack main, ItemStack off, ItemStack head, @Nullable UUID vehicleId) {
            if (this == ADVANCED) {
                if (!ItemRemoteController.advanced(main)) {
                    main = ItemStack.EMPTY;
                }
                if (!ItemRemoteController.advanced(off)) {
                    off = ItemStack.EMPTY;
                }
            }
            if (controller()) {
                return ItemRemoteController.equipmentProblem(main, off, head, vehicleId, true);
            }
            if (this == PLANNER && main.getItem() != ModItems.missionPlanner && off.getItem() != ModItems.missionPlanner) {
                return "message.combat_drones.remote.need_planner";
            }
            return null;
        }
    }

    private static final class Session {
        final EntityPlayerMP player;
        /** The ramp unit or hand-flown drone the player rides. */
        final Entity vehicle;
        final Source source;
        final boolean control;
        final EntityPilotBody body;
        @Nullable
        DamageSource forwardedSource;
        @Nullable
        DamageSource vehicleHit;
        final boolean wasInvisible;
        final boolean wasBurning;
        // Sensor units: the latest camera report from the client and the lock-on in progress
        final LockOnAttempt lockOn;
        boolean looking;
        float lookYaw;
        float lookPitch;
        float halfWidth;
        float halfHeight;
        boolean trigger;
        long lookTick;
        /** After an attempt ends (or is refused), LMB has to be let go before the next one. */
        boolean needsRelease;
        /** The player told that this attempt is after them, or null. */
        @Nullable
        EntityPlayerMP warned;
        /** Ticks the HUD keeps showing LOCKED after a lock-on. */
        int lockedShowTicks;
        float sentProgress;

        ItemStack advancedController() {
            boolean aircraft = vehicle instanceof EntityAircraft;
            UUID id = aircraft ? ((EntityAircraft) vehicle).getVehicleId() : vehicle.getUniqueID();
            for (EnumHand hand : EnumHand.values()) {
                ItemStack stack = player.getHeldItem(hand);
                if (id != null && ItemRemoteController.advanced(stack) && id.equals(ItemRemoteController.heldLink(stack, aircraft))) {
                    return stack;
                }
            }
            return ItemStack.EMPTY;
        }

        @Nullable
        EntityPlayerMP equippedPilot(EntityAircraft unit) {
            return source.problem(player, unit.getVehicleId()) == null ? player : null;
        }

        Session(EntityPlayerMP player, Entity vehicle, Source source, boolean control, EntityPilotBody body, boolean wasInvisible,
                boolean wasBurning) {
            this.player = player;
            this.vehicle = vehicle;
            this.source = source;
            this.control = control;
            this.body = body;
            this.wasInvisible = wasInvisible;
            this.wasBurning = wasBurning;
            LockOnSettings settings = vehicle instanceof LockOnCarrier ? ((LockOnCarrier) vehicle).getLockOnSettings() : new LockOnSettings(5.0, 60.0);
            lockOn = new LockOnAttempt(settings.holdTicks(), LOCK_ON_GRACE_TICKS);
        }
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    /** Camera directions older than this (ticks) no longer count toward a lock. */
    private static final int LOOK_STALE_TICKS = 5;
    /** Ticks a lock-on forgives the target slipping off the crosshair (camera reports arrive over the network). */
    private static final int LOCK_ON_GRACE_TICKS = 4;
    private static final int LOCKED_SHOW_TICKS = 30;
    /** How often a target being locked on hears about it, in ticks. */
    private static final int WARNING_INTERVAL_TICKS = 4;
    /** Bounds for the client's reported half field of view, in degrees. */
    private static final float MIN_HALF_VIEW = 1;
    private static final float MAX_HALF_VIEW = 60;
    /** How long after a session teleport newly sent chunks still get their entities re-checked for the player. */
    private static final int RETRACK_WINDOW_TICKS = 200;
    /** Players a session recently teleported, until when (server tick). */
    private static final Map<UUID, Integer> RETRACK_UNTIL = new HashMap<>();
    /** Of those, players sent a chunk this tick. */
    private static final Set<UUID> RETRACK_NOW = new HashSet<>();

    /** A projectile can retry the same hit after its first attempt sent the rider home. */
    private static final Map<UUID, Set<DamageSource>> VEHICLE_HITS = new HashMap<>();

    private RemoteSessions() {
    }

    /** Sessions themselves end at logout, which also starts a retrack window. */
    public static void clearRetracks() {
        RETRACK_UNTIL.clear();
        RETRACK_NOW.clear();
        VEHICLE_HITS.clear();
    }

    /** Take control on the runway, leaving launch checks until the pilot presses the motors key. */
    @Nullable
    public static String startParked(EntityPlayerMP player, EntityRunway runway) {
        if (!PlannerServer.isFlyable(player, runway)) {
            return "message.combat_drones.planner.unit_gone";
        }
        return startParked(player, runway, Source.PLANNER);
    }

    @Nullable
    public static String startLinked(EntityPlayerMP player, UUID link) {
        if (isRemote(player)) {
            return null; // a held right click asks more than once
        }
        return startLinked(player, link, Source.CONTROLLER);
    }

    @Nullable
    private static String startLinked(EntityPlayerMP player, UUID link, Source source) {
        Entity vehicle = findLinked(player.world, link);
        if (vehicle instanceof EntityLaunchRamp) {
            return startParked(player, (EntityLaunchRamp) vehicle, source);
        }
        if (vehicle instanceof EntityAircraft) {
            return start(player, (EntityAircraft) vehicle, true, source);
        }
        return "message.combat_drones.remote.missing";
    }

    public static void connectAdvanced(EntityPlayerMP player, ItemStack stack) {
        if (isRemote(player)) {
            return;
        }
        connectSlot(player, stack, ItemRemoteController.selected(stack), true);
    }

    /** Connects using {@code stack}: advanced uses its selected slot with fallback, normal handles aircraft and optional drones. */
    public static boolean connectHeld(EntityPlayerMP player, ItemStack stack, boolean allowDrone) {
        if (ItemRemoteController.advanced(stack)) {
            connectAdvanced(player, stack);
            return true;
        }
        UUID aircraft = ItemRemoteController.heldLink(stack, true);
        if (aircraft != null) {
            String problem = startLinked(player, aircraft);
            if (problem != null) {
                player.sendStatusMessage(new TextComponentTranslation(problem), true);
            }
            return true;
        }
        if (allowDrone) {
            UUID drone = ItemRemoteController.heldLink(stack, false);
            if (drone != null) {
                String problem = EntityHandFlownDrone.connect(player, drone, false);
                if (problem != null) {
                    player.sendStatusMessage(new TextComponentTranslation(problem), true);
                }
                return true;
            }
        }
        return false;
    }

    public static void togglePilot(EntityPlayerMP player) {
        if (isRemote(player) && !isDroneSession(player)) {
            end(player, null);
            return;
        }
        if (EntityHandFlownDrone.leavePilot(player)) {
            return;
        }
        EnumHand hand = ItemRemoteController.linkedHand(player.getHeldItemMainhand(), player.getHeldItemOffhand());
        if (hand == null || !connectHeld(player, player.getHeldItem(hand), true)) {
            player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.need_remote"), true);
        }
    }

    public static void switchSlot(EntityPlayerMP player, int slot) {
        Session session = SESSIONS.get(player.getUniqueID());
        if (session == null || session.source != Source.ADVANCED || slot < 1 || slot > ItemRemoteController.SLOTS) {
            return;
        }
        ItemStack stack = session.advancedController();
        if (stack.isEmpty() || player.getItemStackFromSlot(EntityEquipmentSlot.HEAD).getItem() != ModItems.fpvGoggles
                || !player.isEntityAlive() || player.getRidingEntity() != session.vehicle || session.body.isDead) {
            return;
        }
        if (ItemRemoteController.selected(stack) == slot) {
            return;
        }
        connectSlot(player, stack, slot, false);
    }

    private static void connectSlot(EntityPlayerMP player, ItemStack stack, int slot, boolean fallback) {
        String problem = ItemRemoteController.tryConnect(stack, slot, fallback, () -> {
            UUID aircraft = ItemRemoteController.heldLink(stack, true);
            return aircraft != null ? startLinked(player, aircraft, Source.ADVANCED)
                    : EntityHandFlownDrone.connect(player, ItemRemoteController.getLink(stack), true);
        });
        if (problem != null) {
            player.sendStatusMessage(new TextComponentTranslation(problem, slot), true);
        }
    }

    @Nullable
    public static Entity findLinked(World world, UUID link) {
        for (Entity entity : world.loadedEntityList) {
            if (entity.isDead) {
                continue;
            }
            if (entity instanceof EntityLaunchRamp) {
                EntityLaunchRamp station = (EntityLaunchRamp) entity;
                if (link.equals(station.getLoadout().vehicleId)) {
                    return station;
                }
            } else if (entity instanceof EntityAircraft && !(entity instanceof EntityCruiseMissile)) {
                EntityAircraft unit = (EntityAircraft) entity;
                if (!unit.isParked() && link.equals(unit.getVehicleId())) {
                    return unit;
                }
            }
        }
        return null;
    }

    @Nullable
    private static String startParked(EntityPlayerMP player, EntityLaunchRamp station, Source source) {
        if (!station.isOwnedBy(player)) {
            return "message.combat_drones.remote.not_owner";
        }
        if (!station.isLoaded() || station.getUnitHealth() <= 0) {
            return "message.combat_drones.planner.unit_gone";
        }
        String problem = source.problem(player, station.getLoadout().vehicleId);
        if (problem != null) {
            return problem;
        }
        if (source == Source.ADVANCED && station.isEmpDisabled()) {
            return "message.combat_drones.emp.disabled";
        }
        if (station.hasPilot()) {
            return "message.combat_drones.remote.busy";
        }
        EntityAircraft unit = station.park();
        if (unit == null) {
            return "message.combat_drones.planner.blocked";
        }
        problem = start(player, unit, true, source);
        if (problem != null) {
            unit.setDead();
        }
        return problem;
    }

    /**
     * Starts viewing (or, with {@code control}, flying) {@code unit}. Returns why it can't, as a translation key, or
     * null on success. The caller only finds the unit.
     */
    @Nullable
    public static String start(EntityPlayerMP player, EntityAircraft unit, boolean control) {
        return start(player, unit, control, Source.PLANNER);
    }

    @Nullable
    private static String start(EntityPlayerMP player, EntityAircraft unit, boolean control, Source source) {
        VehicleType type = unit.getVehicleType();
        if (unit.isDead || type == null || unit.world != player.world || !type.getCategory().isRampLaunched()) {
            return "message.combat_drones.planner.unit_gone";
        }
        if (!unit.isOwnedBy(player)) {
            return "message.combat_drones.remote.not_owner";
        }
        if (source.controller() && unit.isDisabled()) {
            return unit.disabledMessage();
        }
        String problem = source.problem(player, unit.getVehicleId());
        if (problem != null) {
            return problem;
        }
        if (control && type.getControl() == null) {
            return "message.combat_drones.remote.not_flyable";
        }
        Session other = sessionOf(unit);
        if (other != null ? other.player != player : source == Source.ADVANCED && unit.isBeingRidden()) {
            return "message.combat_drones.remote.busy";
        }
        Session current = SESSIONS.get(player.getUniqueID());
        if (control) {
            unit.setControllerFlight(source.controller());
        }
        if (current != null) {
            if (current.vehicle == unit && current.control == control) {
                return null; // a held right click asks more than once
            }
            if (current.vehicle == unit || (current.vehicle instanceof EntityHandFlownDrone && source != Source.ADVANCED)) {
                end(player, null);
            }
        }
        begin(player, unit, source, control);
        return null;
    }

    /**
     * Server: a cruise missile arriving over its strike point, flown by its owner from the Missile Control Tablet. Returns why
     * they can't take it (it then dives unguided), or null. Any other session they're in ends first.
     */
    @Nullable
    public static String startMissile(EntityPlayerMP player, EntityCruiseMissile missile) {
        if (missile.getPadId() == null || !ItemMissileTablet.isHoldingLinked(player, missile.getPadId())) {
            return "message.combat_drones.tablet.unguided";
        }
        if (SESSIONS.containsKey(player.getUniqueID())) {
            end(player, null);
        }
        begin(player, missile, Source.TABLET, true);
        return null;
    }

    /**
     * Server: a pilot takes off with a hand-flown drone (FPV). Same stand-in body as for ramp units, so the drone can
     * fly as far as its signal reaches: vanilla only streams the world and entities around the player's own entity.
     * The drone's own pilot checks (goggles, remote, signal from home) keep deciding when the link ends.
     */
    public static void startDrone(EntityPlayerMP player, EntityHandFlownDrone drone, boolean advanced) {
        begin(player, drone, advanced ? Source.ADVANCED : Source.DRONE, true);
    }

    /** Saves home, leaves a body there, hides the player and puts them on the vehicle. */
    private static void begin(EntityPlayerMP player, Entity vehicle, Source source, boolean control) {
        Session current = SESSIONS.remove(player.getUniqueID());
        if (current != null) {
            abandonLockOn(current);
            dismount(current);
            endControl(current);
            if (current.vehicle instanceof EntityHandFlownDrone) {
                ((EntityHandFlownDrone) current.vehicle).releasePilot(player, true);
            }
            mount(new Session(player, vehicle, source, control, current.body, current.wasInvisible, current.wasBurning));
            return;
        }

        if (player.isRiding()) {
            player.dismountRidingEntity();
        }
        NBTTagCompound home = new NBTTagCompound();
        home.setDouble("X", player.posX);
        home.setDouble("Y", player.posY);
        home.setDouble("Z", player.posZ);
        home.setFloat("Yaw", player.rotationYaw);
        home.setFloat("Pitch", player.rotationPitch);
        player.getEntityData().setTag(HOME_TAG, home);

        EntityPilotBody body = new EntityPilotBody(player.world, player);
        Session session = new Session(player, vehicle, source, control, body, player.isInvisible(), player.isBurning());
        SESSIONS.put(player.getUniqueID(), session);
        player.world.spawnEntity(body);
        player.setInvisible(true);
        mount(session);
    }

    /** Where the player left their body (server), or null when they aren't in a session. */
    @Nullable
    public static Vec3d homeOf(EntityPlayer player) {
        NBTTagCompound data = player.getEntityData();
        if (!SESSIONS.containsKey(player.getUniqueID()) || !data.hasKey(HOME_TAG)) {
            return null;
        }
        NBTTagCompound home = data.getCompoundTag(HOME_TAG);
        return new Vec3d(home.getDouble("X"), home.getDouble("Y"), home.getDouble("Z"));
    }

    /** True while the player flies a hand-flown drone from a body (as opposed to a ramp unit session). */
    public static boolean isDroneSession(EntityPlayer player) {
        Session session = SESSIONS.get(player.getUniqueID());
        return session != null && session.vehicle instanceof EntityHandFlownDrone;
    }

    @Nullable
    public static EntityAircraft plannerUnit(EntityPlayerMP player) {
        Session session = SESSIONS.get(player.getUniqueID());
        if (session == null || session.source != Source.PLANNER
                || session.vehicle.isDead || Source.PLANNER.problem(player, null) != null) {
            return null;
        }
        return (EntityAircraft) session.vehicle;
    }

    private static void mount(Session session) {
        SESSIONS.put(session.player.getUniqueID(), session);
        EntityPlayerMP player = session.player;
        player.connection.setPlayerLocation(session.vehicle.posX, session.vehicle.posY, session.vehicle.posZ, player.rotationYaw, player.rotationPitch);
        retrackAfterTeleport(player);
        // Shift may still be held from the click that got us here, and vanilla dismounts a sneaking rider
        player.setSneaking(false);
        player.startRiding(session.vehicle, true);
        NBTTagCompound home = player.getEntityData().getCompoundTag(HOME_TAG);
        ModNetwork.CHANNEL.sendTo(new RemoteSessionPacket(session.vehicle.getEntityId(), session.control,
                session.vehicle instanceof EntityHandFlownDrone, session.source.controller(),
                session.source == Source.ADVANCED ? ItemRemoteController.selected(session.advancedController()) : 0,
                home.getDouble("X"), home.getDouble("Y"), home.getDouble("Z")), player);
    }

    /** Ends the player's session, if any, and puts them back where they left their body. */
    public static void end(EntityPlayerMP player, @Nullable String message) {
        Session session = SESSIONS.remove(player.getUniqueID());
        if (session == null) {
            return;
        }
        if (session.vehicleHit != null) {
            rememberVehicleHit(player.getUniqueID(), session.vehicleHit);
        }
        abandonLockOn(session);
        dismount(session);
        endControl(session);
        returnHome(player);
        clearRiderHazards(session);
        player.setInvisible(session.wasInvisible);
        session.body.setDead();
        if (session.vehicle instanceof EntityHandFlownDrone) {
            // Ended from here (death, logout, drone gone): the drone lets go of its pilot too. Ending from the drone's
            // side has already cleared its pilot, so this does nothing then.
            ((EntityHandFlownDrone) session.vehicle).releasePilot(player, false);
        }
        if (player.hasDisconnected()) {
            return; // logging out: they're saved at home, nobody left to tell
        }
        resyncTracked(player);
        ModNetwork.CHANNEL.sendTo(new RemoteSessionPacket(-1, false, false, false, 0, 0, 0, 0), player);
        if (message != null) {
            player.sendStatusMessage(new TextComponentTranslation(message), true);
        }
    }

    private static void dismount(Session session) {
        EntityPlayerMP player = session.player;
        if (player.getRidingEntity() == session.vehicle) {
            player.dismountRidingEntity();
            // Tell the client about the dismount before the teleport, or it would apply the teleport while still
            // riding and snap back onto the unit. Watchers too: they'd lose the teleport the same way and, once the
            // unit is gone, see the (now visible) player standing where it went down.
            SPacketSetPassengers passengers = new SPacketSetPassengers(session.vehicle);
            player.connection.sendPacket(passengers);
            player.getServerWorld().getEntityTracker().sendToTracking(session.vehicle, passengers);
        }
    }

    private static void endControl(Session session) {
        if (session.control && session.vehicle instanceof EntityAircraft && !session.vehicle.isDead) {
            ((EntityAircraft) session.vehicle).endControl();
        }
    }

    /** Fire and lost air picked up at the vehicle must not follow the player home. */
    private static void clearRiderHazards(Session session) {
        if (!session.wasBurning) {
            session.player.extinguish();
        }
        session.player.setAir(300);
    }

    /** Teleports the player to their saved home and forgets it. */
    private static void returnHome(EntityPlayerMP player) {
        NBTTagCompound data = player.getEntityData();
        if (!data.hasKey(HOME_TAG)) {
            return;
        }
        NBTTagCompound home = data.getCompoundTag(HOME_TAG);
        data.removeTag(HOME_TAG);
        player.connection.setPlayerLocation(home.getDouble("X"), home.getDouble("Y"), home.getDouble("Z"), home.getFloat("Yaw"), home.getFloat("Pitch"));
        player.fallDistance = 0;
        retrackAfterTeleport(player);
    }

    /**
     * Vanilla quirk: after a teleport the tracker checks which entities the player should see right away, before the
     * chunks there count as sent, so it skips them all. Moving entities re-check themselves soon; still ones (launch
     * ramps, stand-in bodies) stayed invisible until the player walked a few blocks. So for a while after a session
     * teleport, every chunk sent to the player triggers a fresh check.
     */
    private static void retrackAfterTeleport(EntityPlayerMP player) {
        RETRACK_UNTIL.put(player.getUniqueID(), player.server.getTickCounter() + RETRACK_WINDOW_TICKS);
    }

    /**
     * The other half of the same quirk: the client can come back holding stale copies of entities the server still
     * counts as tracked (no longer in their chunk's entity list, so never drawn), and the server never resends them.
     * Drop every copy and resend: what's in view right away (re-adding in the same tick cancels the queued destroy and
     * the spawn replaces the old copy), the rest as its chunk arrives during the retrack window.
     */
    private static void resyncTracked(EntityPlayerMP player) {
        EntityTracker tracker = player.getServerWorld().getEntityTracker();
        tracker.removePlayerFromTrackers(player);
        tracker.updateVisibility(player);
    }

    @SubscribeEvent
    public static void onChunkWatch(ChunkWatchEvent.Watch event) {
        if (RETRACK_UNTIL.containsKey(event.getPlayer().getUniqueID())) {
            RETRACK_NOW.add(event.getPlayer().getUniqueID());
        }
    }

    private static void retrackWatchers(MinecraftServer server) {
        for (UUID playerId : RETRACK_NOW) {
            EntityPlayerMP player = server.getPlayerList().getPlayerByUUID(playerId);
            if (player != null) {
                player.getServerWorld().getEntityTracker().updateVisibility(player);
            }
        }
        RETRACK_NOW.clear();
        RETRACK_UNTIL.values().removeIf(until -> server.getTickCounter() > until);
    }

    public static boolean isRemote(EntityPlayer player) {
        return SESSIONS.containsKey(player.getUniqueID());
    }

    /** The player flying {@code unit} under "Take control", or null if it's on autopilot. */
    @Nullable
    public static EntityPlayerMP controllerOf(EntityAircraft unit) {
        Session session = sessionOf(unit);
        return session != null && session.control ? session.equippedPilot(unit) : null;
    }

    /** The player in {@code unit}'s session, flying it or just watching, or null. */
    @Nullable
    public static EntityPlayerMP sessionPlayerOf(EntityAircraft unit) {
        Session session = sessionOf(unit);
        return session == null ? null : session.equippedPilot(unit);
    }

    @Nullable
    private static Session sessionOf(Entity unit) {
        for (Session session : SESSIONS.values()) {
            if (session.vehicle == unit) {
                return session;
            }
        }
        return null;
    }

    /** Whether this body's pilot flies over a fiber: nothing is transmitted, so no radio static and nothing to detect. */
    public static boolean isRadioSilent(EntityPilotBody body) {
        for (Session session : SESSIONS.values()) {
            if (session.body == body && session.vehicle instanceof EntityHandFlownDrone) {
                VehicleType type = ((EntityHandFlownDrone) session.vehicle).getVehicleType();
                return type != null && type.isFiberOptic();
            }
        }
        return false;
    }

    /** The body standing in for a player in a session, or null. */
    @Nullable
    public static EntityPilotBody bodyOf(EntityPlayer player) {
        Session session = SESSIONS.get(player.getUniqueID());
        return session == null ? null : session.body;
    }

    public static boolean hasBody(EntityPilotBody body) {
        for (Session session : SESSIONS.values()) {
            if (session.body == body) {
                return true;
            }
        }
        return false;
    }

    /** A hit can start a fall or destroy the unit. Only keep its source if the session actually ends. */
    public static void onVehicleHit(Entity unit, DamageSource source, Runnable shotDown) {
        Session session = sessionOf(unit);
        if (session == null) {
            shotDown.run();
            return;
        }

        DamageSource previous = session.vehicleHit;
        session.vehicleHit = source;
        try {
            shotDown.run();
        } finally {
            session.vehicleHit = previous;
        }
    }

    /** Vanilla reuses these sources for unrelated hits, including hazards at home. */
    private static final DamageSource[] SHARED_SOURCES = {
            DamageSource.IN_FIRE, DamageSource.LIGHTNING_BOLT, DamageSource.ON_FIRE, DamageSource.LAVA,
            DamageSource.HOT_FLOOR, DamageSource.IN_WALL, DamageSource.CRAMMING, DamageSource.DROWN,
            DamageSource.STARVE, DamageSource.CACTUS, DamageSource.FALL, DamageSource.FLY_INTO_WALL,
            DamageSource.OUT_OF_WORLD, DamageSource.GENERIC, DamageSource.MAGIC, DamageSource.WITHER,
            DamageSource.ANVIL, DamageSource.FALLING_BLOCK, DamageSource.DRAGON_BREATH, DamageSource.FIREWORKS
    };

    static void rememberVehicleHit(UUID player, DamageSource source) {
        for (DamageSource shared : SHARED_SOURCES) {
            if (source == shared) {
                return;
            }
        }
        VEHICLE_HITS.computeIfAbsent(player, id -> Collections.newSetFromMap(new IdentityHashMap<>())).add(source);
    }

    /** A unit is about to leave the world (destroyed, detonating): get its rider home before anything goes off. */
    public static void onUnitRemoved(Entity unit) {
        endOn(unit, "message.combat_drones.remote.unit_lost");
    }

    /** Ends whatever session (flying or watching) is on this unit, telling the player why. */
    static void endOn(Entity unit, String message) {
        Session session = sessionOf(unit);
        if (session != null) {
            end(session.player, message);
        }
    }

    /** Damage to a stand-in body goes to its real player. Returns whether there was one to hurt. */
    public static boolean hurtThroughBody(EntityPilotBody body, DamageSource source, float amount) {
        for (Session session : SESSIONS.values()) {
            if (session.body == body) {
                DamageSource previous = session.forwardedSource;
                session.forwardedSource = source;
                try {
                    session.player.attackEntityFrom(source, amount);
                } finally {
                    session.forwardedSource = previous;
                }
                return true;
            }
        }
        return false;
    }

    public static boolean usesController(EntityPlayer player) {
        Session session = SESSIONS.get(player.getUniqueID());
        return session != null && session.source.controller();
    }

    public static boolean canUsePlanner(EntityPlayer player) {
        return !usesController(player) && Source.PLANNER.problem(player, null) == null;
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            VEHICLE_HITS.clear();
            return;
        }
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server != null && !RETRACK_UNTIL.isEmpty()) {
            retrackWatchers(server);
        }
        if (SESSIONS.isEmpty()) {
            return;
        }
        for (Session session : new ArrayList<>(SESSIONS.values())) {
            EntityPlayerMP player = session.player;
            String problem = session.vehicle instanceof EntityAircraft
                    ? session.source.problem(player, ((EntityAircraft) session.vehicle).getVehicleId()) : null;
            if (!player.isEntityAlive() || player.hasDisconnected()) {
                end(player, null);
            } else if (session.vehicle.isDead || session.vehicle.world != player.world) {
                end(player, "message.combat_drones.remote.unit_lost");
            } else if (session.vehicle instanceof EntityCruiseMissile) {
                UUID padId = ((EntityCruiseMissile) session.vehicle).getPadId();
                if (padId == null || !ItemMissileTablet.isHoldingLinked(player, padId)) {
                    end(player, "message.combat_drones.remote.need_tablet"); // it dives on, unguided
                } else if (player.getRidingEntity() != session.vehicle || session.body.isDead) {
                    end(player, "message.combat_drones.remote.link_lost");
                } else {
                    player.setInvisible(true);
                    clearRiderHazards(session);
                }
            } else if (problem != null) {
                end(player, problem);
            } else if (session.source == Source.ADVANCED && session.vehicle instanceof EntityHandFlownDrone && session.advancedController().isEmpty()) {
                end(player, "message.combat_drones.need_remote");
            } else if (player.getRidingEntity() != session.vehicle || session.body.isDead) {
                end(player, "message.combat_drones.remote.link_lost");
            } else {
                // Potion updates reset the invisible flag whenever any effect changes
                player.setInvisible(true);
                clearRiderHazards(session);
                updateLock(session);
            }
        }
    }

    /** Server: a sensor controller's camera report (UAV in Scan mode under Take control, or hand-flown Recon Drone). */
    public static void onReconLook(EntityPlayerMP player, int unitId, float yaw, float pitch, float halfWidth, float halfHeight, boolean trigger) {
        Session session = SESSIONS.get(player.getUniqueID());
        VehicleType type = session == null || !(session.vehicle instanceof LockOnCarrier) ? null : ((LockOnCarrier) session.vehicle).getVehicleType();
        if (type == null || !type.isSensor() || session.vehicle.getEntityId() != unitId || !Float.isFinite(yaw) || !Float.isFinite(pitch)
                || !Float.isFinite(halfWidth) || !Float.isFinite(halfHeight)) {
            return;
        }
        if (session.vehicle instanceof EntityAircraft && !canScanUnit(session)) {
            return;
        }
        session.looking = true;
        session.lookYaw = yaw;
        session.lookPitch = Math.max(-90, Math.min(90, pitch));
        session.halfWidth = Math.max(MIN_HALF_VIEW, Math.min(MAX_HALF_VIEW, halfWidth));
        session.halfHeight = Math.max(MIN_HALF_VIEW, Math.min(MAX_HALF_VIEW, halfHeight));
        session.trigger = trigger;
        session.lookTick = player.world.getTotalWorldTime();
    }

    /** The viewer's camera report is recent enough to act on. */
    private static boolean hasFreshLook(Session session) {
        return session.looking && session.player.world.getTotalWorldTime() - session.lookTick <= LOOK_STALE_TICKS;
    }

    /** True when {@code session} is controlling a ramp-unit sensor in Scan mode (not View, Flight, or switching). */
    private static boolean canScanUnit(Session session) {
        if (!(session.vehicle instanceof EntityAircraft)) {
            return true;
        }
        EntityAircraft unit = (EntityAircraft) session.vehicle;
        return session.control && session.equippedPilot(unit) != null && unit.isSecondaryMode() && !unit.isModeSwitching();
    }

    /** Whether someone is actively scanning through {@code unit}'s camera right now. */
    static boolean isWatched(EntityAircraft unit) {
        Session session = sessionOf(unit);
        return session != null && canScanUnit(session) && hasFreshLook(session);
    }

    /** Whether {@code target} is on the screen of whoever scans through {@code unit} (seen from {@code eye}). */
    static boolean isOnScreen(EntityAircraft unit, Vec3d eye, Entity target) {
        Session session = sessionOf(unit);
        return session != null && canScanUnit(session) && hasFreshLook(session) && CameraView.contains(session.lookYaw, session.lookPitch, target.posX - eye.x,
                target.posY + target.height / 2 - eye.y, target.posZ - eye.z, session.halfWidth, session.halfHeight);
    }

    /**
     * Runs the lock-on for a recon viewer. Pressing LMB with an enemy under the crosshair starts an attempt on them
     * (if the UAV has a charge and room for another lock-on); holding the crosshair on them with LMB down for
     * lockOnHoldSeconds locks on. Letting go or losing them fails it. Either way the attempt uses a charge.
     */
    private static void updateLock(Session session) {
        if (!(session.vehicle instanceof LockOnCarrier)) {
            return;
        }
        Entity unit = session.vehicle;
        LockOnCarrier carrier = (LockOnCarrier) unit;
        VehicleType type = carrier.getVehicleType();
        UUID owner = carrier.getOwner();
        if (type == null || !type.isSensor() || owner == null) {
            return;
        }
        if (carrier.isDisabled() || !canScanUnit(session)) {
            abandonLockOn(session);
            return;
        }
        LockOnSettings settings = carrier.getLockOnSettings();
        if (unit instanceof EntityHandFlownDrone) {
            // A drone's camera is fixed to the airframe: aim from the server's orientation, not the client's report
            // (which only brings the trigger and the view size)
            float[] look = ((EntityHandFlownDrone) unit).cameraYawPitch();
            session.lookYaw = look[0];
            session.lookPitch = look[1];
        }
        boolean fresh = hasFreshLook(session);
        if (!session.trigger) {
            session.needsRelease = false;
        }
        if (session.lockOn.isRunning()) {
            Entity target = unit.world.getEntityByID(session.lockOn.getTarget());
            boolean onTarget = fresh && target != null && ReconIntel.isEnemy(owner, target, settings.trackNonPlayers)
                    && aimAngle(session, unit, target, settings) >= 0;
            LockOnAttempt.Result result = session.lockOn.tick(onTarget, session.trigger);
            if (result == LockOnAttempt.Result.LOCKED) {
                carrier.spendLockCharge();
                ReconIntel.lock(owner, target, unit.getUniqueID(), warnSource(unit), settings);
                session.lockedShowTicks = LOCKED_SHOW_TICKS;
                session.needsRelease = true;
                session.player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.recon.locked", target.getName()), true);
            } else if (result == LockOnAttempt.Result.FAILED) {
                carrier.spendLockCharge();
                session.needsRelease = true;
                session.player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.recon.lock_failed"), true);
            }
        } else if (fresh && session.trigger && !session.needsRelease && settings.lockOnEnabled) {
            Entity candidate = lockCandidate(session, unit, owner, settings);
            if (candidate != null) {
                String refused = carrier.getLockCharges() <= 0 ? "message.combat_drones.recon.no_charges"
                        : settings.maxActiveLockOns > 0 && ReconIntel.activeLockOns(unit.getUniqueID()) >= settings.maxActiveLockOns
                        ? "message.combat_drones.recon.lock_limit" : null;
                if (refused == null) {
                    session.lockOn.start(candidate.getEntityId());
                } else {
                    session.needsRelease = true;
                    session.player.sendStatusMessage(new TextComponentTranslation(refused), true);
                }
            }
        }
        warnTarget(session, unit, settings);
        float progress;
        if (session.lockedShowTicks > 0) {
            session.lockedShowTicks--;
            progress = 1;
        } else {
            // Just started reads as a sliver, so the client knows an attempt is on
            progress = session.lockOn.isRunning() ? Math.max(0.01F, (float) session.lockOn.getProgress()) : 0;
        }
        // Only on change, in 5% steps
        if (Math.abs(progress - session.sentProgress) >= 0.05F || (progress == 0) != (session.sentProgress == 0) || (progress >= 1) != (session.sentProgress >= 1)) {
            session.sentProgress = progress;
            ModNetwork.CHANNEL.sendTo(new LockProgressPacket(progress), session.player);
        }
    }

    /** Leaving the camera (or the unit going down) mid-attempt counts as a failed one. */
    private static void abandonLockOn(Session session) {
        if (session.lockOn.isRunning() && session.vehicle instanceof LockOnCarrier) {
            session.lockOn.start(LockOnAttempt.NONE);
            ((LockOnCarrier) session.vehicle).spendLockCharge();
        }
        if (session.vehicle instanceof LockOnCarrier) {
            warnTarget(session, session.vehicle, ((LockOnCarrier) session.vehicle).getLockOnSettings());
        }
    }

    /**
     * Keeps the player a running attempt is after (with lockOnWarning) told how far it is, every few ticks, and tells
     * them when it stops.
     */
    private static void warnTarget(Session session, Entity unit, LockOnSettings settings) {
        Entity target = session.lockOn.isRunning() && settings.lockOnWarning ? unit.world.getEntityByID(session.lockOn.getTarget()) : null;
        EntityPlayerMP warned = target == null ? null : ReconIntel.warneeOf(target);
        if (session.warned != null && session.warned != warned && !session.warned.hasDisconnected()) {
            ModNetwork.CHANNEL.sendTo(new LockWarningPacket(false, 0, warnSource(unit)), session.warned);
        }
        if (warned != null && (warned != session.warned || unit.ticksExisted % WARNING_INTERVAL_TICKS == 0)) {
            ModNetwork.CHANNEL.sendTo(new LockWarningPacket(false, Math.max(0.01F, (float) session.lockOn.getProgress()), warnSource(unit)), warned);
        }
        session.warned = warned;
    }

    /** Which vehicle the target's banner names: a hand-flown Recon Drone or a Recon UAV. */
    private static int warnSource(Entity unit) {
        return unit instanceof EntityHandFlownDrone ? LockWarningPacket.RECON_DRONE : LockWarningPacket.UAV;
    }

    /** The enemy closest to the crosshair that a lock-on could start on (not one this owner already has), or null. */
    @Nullable
    private static Entity lockCandidate(Session session, Entity unit, UUID owner, LockOnSettings settings) {
        Vec3d eye = ReconIntel.sensorPosition(unit);
        AxisAlignedBB area = new AxisAlignedBB(eye.x, eye.y, eye.z, eye.x, eye.y, eye.z).grow(settings.lockOnRange);
        Entity best = null;
        double bestAngle = Double.MAX_VALUE;
        for (Entity target : unit.world.getEntitiesWithinAABB(Entity.class, area, entity -> ReconIntel.isEnemy(owner, entity, settings.trackNonPlayers))) {
            if (ReconIntel.isLockedBy(owner, target.getUniqueID())) {
                continue;
            }
            double angle = aimAngle(session, unit, target, settings);
            if (angle >= 0 && angle < bestAngle) {
                best = target;
                bestAngle = angle;
            }
        }
        return best;
    }

    /**
     * Degrees between the camera line and {@code target} if it counts as under the crosshair (within lockOnConeDegrees,
     * or the camera line passes through its hitbox grown by lockOnAimMargin) in range and in sight; else -1.
     */
    private static double aimAngle(Session session, Entity unit, Entity target, LockOnSettings settings) {
        Vec3d eye = ReconIntel.sensorPosition(unit);
        double range = settings.lockOnRange;
        if (target.getDistanceSq(eye.x, eye.y, eye.z) > range * range) {
            return -1;
        }
        Vec3d look = Vec3d.fromPitchYaw(session.lookPitch, session.lookYaw);
        Vec3d toTarget = new Vec3d(target.posX - eye.x, target.posY + target.height / 2 - eye.y, target.posZ - eye.z);
        double angle = LockOnAttempt.angleBetween(look.x, look.y, look.z, toTarget.x, toTarget.y, toTarget.z);
        boolean aimed = angle <= settings.lockOnConeDegrees
                || target.getEntityBoundingBox().grow(settings.lockOnAimMargin).calculateIntercept(eye, eye.add(look.scale(range))) != null;
        return aimed && ReconIntel.hasLineOfSight(unit.world, eye, target) ? angle : -1;
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        // Runs before vanilla saves the player and removes their mount, so they're saved at home, unit untouched
        if (event.player instanceof EntityPlayerMP) {
            end((EntityPlayerMP) event.player, null);
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        // A crash mid-session saved them at the unit: send them home
        if (event.player instanceof EntityPlayerMP && event.player.getEntityData().hasKey(HOME_TAG)) {
            EntityPlayerMP player = (EntityPlayerMP) event.player;
            player.dismountRidingEntity();
            player.setInvisible(false);
            returnHome(player);
        }
    }

    /** Dying mid-session: back home first, so the items drop there and not under the unit. */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntityLiving() instanceof EntityPlayerMP) {
            end((EntityPlayerMP) event.getEntityLiving(), null);
        }
    }

    /** A vehicle can die and send its rider home before the blast reaches their entry in the list. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!event.getWorld().isRemote) {
            event.getAffectedEntities().removeIf(entity -> entity instanceof EntityPlayerMP && isRemote((EntityPlayerMP) entity));
        }
    }

    /** Vanilla uses OUT_OF_WORLD for both /kill and the void under the vehicle. */
    static boolean blocksDamage(UUID player, boolean remote, @Nullable DamageSource forwarded, DamageSource source, float amount) {
        if (source == forwarded || (source == DamageSource.OUT_OF_WORLD && amount == Float.MAX_VALUE)) {
            return false;
        }
        Set<DamageSource> hits = VEHICLE_HITS.get(player);
        return remote || (hits != null && hits.contains(source));
    }

    private static boolean blocksDamage(Entity entity, DamageSource source, float amount) {
        if (!(entity instanceof EntityPlayerMP)) {
            return false;
        }
        UUID player = entity.getUniqueID();
        Session session = SESSIONS.get(player);
        return blocksDamage(player, session != null, session == null ? null : session.forwardedSource, source, amount);
    }

    /** Attacks on the rider's hitbox go to the unit. Explosions already hit it directly. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttack(LivingAttackEvent event) {
        DamageSource source = event.getSource();
        if (!blocksDamage(event.getEntityLiving(), source, event.getAmount())) {
            return;
        }
        event.setCanceled(true);
        Session session = SESSIONS.get(event.getEntityLiving().getUniqueID());
        if (session != null && source.getTrueSource() != null && source.getTrueSource() != session.player && !source.isExplosion()) {
            session.vehicle.attackEntityFrom(source, event.getAmount());
        }
    }

    /** Some mods skip the attack event. Check again before armour and before health changes. */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onHurt(LivingHurtEvent event) {
        if (blocksDamage(event.getEntityLiving(), event.getSource(), event.getAmount())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onDamage(LivingDamageEvent event) {
        if (blocksDamage(event.getEntityLiving(), event.getSource(), event.getAmount())) {
            event.setCanceled(true);
        }
    }

    /**
     * Gas clouds, splash potions, beacons and the like find the rider at the unit. Effects from a hit on the body
     * (a Totem of Undying) and from /effect still apply.
     */
    @SubscribeEvent
    public static void onPotionApplicable(PotionEvent.PotionApplicableEvent event) {
        Session session = SESSIONS.get(event.getEntityLiving().getUniqueID());
        if (session != null && session.player == event.getEntityLiving() && session.forwardedSource == null
                && !isCalledFrom(CommandEffect.class)) {
            event.setResult(Event.Result.DENY);
        }
    }

    /** Instant Health from a splash potion or cloud heals directly, without adding an effect. */
    @SubscribeEvent
    public static void onHeal(LivingHealEvent event) {
        if (event.getEntityLiving() instanceof EntityPlayerMP && isRemote((EntityPlayer) event.getEntityLiving())
                && isCalledFrom(EntityPotion.class, EntityAreaEffectCloud.class)) {
            event.setCanceled(true);
        }
    }

    /** Whether one of {@code callers} is on the stack: the events above don't say who is applying the effect. */
    static boolean isCalledFrom(Class<?>... callers) {
        for (StackTraceElement frame : new Throwable().getStackTrace()) {
            for (Class<?> caller : callers) {
                if (frame.getClassName().equals(caller.getName())) {
                    return true;
                }
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onItemPickup(EntityItemPickupEvent event) {
        if (isRemote(event.getEntityPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onXpPickup(PlayerPickupXpEvent event) {
        if (isRemote(event.getEntityPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent event) {
        if (event.isCancelable() && isRemote(event.getEntityPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlayerAttack(AttackEntityEvent event) {
        if (isRemote(event.getEntityPlayer())) {
            event.setCanceled(true);
        }
    }

    /** Mobs near the unit ignore the invisible rider. */
    @SubscribeEvent
    public static void onSetTarget(LivingSetAttackTargetEvent event) {
        if (event.getTarget() instanceof EntityPlayer && isRemote((EntityPlayer) event.getTarget()) && event.getEntityLiving() instanceof EntityLiving) {
            ((EntityLiving) event.getEntityLiving()).setAttackTarget(null);
        }
    }
}
