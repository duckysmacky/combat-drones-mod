package io.github.duckysmacky.combatdrones.common.entity.vehicle;

import io.github.duckysmacky.combatdrones.common.config.GeneralConfig;
import io.github.duckysmacky.combatdrones.common.config.StatesConfig;
import io.github.duckysmacky.combatdrones.common.config.StationsConfig;

import io.github.duckysmacky.combatdrones.common.component.AirSeekerComponent;
import io.github.duckysmacky.combatdrones.common.component.FlareDispenser;
import io.github.duckysmacky.combatdrones.common.component.ModeController;
import io.github.duckysmacky.combatdrones.common.component.RouteNavigator;
import io.github.duckysmacky.combatdrones.common.component.WeaponSystem;
import io.github.duckysmacky.combatdrones.common.component.SyncedLockCharges;
import io.github.duckysmacky.combatdrones.common.entity.base.LockOnCarrier;
import io.github.duckysmacky.combatdrones.common.entity.base.VehicleEntity;
import io.github.duckysmacky.combatdrones.common.entity.base.VehicleState;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityBomb;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityCargoCrate;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityFlare;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityProjectile;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityEmpStation;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityLaunchRamp;
import io.github.duckysmacky.combatdrones.common.entity.station.EntitySamLauncher;
import io.github.duckysmacky.combatdrones.common.util.DamageEffects;
import io.github.duckysmacky.combatdrones.common.util.Exhaust;
import io.github.duckysmacky.combatdrones.common.util.Feedback;
import io.github.duckysmacky.combatdrones.common.util.Raytrace;
import io.github.duckysmacky.combatdrones.common.util.VehicleExplosion;
import io.github.duckysmacky.combatdrones.common.world.ChunkAnchor;
import io.github.duckysmacky.combatdrones.server.system.Emp;
import io.github.duckysmacky.combatdrones.server.system.ReconIntel;
import io.github.duckysmacky.combatdrones.server.system.RemoteSessions;
import io.github.duckysmacky.combatdrones.server.system.StingerServer;
import com.google.common.base.Optional;
import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.config.LockOnSettings;
import io.github.duckysmacky.combatdrones.common.item.ItemVehicle;
import io.github.duckysmacky.combatdrones.common.registry.ModSounds;
import io.github.duckysmacky.combatdrones.common.network.toclient.GunFirePacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.EffectPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.LockWarningPacket;
import io.github.duckysmacky.combatdrones.common.network.ModNetwork;
import io.github.duckysmacky.combatdrones.common.network.toclient.EngineSoundPacket;
import io.github.duckysmacky.combatdrones.server.system.PlannerServer;
import io.github.duckysmacky.combatdrones.common.network.RouteCodec;
import io.github.duckysmacky.combatdrones.common.rules.AirSeeker;
import io.github.duckysmacky.combatdrones.common.physics.DownedFall;
import io.github.duckysmacky.combatdrones.common.rules.DroneSystems;
import io.github.duckysmacky.combatdrones.common.physics.FixedWingFlight;
import io.github.duckysmacky.combatdrones.common.physics.HandFlownFlight;
import io.github.duckysmacky.combatdrones.common.rules.ModeSwitch;
import io.github.duckysmacky.combatdrones.common.physics.Route;
import io.github.duckysmacky.combatdrones.common.physics.RouteAutopilot;
import io.github.duckysmacky.combatdrones.common.physics.RunwayOps;
import io.github.duckysmacky.combatdrones.common.data.AerialBombType;
import io.github.duckysmacky.combatdrones.common.data.CargoCrate;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.data.VehicleTypes;
import io.github.duckysmacky.combatdrones.common.data.Loadout;
import io.github.duckysmacky.combatdrones.common.data.RocketType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.MoverType;
import net.minecraft.init.SoundEvents;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSourceIndirect;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import javax.vecmath.Quat4d;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A fixed-wing unit in flight or under remote control on its station. While parked, the station owns the unit
 * and its contents, and this entity provides the pilot's camera.
 */
public class EntityAircraft extends VehicleEntity implements LockOnCarrier {
    /** Blocks the autopilot keeps above the terrain it's about to fly over. */
    private static final double TERRAIN_CLEARANCE = 6;
    /** How far ahead (in ticks of flight) the terrain floor looks. */
    private static final int TERRAIN_LOOKAHEAD_TICKS = 30;
    /** Movement lost to a collision beyond this (blocks/tick) counts as a crash. */
    private static final double CRASH_THRESHOLD = 0.1;
    private static final double RENDER_DISTANCE = 160.0;
    /** Within this distance of its runway a returning plane checks the runway is still there and free. */
    private static final double RUNWAY_CHECK_RANGE = 128;
    /** Manual input older than this (ticks) is treated as a centred stick. */
    protected static final int STALE_INPUT_TICKS = 10;
    private static final int DESIGNATE_COOLDOWN_TICKS = 10;
    /** Farthest crosshair point (blocks from the unit) the gunner's shots are aimed at; the client looks up to 512. */
    public static final double GUNNER_AIM_RANGE = 544;
    // Client smoothing: share of the remaining rotation / position error taken out each tick, and the error beyond
    // which it just jumps (teleport, chunk reload)
    private static final float ROTATION_SMOOTHING = 0.5F;
    private static final double POSITION_CORRECTION = 0.3;
    private static final double SNAP_DISTANCE = 8.0;

    enum Power {
        PARKED, ON, OFF;

        Power toggle(double fuel) {
            if (fuel <= 0) {
                return this;
            }
            return this == ON ? OFF : ON;
        }

        static Power read(NBTTagCompound tag) {
            return tag.getBoolean("EngineOff") ? OFF : ON;
        }
    }

    private static final Power[] POWERS = Power.values();
    private static final DataParameter<Integer> POWER = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.VARINT);
    private static final DataParameter<Float> BANK = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.FLOAT);
    private static final DataParameter<Float> FUEL_FRACTION = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.FLOAT);
    // Exact flight state for clients: vanilla sends rotations as bytes (1.4° steps), which made the camera judder
    private static final DataParameter<Float> HEADING = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.FLOAT);
    private static final DataParameter<Float> PITCH = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.FLOAT);
    private static final DataParameter<Float> SPEED = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.FLOAT);
    /** Where it's diving (designated point or the autopilot's strike point), for the pilot's marker. */
    private static final DataParameter<Optional<BlockPos>> STRIKE_POINT = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.OPTIONAL_BLOCK_POS);
    private static final DataParameter<Boolean> BOOSTING = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.BOOLEAN);
    private static final DataParameter<Boolean> STRIKING = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.BOOLEAN);
    // Loadout, synced for the HUD: rounds or rockets left per weapon station, and the rocket size in the pod
    private static final DataParameter<Integer> AMMO = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.VARINT);
    private static final DataParameter<Integer> AMMO_SECONDARY = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.VARINT);
    private static final DataParameter<Integer> AMMO_TERTIARY = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.VARINT);
    private static final DataParameter<Integer> AMMO_FLARES = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.VARINT);
    private static final DataParameter<Integer> ROCKET_KIND = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.VARINT);
    private static final DataParameter<Integer> BOMB_KIND = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.VARINT);
    /** Weapon station the gunner (or stick-flown multi-weapon fighter) has selected. */
    private static final DataParameter<Integer> STATION = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.VARINT);
    /** Fighter air-to-air / SEAD missile seeker: entity ID being tracked (-1 = none) and lock progress (0..1). */
    private static final DataParameter<Integer> SEEKER_TARGET = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.VARINT);
    private static final DataParameter<Float> SEEKER_PROGRESS = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.FLOAT);
    /** True while a continuous countermeasure flare program is actively firing bursts (for HUD feedback). */
    private static final DataParameter<Boolean> DISPENSING_FLARES = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.BOOLEAN);
    /** Gunship dual-mode state: false = Flight mode (default), true = Gunner mode. */
    private static final DataParameter<Boolean> GUNNERY_MODE = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.BOOLEAN);
    /** Gunship mode switch timer: world tick when the transition finishes, total ticks (0 = idle), and target mode. */
    private static final DataParameter<Integer> MODE_SWITCH_READY_TICK = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.VARINT);
    private static final DataParameter<Integer> MODE_SWITCH_LENGTH = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.VARINT);
    private static final DataParameter<Boolean> MODE_SWITCH_TARGET = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.BOOLEAN);
    /**
     * Per weapon station, for the HUD's reload bars: the world tick the station is ready again and how long its last
     * cooldown was. Only changes when a shot is fired, unlike a countdown that would go out every tick.
     */
    private static final List<DataParameter<Integer>> COOLDOWN_READY_TICK = new ArrayList<>();
    private static final List<DataParameter<Integer>> COOLDOWN_LENGTH = new ArrayList<>();

    static {
        for (int station = 0; station < Loadout.STATIONS; station++) {
            COOLDOWN_READY_TICK.add(EntityDataManager.createKey(EntityAircraft.class, DataSerializers.VARINT));
            COOLDOWN_LENGTH.add(EntityDataManager.createKey(EntityAircraft.class, DataSerializers.VARINT));
        }
    }
    /** Sensor units: lock-on charges, synced for the HUD (see SyncedLockCharges). */
    private static final DataParameter<Integer> LOCK_RELOAD_LENGTH = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.VARINT);
    private static final DataParameter<Integer> LOCK_MAX = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.VARINT);
    private static final DataParameter<Integer> LOCK_CHARGES = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.VARINT);
    private static final DataParameter<Integer> LOCK_READY_TICK = EntityDataManager.createKey(EntityAircraft.class, DataSerializers.VARINT);
    private static final SyncedLockCharges.Keys LOCK_KEYS = new SyncedLockCharges.Keys(LOCK_MAX, LOCK_CHARGES, LOCK_READY_TICK, LOCK_RELOAD_LENGTH);

    protected final FixedWingFlight.State flight = new FixedWingFlight.State();
    private final RouteNavigator nav = new RouteNavigator(this);
    private final ModeController modes = new ModeController(this, GUNNERY_MODE, MODE_SWITCH_READY_TICK, MODE_SWITCH_LENGTH, MODE_SWITCH_TARGET);
    private final AirSeekerComponent seeker = new AirSeekerComponent(this, SEEKER_TARGET, SEEKER_PROGRESS);
    private final WeaponSystem weapons = new WeaponSystem(this, COOLDOWN_READY_TICK, COOLDOWN_LENGTH);
    public double fuel;
    private EntityLaunchRamp parkedOn;
    private UUID vehicleId;
    protected float health;
    // Manual control ("Take control"): the controller's latest input, and when it arrived
    private double manualPitch;
    private double manualRoll;
    private double manualThrottle;
    private boolean manualTrigger;
    private boolean manualFree;
    private boolean manualBoost;
    /** Who asked for flares since the last tick (they get the "no flares left" feedback), or null. */
    @Nullable
    private EntityPlayerMP flareRequester;
    /** Bomber: the pilot is at the bombsight, so the plane holds the heading and height it had when they sat down. */
    private boolean manualSight;
    private boolean sightHolding;
    /** Heading change per tick at full A/D while at the bombsight (the plane's own turn rate still limits it). */
    private static final double SIGHT_STEER_DEG_PER_TICK = 1.0;
    private double sightHeading;
    private double sightAltitude;
    private long manualInputTick = Long.MIN_VALUE;
    // Gunner seat (gunner scheme): where the camera aims and whether the trigger is held, and when that arrived
    private Vec3d gunnerAim = Vec3d.ZERO;
    /** What the gunner's crosshair was on, if anything (the camera ray's first hit), so shots converge on it. */
    @Nullable
    private Vec3d gunnerTarget;
    private boolean gunnerTrigger;
    private long gunnerInputTick = Long.MIN_VALUE;

    /** A point picked from the camera (click-designate scheme): overrides the route with a strike. */
    @Nullable
    private Vec3d designatedTarget;
    /** Just shot down: world time until which further damage is ignored (not saved: a restart only shortens it). */
    private long graceUntil;
    /** Ticks left after launch or liftoff in which nothing it touches sets it off (not saved: a restart only ends it). */
    private int launchGrace;
    private int designateCooldown;
    /** Sensor units: lock-on charges. */
    private final SyncedLockCharges lockCharges = new SyncedLockCharges(this, LOCK_KEYS);
    /** Reusable countermeasure flare dispenser (active on any plane carrying a FLARE_POD station). */
    private final FlareDispenser flares = new FlareDispenser();

    // Client-side presentation
    public float prevBank;
    /** Latest position from the server, dead-reckoned forward between updates; the client eases toward it. */
    private double serverX;
    private double serverY;
    private double serverZ;
    private boolean hasServerPosition;
    private boolean wasBoosting;

    public EntityAircraft(World world) {
        super(world);
        setSize(0.8F, 0.4F);
    }

    /** A unit leaving its ramp: launched along {@code heading} at cruise speed with a slight climb. */
    public EntityAircraft(World world, VehicleType type, @Nullable UUID owner, Route route, double fuel, Loadout loadout, float healthFraction,
                          double x, double y, double z, float heading) {
        this(world);
        setLoadout(loadout);
        setTypeId(type.getId());
        this.owner = owner;
        this.nav.route = route;
        this.fuel = fuel;
        this.nav.launchY = y;
        setHealth(healthFraction * type.getMaxHP());
        setPosition(x, y, z);
        flight.position.set(x, y, z);
        flight.heading = heading;
        setRailSpeed(type);
        rotationYaw = heading;
        launchGrace = (int) Math.round(GeneralConfig.launchGraceSeconds * 20);
        syncPresentation();
    }

    private void setRailSpeed(VehicleType type) {
        flight.pitch = -10;
        flight.speed = type.getMaxSpeed() * 0.8;
    }

    public void parkOn(EntityLaunchRamp station) {
        parkedOn = station;
        flight.speed = 0;
        flight.pitch = 0;
        setPower(Power.PARKED);
        syncPresentation();
    }

    public void startTakeoff(@Nullable Route.Runway runway) {
        if (isParked()) {
            syncParkedUnit();
            parkedOn = null;
        }
        setPower(Power.ON);
        if (runway != null) {
            nav.startTakeoff(runway, flight);
        } else {
            setRailSpeed(getVehicleType());
        }
        syncPresentation();
    }

    private Power power() {
        return POWERS[dataManager.get(POWER)];
    }

    private void setPower(Power power) {
        dataManager.set(POWER, power.ordinal());
        if (power != Power.ON) {
            setBoosting(false);
        }
    }

    public boolean isParked() {
        return power() == Power.PARKED;
    }

    @Override
    public boolean isOffGround() {
        return !isParked();
    }

    @Override
    public boolean writeToNBTOptional(NBTTagCompound compound) {
        return !isParked() && super.writeToNBTOptional(compound);
    }

    public void endControl() {
        if (isParked()) {
            if (parkedOn.isParking(this)) {
                setDead();
            }
        } else if (power() == Power.OFF && fuel > 0) {
            setPower(Power.ON);
        }
    }

    public void toggleEngine(EntityPlayerMP sender) {
        VehicleType type = getVehicleType();
        if (type == null || (!isParked() && type.getCategory() != VehicleType.Category.PLANE)
                || RemoteSessions.controllerOf(this) != sender || sender.getRidingEntity() != this) {
            return;
        }
        String message;
        if (isDead || getHealthFraction() <= 0) {
            message = "message.combat_drones.planner.unit_gone";
        } else if (isDisabled()) {
            message = disabledMessage();
        } else if (isParked()) {
            message = parkedOn.isParking(this) ? parkedOn.launchProblem(sender) : "message.combat_drones.planner.unit_gone";
            if (message == null) {
                message = parkedOn.launch() == this ? "message.combat_drones.planner.launched" : "message.combat_drones.planner.blocked";
            }
        } else {
            message = switchEngine();
        }
        sender.sendStatusMessage(new TextComponentTranslation(message), true);
    }

    private String switchEngine() {
        Power current = power();
        Power next = current.toggle(fuel);
        if (next == current) {
            return "message.combat_drones.engine.no_fuel";
        }
        setPower(next);
        if (next == Power.OFF) {
            ModNetwork.CHANNEL.sendToDimension(EngineSoundPacket.stop(getEntityId()), dimension);
            return "message.combat_drones.engine.off";
        }
        return "message.combat_drones.engine.on";
    }

    public double velocityX() { return flight.velocity.x; }
    public double velocityY() { return flight.velocity.y; }
    public double velocityZ() { return flight.velocity.z; }

    public void setControllerFlight(boolean controllerFlight) {
        nav.controllerFlight = controllerFlight;
    }

    public void ensureLoiterOrbit(VehicleType type) {
        if (nav.controllerFlight) {
            return;
        }
        // A planned orbit or circuit already stays on station
        if (!(nav.route.endsInOrbit() || nav.route.isCircuit()) || modes.isAutoLoiter()) {
            nav.ensureLoiter(type, flight, paramsOf(type));
            modes.setAutoLoiter(true);
        }
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(POWER, Power.ON.ordinal());
        dataManager.register(BANK, 0.0F);
        dataManager.register(FUEL_FRACTION, 1.0F);
        LOCK_KEYS.register(dataManager);
        dataManager.register(AMMO, 0);
        dataManager.register(AMMO_SECONDARY, 0);
        dataManager.register(AMMO_TERTIARY, 0);
        dataManager.register(AMMO_FLARES, 0);
        dataManager.register(ROCKET_KIND, 0);
        dataManager.register(BOMB_KIND, 0);
        dataManager.register(STATION, 0);
        dataManager.register(SEEKER_TARGET, -1);
        dataManager.register(SEEKER_PROGRESS, 0.0F);
        dataManager.register(DISPENSING_FLARES, false);
        dataManager.register(GUNNERY_MODE, false);
        dataManager.register(MODE_SWITCH_READY_TICK, 0);
        dataManager.register(MODE_SWITCH_LENGTH, 0);
        dataManager.register(MODE_SWITCH_TARGET, false);
        for (int station = 0; station < Loadout.STATIONS; station++) {
            dataManager.register(COOLDOWN_READY_TICK.get(station), 0);
            dataManager.register(COOLDOWN_LENGTH.get(station), 0);
        }
        dataManager.register(STRIKING, false);
        dataManager.register(STRIKE_POINT, Optional.absent());
        dataManager.register(BOOSTING, false);
        dataManager.register(HEADING, 0.0F);
        dataManager.register(PITCH, 0.0F);
        dataManager.register(SPEED, 0.0F);
    }

    public Route getRoute() {
        return nav.route;
    }

    public int getWaypointIndex() {
        return nav.waypointIndex;
    }

    public double getLaunchY() {
        return nav.launchY;
    }

    public float getBank() {
        return dataManager.get(BANK);
    }

    public float getFuelFraction() {
        return dataManager.get(FUEL_FRACTION);
    }

    /** Diving on a designated point (synced for the HUD). */
    public boolean isStrikingDesignated() {
        return dataManager.get(STRIKING);
    }

    @Nullable
    public UUID getVehicleId() {
        return vehicleId;
    }

    /** Rockets and rounds left (synced for the HUD). A copy: change it through {@link #setLoadout}. */
    public Loadout getLoadout() {
        Loadout loadout = new Loadout();
        loadout.vehicleId = vehicleId;
        loadout.setCrates(weapons.crates);
        loadout.setAmmo(0, dataManager.get(AMMO));
        loadout.setAmmo(1, dataManager.get(AMMO_SECONDARY));
        loadout.setAmmo(2, dataManager.get(AMMO_TERTIARY));
        loadout.setAmmo(Loadout.FLARES, dataManager.get(AMMO_FLARES));
        loadout.setRocketKind(RocketType.byIndex(dataManager.get(ROCKET_KIND)));
        loadout.setBombKind(AerialBombType.byIndex(dataManager.get(BOMB_KIND)));
        return loadout;
    }

    /** Weapon station the gunner (or multi-weapon stick fighter) has selected (synced for the HUD). */
    public int getSelectedStation() {
        return dataManager.get(STATION);
    }

    /** Client: entity ID the aircraft's air-to-air / SEAD missile seeker is tracking, or -1. */
    public int getSeekerTargetId() {
        return dataManager.get(SEEKER_TARGET);
    }

    /** Client: air-to-air / SEAD missile seeker lock progress (0 = none, 1 = locked). */
    public float getSeekerProgress() {
        return dataManager.get(SEEKER_PROGRESS);
    }

    /** Client: true while a continuous countermeasure flare burst program is dispensing. */
    public boolean isDispensingFlares() {
        return dataManager.get(DISPENSING_FLARES);
    }

    /** Dual-mode aircraft: true in secondary mission mode (e.g. Gunner), false in primary Flight mode. Synced to all clients. */
    public boolean isSecondaryMode() {
        return modes.isSecondary();
    }

    /** Gunship alias for {@link #isSecondaryMode()}. */
    public boolean isGunneryMode() {
        return isSecondaryMode();
    }

    public boolean isModeSwitching() {
        return modes.isSwitching();
    }

    public boolean isSwitchingToSecondary() {
        return modes.isSwitchingToSecondary();
    }

    public float getModeSwitchProgress(float partialTicks) {
        return modes.getProgress(partialTicks);
    }

    public float getModeSwitchSecondsLeft(float partialTicks) {
        return modes.getSecondsLeft(partialTicks);
    }

    public float getModeSwitchDurationSeconds() {
        return modes.getDurationSeconds();
    }

    public void setInitialMode(boolean secondary) {
        modes.setInitialMode(secondary);
    }

    public void requestModeToggle(EntityPlayerMP sender, boolean fromPlanner) {
        modes.requestToggle(sender, fromPlanner, flight, isParked() || isDisabled() || nav.takingOff || nav.rollingOutOn != null);
    }

    public void setLoadout(Loadout loadout) {
        vehicleId = loadout.vehicleId;
        weapons.crates = loadout.getCrates();
        dataManager.set(AMMO, loadout.getAmmo(0));
        dataManager.set(AMMO_SECONDARY, loadout.getAmmo(1));
        dataManager.set(AMMO_TERTIARY, loadout.getAmmo(2));
        dataManager.set(AMMO_FLARES, loadout.getAmmo(Loadout.FLARES));
        dataManager.set(ROCKET_KIND, loadout.getRocketKind().ordinal());
        dataManager.set(BOMB_KIND, loadout.getBombKind().ordinal());
    }

    public boolean isStationOnCooldown(int station) {
        return weapons.isStationOnCooldown(station);
    }

    public void beginStationCooldown(int station, double ticks) {
        weapons.startCooldown(station, ticks);
    }

    /** Server: replace the route in flight (Mission Planner "Apply"). The unit heads for the new first waypoint. */
    public void setRoute(Route newRoute) {
        nav.controllerFlight = false;
        nav.route = newRoute;
        modes.setAutoLoiter(false);
        nav.recalling = false;
        nav.waypointIndex = 0;
        weapons.resetBombRun();
        // A new plan (and target) from the planner replaces any point picked from the camera
        designatedTarget = null;
        dataManager.set(STRIKING, false);
    }

    protected void setHealth(float value) {
        health = value;
        VehicleType type = getVehicleType();
        setHealthFraction(type == null ? 1.0 : value / type.getMaxHP());
    }

    @Override
    public float repairableHealth() {
        return isDead || isParked() || isShotDown() ? -1 : getHealthFraction();
    }

    @Override
    public void repair(float fraction) {
        VehicleType type = getVehicleType();
        if (type != null) {
            setHealth(Math.min(1, getHealthFraction() + fraction) * type.getMaxHP());
        }
    }

    private static FixedWingFlight.Params paramsOf(VehicleType type) {
        return new FixedWingFlight.Params(type.getMaxSpeed(), type.getAcceleration(), type.getAgility(), type.getPitchAgility());
    }

    @Override
    public void onUpdate() {
        prevBank = getBank();
        super.onUpdate();
        fitHitbox(getVehicleType());
        if (world.isRemote) {
            clientMotion();
            if (hitFlashTicks > 0) {
                hitFlashTicks--;
            }
            DamageEffects.damageSmoke(this, getHealthFraction());
            VehicleType clientType = getVehicleType();
            boolean boostingNow = isBoosting();
            if (isEmpDisabled() && rand.nextInt(3) == 0) {
                Emp.crackle(this);
            }
            if (isShotDown()) {
                DamageEffects.burningTrail(this);
            }
            if (clientType != null && isEngineRunning()) {
                if (boostingNow && !wasBoosting) {
                    Exhaust.boostStart(this);
                }
                Exhaust.unitTrail(this, clientType, boostingNow);
            }
            wasBoosting = boostingNow;
            return;
        }
        VehicleType type = getVehicleType();
        if (type == null) {
            CombatDrones.logger.warn("Removing ramp unit with unknown type '{}'", getTypeId());
            setDead();
            return;
        }
        serverUpdate(type);
    }

    private void syncParkedUnit() {
        fuel = parkedOn.getFuel();
        setHealth(parkedOn.getUnitHealth() * parkedOn.getUnitType().getMaxHP());
        setLoadout(parkedOn.getLoadout());
        nav.route = parkedOn.getRoute();
        syncPresentation();
    }

    /** Server tick of a unit with a known type: route autopilot or manual flight, fuel, movement and collisions. */
    protected void serverUpdate(VehicleType type) {
        if (isParked()) {
            if (!parkedOn.isParking(this) || !isBeingRidden()) {
                setDead();
                return;
            }
            syncParkedUnit();
            return;
        }
        // A saved flight can resume without a live pilot session.
        if (power() == Power.OFF && RemoteSessions.controllerOf(this) == null) {
            endControl();
        }
        if (nav.takingOff && !isDisabled()) {
            flareRequester = null;
            if (power() == Power.ON) {
                nav.takeoffRoll(type, flight);
            }
            syncPresentation();
            anchor.hold(posX + flight.velocity.x * 20, posZ + flight.velocity.z * 20);
            return;
        }
        if (nav.rollingOutOn != null && !isDisabled()) {
            seeker.clear();
            stopFlareProgram();
            if (nav.rollOut(type, flight)) {
                detonate(type);
            } else {
                syncPresentation();
                anchor.hold(posX, posZ);
            }
            return;
        }
        if (ticksExisted % 20 == 0) {
            nav.runwayFree = nav.checkRunway(type);
        }
        if (launchGrace > 0) {
            launchGrace--;
        }
        if (downedFall(type)) {
            seeker.clear();
            stopFlareProgram();
            return;
        }
        modes.tick(type, flight, isDisabled());
        boolean boosting = isBoosting(type);
        dataManager.set(BOOSTING, boosting);
        if (type.isSensor()) {
            lockCharges.tick(type.getLockOnSettings());
        }
        double boostSpeed = type.getBoostSpeedMultiplier();
        double boostFuel = type.getBoostFuelMultiplier();
        FixedWingFlight.Params params = boosting ? paramsOf(type).boosted(boostSpeed) : paramsOf(type);
        if (designateCooldown > 0) {
            designateCooldown--;
        }
        seeker.tickCooldown();
        weapons.tickCooldowns();
        // The entity position is the truth (picks up /tp and positions set after NBT load)
        flight.position.set(posX, posY, posZ);
        FixedWingFlight.Controls controls = manualControls(type, params, boosting);
        boolean handFlown = controls != null;
        gunnerFire(type);
        if (flareRequester != null) {
            flares.trigger(this, type, flareRequester);
            flareRequester = null;
        }
        flares.tick(this, new Vec3d(flight.velocity.x, flight.velocity.y, flight.velocity.z));
        dataManager.set(DISPENSING_FLARES, flares.isDispensing());
        nav.landingApproach = false;
        Vec3d strikePoint = null;
        if (controls == null && designatedTarget != null) {
            controls = RouteAutopilot.pursue(flight, designatedTarget.x, designatedTarget.y, designatedTarget.z, terrainFloor(), params, hasPower());
            strikePoint = designatedTarget;
        }
        if (controls != null) {
            weapons.resetBombRun();
        } else if (weapons.isBombRunActive()) {
            controls = weapons.flyBombRun(type, flight, params, nav.launchY, terrainFloor(), hasPower());
        }
        if (nav.climbingOut && nav.homeRunway != null) {
            double climbOutY = nav.homeRunway.y + StationsConfig.runwayClimbOutHeight;
            nav.climbingOut = posY < climbOutY;
            if (controls == null && nav.climbingOut) {
                controls = RouteAutopilot.holdCourse(flight, nav.homeRunway.heading, climbOutY + 2, Route.Speed.FAST.fraction, params, hasPower());
            }
        }
        if (controls == null) {
            if (type.hasDualModes() && isModeSwitching() && (!isSecondaryMode() || type.getFocus().holdsCourse())) {
                double restored = modes.restoreSpeed(type.getMaxSpeed());
                double holdSpeed = restored > 0 ? Math.min(1.0, restored / type.getMaxSpeed()) : Route.Speed.FAST.fraction;
                controls = RouteAutopilot.holdCourse(flight, modes.getHoldHeading(), Math.max(modes.getHoldAltitude(), terrainFloor()), holdSpeed, params, hasPower());
            } else {
                double fixedSpeedFraction = 0;
                if (isSecondaryMode() && type.getFocus() != null && type.getFocus().orbitsAutopilot()) {
                    fixedSpeedFraction = Math.min(1.0, type.getFocusSpeed() / type.getMaxSpeed());
                }
                RouteAutopilot.Command command = nav.command(type, flight, params, terrainFloor(), strikeGroundY(), fixedSpeedFraction, weapons);
                controls = command.controls;
                nav.landingApproach = command.phase == RouteAutopilot.Phase.LAND;
                if (command.phase == RouteAutopilot.Phase.STRIKE) {
                    strikePoint = nav.strikePoint(strikeGroundY());
                }
            }
        }
        dataManager.set(STRIKE_POINT, strikePoint == null ? Optional.absent() : Optional.of(new BlockPos(strikePoint)));
        double thrust = FixedWingFlight.step(flight, controls, params);
        if (controls.engineOn) {
            double burn = DroneSystems.drainPerTick(type.getDrainRatePerTick(), thrust) * (boosting ? boostFuel : 1);
            fuel = Math.max(0, fuel - burn);
        }
        // Down onto its runway: on the autopilot's landing approach, or flown in by hand
        Route.Runway runway = landingRunway();
        boolean landing = nav.landingApproach || (handFlown && !nav.climbingOut);
        if (landing && runway != null && nav.runwayFree && type.getCategory() != VehicleType.Category.MUNITION && RunwayOps.captured(flight, runway, type.getMaxSpeed())) {
            nav.rollingOutOn = runway;
            if (nav.rollOut(type, flight)) {
                detonate(type);
            } else {
                syncPresentation();
            }
            return;
        }

        double wantedX = flight.position.x - posX;
        double wantedY = flight.position.y - posY;
        double wantedZ = flight.position.z - posZ;
        AxisAlignedBB swept = getEntityBoundingBox().expand(wantedX, wantedY, wantedZ);
        double startX = posX;
        double startY = posY;
        double startZ = posZ;
        move(MoverType.SELF, wantedX, wantedY, wantedZ);
        double blocked = Math.sqrt(sq(wantedX - (posX - startX)) + sq(wantedY - (posY - startY)) + sq(wantedZ - (posZ - startZ)));
        flight.position.set(posX, posY, posZ);
        syncPresentation();
        // onGround catches shallow touchdowns, which lose too little movement to count as a crash
        // Only warheads care about entities: a plane that merely clips a player or drone must not blow up
        boolean hitEntity = type.isImpactDetonates() && hitsEntity(swept);
        // Just launched it may still overlap its ramp (any heading, axis-aligned boxes) or brush the ground or the launcher
        if (launchGrace <= 0 && (blocked > CRASH_THRESHOLD || onGround || hitEntity)) {
            onCollision(type);
            return;
        }
        ReconIntel.sweep(this, type);
        anchor.hold(posX + flight.velocity.x * 20, posZ + flight.velocity.z * 20);
    }

    @Nullable
    public Route.Runway landingRunway() {
        return nav.landingRunway();
    }

    @Nullable
    public Route.Runway getHomeRunway() {
        return nav.homeRunway;
    }

    public boolean isRecalling() {
        return nav.recalling;
    }

    public boolean recall() {
        if (landingRunway() == null || getVehicleType() == null || getVehicleType().getCategory() == VehicleType.Category.MUNITION) {
            return false;
        }
        nav.recalling = true;
        weapons.resetBombRun();
        designatedTarget = null;
        dataManager.set(STRIKING, false);
        return true;
    }

    public static double carpetIntervalTicks(VehicleType type, Loadout loadout) {
        return WeaponSystem.carpetIntervalTicks(type, loadout);
    }

    /** Boost: a remotely controlled munition, afterburner jet, or Stealth Bomber in Flight mode while Space is held. */
    private boolean isBoosting(VehicleType type) {
        boolean canBoost = type.hasBoost() && (type.getFocus() != VehicleType.Focus.DROP || (!isSecondaryMode() && !isModeSwitching()));
        return manualBoost && canBoost && hasPower() && RemoteSessions.controllerOf(this) != null
                && world.getTotalWorldTime() - manualInputTick <= STALE_INPUT_TICKS;
    }

    public boolean isBoosting() {
        return dataManager.get(BOOSTING) && isEngineRunning();
    }

    protected void setBoosting(boolean boosting) {
        dataManager.set(BOOSTING, boosting);
    }

    /**
     * Airframe orientation for drawing it and for a camera fixed to its nose, interpolated for the frame. Planes go by
     * heading, pitch and bank.
     */
    public Quat4d renderOrientation(float partialTicks) {
        float yaw = prevRotationYaw + MathHelper.wrapDegrees(rotationYaw - prevRotationYaw) * partialTicks;
        float pitch = prevRotationPitch + (rotationPitch - prevRotationPitch) * partialTicks;
        float bank = prevBank + MathHelper.wrapDegrees(getBank() - prevBank) * partialTicks;
        return HandFlownFlight.fromEuler(yaw, pitch, bank);
    }

    /** Client: the point it's diving on, if any. */
    @Nullable
    public BlockPos getStrikePoint() {
        return dataManager.get(STRIKE_POINT).orNull();
    }

    /** Airspeed in blocks/tick, as the server last reported it (for the HUD). */
    public float getSyncedSpeed() {
        return dataManager.get(SPEED);
    }

    /**
     * Client: fly on by the synced heading, pitch and speed every tick and ease toward the server's position, instead
     * of jumping to each position packet. Packets don't arrive exactly once per client tick, so applying them as-is
     * made the unit (and the camera riding it) stutter.
     */
    private void clientMotion() {
        float heading = dataManager.get(HEADING);
        float pitch = dataManager.get(PITCH);
        rotationYaw += MathHelper.wrapDegrees(heading - rotationYaw) * ROTATION_SMOOTHING;
        rotationPitch += (pitch - rotationPitch) * ROTATION_SMOOTHING;
        Vec3d velocity = Vec3d.fromPitchYaw(pitch, heading).scale(dataManager.get(SPEED));
        double x = posX + velocity.x;
        double y = posY + velocity.y;
        double z = posZ + velocity.z;
        if (hasServerPosition) {
            double errorX = serverX - x;
            double errorY = serverY - y;
            double errorZ = serverZ - z;
            if (errorX * errorX + errorY * errorY + errorZ * errorZ > SNAP_DISTANCE * SNAP_DISTANCE) {
                x = serverX;
                y = serverY;
                z = serverZ;
            } else {
                x += errorX * POSITION_CORRECTION;
                y += errorY * POSITION_CORRECTION;
                z += errorZ * POSITION_CORRECTION;
            }
            // Until the next packet, assume the server moved on the same way
            serverX += velocity.x;
            serverY += velocity.y;
            serverZ += velocity.z;
        }
        setPosition(x, y, z);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void setPositionAndRotationDirect(double x, double y, double z, float yaw, float pitch, int posRotationIncrements, boolean teleport) {
        // Only remembered: clientMotion() eases toward it. Rotation comes from the exact synced values instead.
        serverX = x;
        serverY = y;
        serverZ = z;
        hasServerPosition = true;
    }

    /** Stick input while a controller flies it by hand (stick scheme, or dual-mode aircraft in Flight mode), or null when the autopilot should fly. */
    @Nullable
    private FixedWingFlight.Controls manualControls(VehicleType type, FixedWingFlight.Params params, boolean boosting) {
        VehicleType.Focus focus = type.getFocus();
        boolean orbitingFocus = focus != null && focus.orbitsAutopilot();
        boolean dropFocus = focus != null && focus.holdsCourse();
        if (type.getControl() != VehicleType.Control.STICK || RemoteSessions.controllerOf(this) == null
                || (orbitingFocus && (isSecondaryMode() || isModeSwitching()))
                || (dropFocus && isModeSwitching())) {
            sightHolding = false;
            seeker.clear();
            return null;
        }
        // Input stopped arriving (lag spike): centre the stick, keep the throttle
        if (world.getTotalWorldTime() - manualInputTick > STALE_INPUT_TICKS) {
            manualPitch = 0;
            manualRoll = 0;
            manualTrigger = false;
            flareRequester = null;
        }
        seeker.tick(type);
        boolean inBombSight = dropFocus && isSecondaryMode();
        if (manualTrigger && !orbitingFocus && (!dropFocus || inBombSight)) {
            int station = getSelectedStation();
            if (station < 0 || station >= Loadout.STATIONS || type.getWeapon(station) == VehicleType.WeaponType.NONE
                    || type.getWeapon(station).isCountermeasure()) {
                station = 0;
            }
            weapons.fire(type, station, Vec3d.fromPitchYaw(rotationPitch, rotationYaw), true, flight, seeker, getBlameTarget());
        }
        if (inBombSight) {
            if (!sightHolding) {
                sightHolding = true;
                sightHeading = flight.heading;
                sightAltitude = posY;
            }
            // A/D at the bombsight turn the held heading (roll input: positive = right, heading grows clockwise)
            sightHeading = MathHelper.wrapDegrees(sightHeading + manualRoll * SIGHT_STEER_DEG_PER_TICK);
            return RouteAutopilot.holdHeading(flight, sightHeading, Math.max(sightAltitude, terrainFloor()), manualThrottle, hasPower());
        }
        sightHolding = false;
        double throttle = boosting ? 1 : manualThrottle;
        return manualFree ? FixedWingFlight.fromRates(flight, params, manualPitch, manualRoll, throttle, hasPower())
                : FixedWingFlight.fromStick(manualPitch, manualRoll, throttle, hasPower());
    }

    /**
     * Gunner seat: fires the selected station at the crosshair while the autopilot flies on. Fresh input only. Aimed
     * at the point the crosshair was on, from where the unit is now: the client's camera saw the unit a tick or two
     * earlier, so firing along its direction alone would land that far off, toward the direction of flight.
     */
    private void gunnerFire(VehicleType type) {
        if (type.getFocus() != VehicleType.Focus.GUNNER || !isGunneryMode() || isModeSwitching()
                || !gunnerTrigger || RemoteSessions.controllerOf(this) == null
                || world.getTotalWorldTime() - gunnerInputTick > STALE_INPUT_TICKS) {
            return;
        }
        Vec3d aim = gunnerAim;
        if (gunnerTarget != null) {
            Vec3d toTarget = gunnerTarget.subtract(posX, posY + height / 2, posZ);
            if (toTarget.lengthSquared() > width * width) {
                aim = toTarget.normalize();
            }
        }
        weapons.fire(type, getSelectedStation(), aim, false, flight, seeker, getBlameTarget());
    }

    public double releaseY() {
        VehicleType type = getVehicleType();
        return posY - (type != null && type.getCrateCapacity() > 0 ? EntityCargoCrate.SIZE : 0.6);
    }

    public float getCooldownLeft(int station) {
        return weapons.getCooldownLeft(station);
    }

    public int getCooldownTicks(int station) {
        return weapons.getCooldownTicks(station);
    }

    public int getCooldownLength(int station) {
        return weapons.getCooldownLength(station);
    }

    private void stopFlareProgram() {
        flares.stop();
        flareRequester = null;
        if (dataManager.get(DISPENSING_FLARES)) {
            dataManager.set(DISPENSING_FLARES, false);
        }
    }

    public static boolean isRadarImmune(@Nullable Entity entity) {
        return AirSeekerComponent.isRadarImmune(entity);
    }

    /** Server: latest manual input from the network. Only the current controller's input counts; values arrive clamped. */
    public void acceptManualInput(EntityPlayerMP sender, double pitch, double roll, double throttle, boolean trigger, boolean free, boolean boost,
                                  boolean sight, int station, boolean flare) {
        if (isParked() || RemoteSessions.controllerOf(this) != sender) {
            return;
        }
        VehicleType type = getVehicleType();
        if (type != null && station >= 0 && station < Loadout.STATIONS && type.getWeapon(station) != VehicleType.WeaponType.NONE
                && !type.getWeapon(station).isCountermeasure()) {
            dataManager.set(STATION, station);
        }
        manualPitch = pitch;
        manualRoll = roll;
        manualThrottle = throttle;
        manualTrigger = trigger;
        manualFree = free;
        manualBoost = boost;
        manualSight = sight;
        if (flare) {
            flareRequester = sender;
        }
        manualInputTick = world.getTotalWorldTime();
    }

    /**
     * Server: a flare press from whoever is in this unit's session (flying it or just watching), or from its owner on
     * the Mission Planner.
     */
    public void requestFlares(EntityPlayerMP sender) {
        if (!isParked() && (RemoteSessions.sessionPlayerOf(this) == sender
                || sender.getUniqueID().equals(getOwner()) && RemoteSessions.canUsePlanner(sender))) {
            flareRequester = sender;
        }
    }

    /**
     * Server: latest gunner-seat input. Only the current controller of a gunner-scheme unit counts; the aim must be a
     * real direction, the crosshair point (null: on nothing, e.g. the sky) a real point within aiming range, and a
     * station without a weapon falls back to the primary one.
     */
    public void acceptGunnerInput(EntityPlayerMP sender, Vec3d aim, @Nullable Vec3d target, boolean trigger, int station, boolean flare) {
        VehicleType type = getVehicleType();
        double length = aim.length();
        if (RemoteSessions.controllerOf(this) != sender || type == null || type.getFocus() != VehicleType.Focus.GUNNER
                || !isGunneryMode() || isModeSwitching()
                || !(length > 1e-3) || !Double.isFinite(length)) {
            return;
        }
        gunnerAim = aim.scale(1 / length);
        boolean targetValid = target != null && Double.isFinite(target.x) && Double.isFinite(target.y) && Double.isFinite(target.z)
                && target.squareDistanceTo(posX, posY, posZ) <= GUNNER_AIM_RANGE * GUNNER_AIM_RANGE;
        gunnerTarget = targetValid ? target : null;
        gunnerTrigger = trigger;
        if (flare) {
            flareRequester = sender;
        }
        gunnerInputTick = world.getTotalWorldTime();
        boolean validStation = station >= 0 && station < Loadout.STATIONS && type.getWeapon(station) != VehicleType.WeaponType.NONE
                && !type.getWeapon(station).isCountermeasure();
        dataManager.set(STATION, validStation ? station : 0);
    }

    /**
     * Server: click-designate. Raytraces from the unit along the controller's camera direction (up to
     * designateRange) and strikes whatever block or entity it hits first; the point is fixed once picked.
     */
    public void designate(EntityPlayerMP sender, Vec3d direction) {
        VehicleType type = getVehicleType();
        if (RemoteSessions.controllerOf(this) != sender || type == null || type.getControl() != VehicleType.Control.DESIGNATE
                || isParked() || isDisabled() || designateCooldown > 0 || !(direction.lengthSquared() > 1e-6) || !Double.isFinite(direction.lengthSquared())) {
            return;
        }
        designateCooldown = DESIGNATE_COOLDOWN_TICKS;
        Vec3d start = new Vec3d(posX, posY + height / 2, posZ);
        Vec3d end = start.add(direction.normalize().scale(GeneralConfig.designateRange));
        Vec3d hit = Raytrace.firstHit(world, start, end, this);
        if (hit == null) {
            sender.sendStatusMessage(new TextComponentTranslation("message.combat_drones.remote.nothing_there"), true);
            return;
        }
        designatedTarget = hit;
        dataManager.set(STRIKING, true);
        sender.sendStatusMessage(new TextComponentTranslation("message.combat_drones.remote.designated", Math.round(hit.distanceTo(start))), true);
    }

    /** Server: after a restart Forge hands back the ticket this unit held (see CombatDrones' loading callback). */
    @Override
    public void adoptChunkTicket(ForgeChunkManager.Ticket ticket) {
        anchor.adopt(ticket);
    }

    @Override
    public void setDead() {
        if (!world.isRemote) {
            seeker.clear();
            stopFlareProgram();
            if (isParked()) {
                parkedOn.releasePilot(this);
            }
            RemoteSessions.onUnitRemoved(this); // rider home before any explosion
        }
        super.setDead();
        if (!world.isRemote) {
            anchor.release();
        }
    }

    private static double sq(double value) {
        return value * value;
    }

    /**
     * Lowest safe absolute altitude: the highest ground the unit is about to fly over, plus clearance. Sampled along
     * its current heading, so it climbs over hills instead of flying into them.
     */
    private double terrainFloor() {
        double headingRadians = Math.toRadians(flight.heading);
        double stepX = -Math.sin(headingRadians) * Math.max(flight.speed, 0.3);
        double stepZ = Math.cos(headingRadians) * Math.max(flight.speed, 0.3);
        int highest = 0;
        for (int tick = 0; tick <= TERRAIN_LOOKAHEAD_TICKS; tick += 3) {
            BlockPos column = new BlockPos(posX + stepX * tick, 0, posZ + stepZ * tick);
            if (world.isBlockLoaded(column)) {
                highest = Math.max(highest, world.getHeight(column).getY());
            }
        }
        return highest + TERRAIN_CLEARANCE;
    }

    /** Ground height under the last waypoint (where Dive aims), or NaN if that area isn't loaded. */
    private double strikeGroundY() {
        if (nav.route.size() == 0 || nav.waypointIndex < nav.route.size()) {
            return Double.NaN;
        }
        Route.Waypoint last = nav.route.get(nav.route.size() - 1);
        BlockPos column = new BlockPos(last.x, 0, last.z);
        return world.isBlockLoaded(column) ? world.getHeight(column).getY() : Double.NaN;
    }

    protected boolean hitsEntity(AxisAlignedBB box) {
        for (Entity entity : world.getEntitiesWithinAABBExcludingEntity(this, box)) {
            if (entity.canBeCollidedWith() && entity.isEntityAlive() && !isPassenger(entity)) {
                return true;
            }
        }
        return false;
    }

    protected void syncPresentation() {
        rotationYaw = (float) flight.heading;
        rotationPitch = (float) flight.pitch;
        dataManager.set(BANK, (float) flight.bank);
        dataManager.set(HEADING, (float) flight.heading);
        dataManager.set(PITCH, (float) flight.pitch);
        dataManager.set(SPEED, nav.takingOff && power() == Power.OFF ? 0.0F : (float) flight.speed);
        VehicleType type = getVehicleType();
        dataManager.set(FUEL_FRACTION, type == null ? 0 : (float) Math.min(1, fuel / type.getBatteryOrFuelCapacity()));
    }

    /**
     * Ran into terrain or something solid: it goes off with the type's blastPower (a warhead, or a plane's fuel and
     * ammo), or just wrecks. Planes only come down intact on a runway, which catches them before they touch anything.
     */
    private void onCollision(VehicleType type) {
        detonate(type);
    }

    private void detonate(VehicleType type) {
        explode(type);
        leaveWreck(type);
    }

    private void explode(VehicleType type) {
        setDead();
        if (type.getBlastPower() > 0) {
            VehicleExplosion.detonate((WorldServer) world, this, getBlameTarget(), posX, posY + height / 2, posZ, type.getBlastPower());
        } else {
            DamageEffects.wreck(this);
        }
    }

    /** A freighter leaves its airframe behind, with the crates in it. Other types leave nothing. */
    private void leaveWreck(@Nullable VehicleType type) {
        if (type != null && type.getCrateCapacity() > 0) {
            world.spawnEntity(new EntityPlaneWreck(world, type, getLoadout().getCrates(), posX, posY, posZ, rotationYaw));
        }
    }

    /** Why it can't be flown, watched or re-routed right now (translation key), while {@link #isDisabled}. */
    public String disabledMessage() {
        return isShotDown() ? "message.combat_drones.shot_down" : "message.combat_drones.emp.disabled";
    }

    public boolean hasPower() {
        return power() == Power.ON && fuel > 0 && !isDisabled();
    }

    public boolean isEngineRunning() {
        return power() == Power.ON && getFuelFraction() > 0 && !isDisabled();
    }

    /** Server: an EMP knocks it out for good: only a small blast, no warhead or fuel going off. */
    public void empDestroy(float fizzlePower) {
        VehicleType type = getVehicleType();
        setDead();
        Emp.fizzle(this, getBlameTarget(), fizzlePower);
        leaveWreck(type);
    }

    /**
     * Server: an EMP disables it for {@code ticks} (topped up while it stays in the field): its motors cut out and it
     * glides down with nobody in control; whoever flies or watches it stays on. Hitting anything meanwhile destroys it
     * with only {@code [state.emped] crashBlastPower}.
     */
    public void empDisable(int ticks) {
        if (isShotDown()) {
            return; // going down for good anyway
        }
        if (!isEmpDisabled()) {
            flight.velocity.set(posX - prevPosX, posY - prevPosY, posZ - prevPosZ);
            setState(VehicleState.EMPED);
            dataManager.set(BOOSTING, false);
        }
        empTicks = Math.max(empTicks, ticks);
    }

    /** Server: hit something while EMP-disabled: only the small crash blast. */
    protected void empCrash(VehicleType type) {
        empDestroy((float) StatesConfig.empedCrashBlastPower);
    }

    /**
     * Server tick while EMP-disabled or shot down: no control, forward speed bleeds away and it drops in an arc, nose
     * following the fall; shot down it also rolls and spirals. Returns false when it's flying (the normal tick runs).
     * When an EMP wears off it flies on from wherever it is. Hitting anything meanwhile: a shot-down unit explodes as
     * if flown into the ground, an EMP-disabled one as {@link #empCrash} says.
     */
    protected boolean downedFall(VehicleType type) {
        VehicleState state = getState();
        if (state == VehicleState.FLYING) {
            return false;
        }
        if (state == VehicleState.EMPED && (--empTicks <= 0 || !isAffectedByEmp())) {
            empTicks = 0;
            setState(VehicleState.FLYING);
        }
        DownedFall.Attitude attitude = DownedFall.step(flight.velocity, flight.heading, flight.bank,
                state == VehicleState.SHOT_DOWN ? StatesConfig.shotDownFall() : StatesConfig.empedFall());
        double wantedX = flight.velocity.x;
        double wantedY = flight.velocity.y;
        double wantedZ = flight.velocity.z;
        AxisAlignedBB swept = getEntityBoundingBox().expand(wantedX, wantedY, wantedZ);
        double startX = posX;
        double startY = posY;
        double startZ = posZ;
        move(MoverType.SELF, wantedX, wantedY, wantedZ);
        double blocked = Math.sqrt(sq(wantedX - (posX - startX)) + sq(wantedY - (posY - startY)) + sq(wantedZ - (posZ - startZ)));
        if (blocked > CRASH_THRESHOLD || onGround || isInWater() || (type.isImpactDetonates() && hitsEntity(swept))) {
            if (state == VehicleState.SHOT_DOWN) {
                detonate(type);
            } else {
                empCrash(type);
            }
            return true;
        }
        flight.position.set(posX, posY, posZ);
        flight.heading = attitude.heading;
        flight.pitch = attitude.pitch;
        flight.bank = attitude.bank;
        flight.speed = attitude.speed;
        syncPresentation();
        anchor.hold(posX, posZ);
        return true;
    }

    @Nullable
    protected EntityLivingBase getBlameTarget() {
        return owner != null ? world.getPlayerEntityByUUID(owner) : null;
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (isParked() || isEntityInvulnerable(source) || isDead || (isShotDown() && world.getTotalWorldTime() < graceUntil)) {
            return false;
        }
        if (!world.isRemote) {
            setHealth(health - amount * (float) GeneralConfig.droneDamageTakenMultiplier);
            if (health > 0) {
                DamageEffects.hit(this);
            } else {
                RemoteSessions.onVehicleHit(this, source, this::shotDown);
            }
        }
        return true;
    }

    /**
     * Server: knocked out of the sky. Where {@code [state.shot_down]} allows it for its kind, it first goes down
     * burning (also from an EMP's fall); otherwise, or shot again on the way down, it goes off in the air with its
     * blastPower (only the EMP blast if an EMP has killed it), or wrecks without one. A freighter shot again on the way
     * down leaves no wreck, only its crates as items.
     */
    void shotDown() {
        VehicleType type = getVehicleType();
        if (type != null && !isShotDown() && StatesConfig.isShotDownEnabled(type.getCategory())) {
            goDown(type);
            return;
        }
        if (isEmpDisabled()) {
            empDestroy((float) StatesConfig.empedCrashBlastPower);
            return;
        }
        if (type == null) {
            setDead();
            DamageEffects.wreck(this);
        } else if (isShotDown()) {
            explode(type);
            getLoadout().getCrates().forEach(crate -> entityDropItem(crate.toStack(), 0));
        } else {
            detonate(type);
        }
    }

    /** Server: shot down: out of control, burning, falling for good with {@code fallingHP} left; whoever rides it stays on. */
    private void goDown(VehicleType type) {
        if (!isEmpDisabled()) {
            flight.velocity.set(posX - prevPosX, posY - prevPosY, posZ - prevPosZ);
        }
        setState(VehicleState.SHOT_DOWN);
        empTicks = 0;
        setHealth((float) StatesConfig.shotDownFallingHP);
        graceUntil = world.getTotalWorldTime() + Math.round(StatesConfig.shotDownGraceSeconds * 20);
        weapons.resetBombRun();
        designatedTarget = null;
        dataManager.set(STRIKING, false);
        dataManager.set(STRIKE_POINT, Optional.absent());
        dataManager.set(BOOSTING, false);
        DamageEffects.goingDown(this);
    }

    @Override
    public void handleStatusUpdate(byte id) {
        if (id == DamageEffects.HIT_STATUS) {
            hitFlashTicks = DamageEffects.HIT_FLASH_TICKS;
        } else {
            super.handleStatusUpdate(id);
        }
    }

    @Override
    public boolean canBeCollidedWith() {
        return !isDead && !isParked();
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    /** A remote pilot rides along invisibly; centre their hitbox on the airframe. */
    @Override
    public double getMountedYOffset() {
        return height / 2 - 0.55;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean isInRangeToRenderDist(double distanceSq) {
        return distanceSq < RENDER_DISTANCE * RENDER_DISTANCE;
    }

    @Override
    public boolean spendLockCharge() {
        return lockCharges.spend();
    }

    @Override
    public LockOnSettings getLockOnSettings() {
        VehicleType type = getVehicleType();
        return type != null ? type.getLockOnSettings() : new LockOnSettings(5.0, 60.0);
    }

    @Override
    public int getLockMaxCharges() {
        return lockCharges.max();
    }

    @Override
    public int getLockCharges() {
        return lockCharges.left();
    }

    @Override
    public int getLockReloadLeft() {
        return lockCharges.reloadLeft();
    }

    @Override
    public float getLockReloadFraction() {
        return lockCharges.reloadFraction();
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound compound) {
        compound.setString("Type", getTypeId());
        compound.setInteger("EmpTicks", empTicks);
        compound.setBoolean("ShotDown", isShotDown());
        compound.setDouble("VelocityX", flight.velocity.x);
        compound.setDouble("VelocityY", flight.velocity.y);
        compound.setDouble("VelocityZ", flight.velocity.z);
        if (owner != null) {
            compound.setUniqueId("Owner", owner);
        }
        nav.write(compound);
        compound.setDouble("Fuel", fuel);
        compound.setBoolean("EngineOff", power() == Power.OFF);
        compound.setFloat("Health", health);
        lockCharges.write(compound);
        ItemVehicle.writeLoadout(compound, getLoadout());
        CargoCrate.writeList(compound, weapons.crates);
        if (designatedTarget != null) {
            compound.setDouble("DesignatedX", designatedTarget.x);
            compound.setDouble("DesignatedY", designatedTarget.y);
            compound.setDouble("DesignatedZ", designatedTarget.z);
        }
        compound.setDouble("Heading", flight.heading);
        compound.setDouble("Pitch", flight.pitch);
        compound.setDouble("Bank", flight.bank);
        compound.setDouble("Speed", flight.speed);
        modes.write(compound);
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound compound) {
        setTypeId(compound.getString("Type"));
        empTicks = compound.getInteger("EmpTicks");
        setState(compound.getBoolean("ShotDown") ? VehicleState.SHOT_DOWN : empTicks > 0 ? VehicleState.EMPED : VehicleState.FLYING);
        flight.velocity.set(compound.getDouble("VelocityX"), compound.getDouble("VelocityY"), compound.getDouble("VelocityZ"));
        owner = compound.hasUniqueId("Owner") ? compound.getUniqueId("Owner") : null;
        nav.read(compound);
        fuel = compound.getDouble("Fuel");
        setPower(Power.read(compound));
        setHealth(compound.getFloat("Health"));
        lockCharges.read(compound);
        Loadout loadout = ItemVehicle.readLoadout(compound);
        CargoCrate.readList(compound).forEach(loadout::addCrate);
        setLoadout(loadout);
        designatedTarget = compound.hasKey("DesignatedX")
                ? new Vec3d(compound.getDouble("DesignatedX"), compound.getDouble("DesignatedY"), compound.getDouble("DesignatedZ")) : null;
        dataManager.set(STRIKING, designatedTarget != null);
        flight.heading = compound.getDouble("Heading");
        flight.pitch = compound.getDouble("Pitch");
        flight.bank = compound.getDouble("Bank");
        flight.speed = compound.getDouble("Speed");
        flight.position.set(posX, posY, posZ);
        modes.read(compound);
        syncPresentation();
    }
}
