package io.github.duckysmacky.combatdrones.common.entity.vehicle;


import io.github.duckysmacky.combatdrones.common.component.SyncedLockCharges;
import io.github.duckysmacky.combatdrones.common.entity.base.LockOnCarrier;
import io.github.duckysmacky.combatdrones.common.entity.base.Repairable;
import io.github.duckysmacky.combatdrones.common.entity.base.VehicleState;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityBomb;
import io.github.duckysmacky.combatdrones.common.util.AmmoLoading;
import io.github.duckysmacky.combatdrones.common.util.DamageEffects;
import io.github.duckysmacky.combatdrones.common.util.Feedback;
import io.github.duckysmacky.combatdrones.common.util.VehicleExplosion;
import io.github.duckysmacky.combatdrones.common.world.ChunkAnchor;
import io.github.duckysmacky.combatdrones.server.system.Emp;
import io.github.duckysmacky.combatdrones.server.system.FiberServer;
import io.github.duckysmacky.combatdrones.server.system.RemoteSessions;
import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.registry.ModItems;
import io.github.duckysmacky.combatdrones.common.registry.ModSounds;
import io.github.duckysmacky.combatdrones.common.config.DroneSettings;
import io.github.duckysmacky.combatdrones.common.config.LockOnSettings;
import io.github.duckysmacky.combatdrones.common.config.ModConfig;
import io.github.duckysmacky.combatdrones.common.item.ItemBattery;
import io.github.duckysmacky.combatdrones.common.item.ItemBomb;
import io.github.duckysmacky.combatdrones.common.item.ItemVehicle;
import io.github.duckysmacky.combatdrones.common.item.ItemRemote;
import io.github.duckysmacky.combatdrones.common.network.toclient.DroneStatePacket;
import io.github.duckysmacky.combatdrones.common.network.ModNetwork;
import io.github.duckysmacky.combatdrones.common.rules.DroneSystems;
import io.github.duckysmacky.combatdrones.common.physics.FiberLine;
import io.github.duckysmacky.combatdrones.common.physics.HandFlownFlight;
import io.github.duckysmacky.combatdrones.common.data.BatteryPack;
import io.github.duckysmacky.combatdrones.common.data.DropBombType;
import io.github.duckysmacky.combatdrones.common.data.DroneEquipment;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.data.VehicleTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.MoverType;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.ItemHandlerHelper;

import javax.annotation.Nullable;
import javax.vecmath.Quat4d;
import java.util.ArrayDeque;
import java.util.List;
import java.util.UUID;

/**
 * Shared entity for every DRONE drone type (FPV racers, DJI drone); behaviour differences come from
 * its {@link VehicleType}. The server owns the flight state; the pilot's client predicts it (see client code).
 */
public class EntityHandFlownDrone extends Entity implements ChunkAnchor.Holder, LockOnCarrier, Repairable {
    /** Impact speed (blocks/tick) below which a collision is a landing, not a crash. */
    static final double ARM_SPEED = 0.25;
    /** Crash damage per block/tick of impact speed for drones that don't detonate. */
    private static final float CRASH_DAMAGE_PER_SPEED = 8.0F;
    /** Blocks; matches the tracker range so a drone is visible wherever it's tracked. */
    private static final double RENDER_DISTANCE = 160.0;

    private static final DataParameter<String> TYPE_ID = EntityDataManager.createKey(EntityHandFlownDrone.class, DataSerializers.STRING);
    private static final DataParameter<Float> ROLL = EntityDataManager.createKey(EntityHandFlownDrone.class, DataSerializers.FLOAT);
    /** Entity ID of the player flying this drone, or -1. Lets the pilot's client know to switch into FPV. */
    private static final DataParameter<Integer> PILOT_ID = EntityDataManager.createKey(EntityHandFlownDrone.class, DataSerializers.VARINT);
    private static final DataParameter<Boolean> MOTORS_ON = EntityDataManager.createKey(EntityHandFlownDrone.class, DataSerializers.BOOLEAN);
    /** {@link VehicleState}: flying, knocked out by an EMP or shot down; the last two fall with the motors dead and no control. */
    private static final DataParameter<Byte> STATE = EntityDataManager.createKey(EntityHandFlownDrone.class, DataSerializers.BYTE);
    /** Installed {@link BatteryPack} ordinal, or -1. Synced because the pack's weight changes flight prediction. */
    private static final DataParameter<Integer> BATTERY_PACK = EntityDataManager.createKey(EntityHandFlownDrone.class, DataSerializers.VARINT);
    /** Health as a fraction of max, for damage smoke on every client and the pilot's HUD. */
    private static final DataParameter<Float> HEALTH_FRACTION = EntityDataManager.createKey(EntityHandFlownDrone.class, DataSerializers.FLOAT);
    /**
     * Loaded payload, synced to every client (HUD and the bombs drawn under the drone): low byte = count, next byte =
     * {@link DropBombType} ordinal + 1 for bomb bays (0 for grenades or empty).
     */
    private static final DataParameter<Integer> PAYLOAD = EntityDataManager.createKey(EntityHandFlownDrone.class, DataSerializers.VARINT);
    /** Thrust as a fraction of maximum, for motor sound pitch on every client. */
    private static final DataParameter<Float> THRUST = EntityDataManager.createKey(EntityHandFlownDrone.class, DataSerializers.FLOAT);
    /**
     * The flight mode ordinal (-1 = never flown with motors on) and stick throttle it last flew with motors on, so a
     * pilot taking over again carries on in the same mode.
     */
    private static final DataParameter<Integer> FLIGHT_MODE = EntityDataManager.createKey(EntityHandFlownDrone.class, DataSerializers.VARINT);
    private static final DataParameter<Float> FLIGHT_THROTTLE = EntityDataManager.createKey(EntityHandFlownDrone.class, DataSerializers.FLOAT);
    /** Sensor types (Recon Drone): lock-on charges, synced for the HUD (see SyncedLockCharges). */
    private static final DataParameter<Integer> LOCK_RELOAD_LENGTH = EntityDataManager.createKey(EntityHandFlownDrone.class, DataSerializers.VARINT);
    private static final DataParameter<Integer> LOCK_MAX = EntityDataManager.createKey(EntityHandFlownDrone.class, DataSerializers.VARINT);
    private static final DataParameter<Integer> LOCK_CHARGES = EntityDataManager.createKey(EntityHandFlownDrone.class, DataSerializers.VARINT);
    private static final DataParameter<Integer> LOCK_READY_TICK = EntityDataManager.createKey(EntityHandFlownDrone.class, DataSerializers.VARINT);
    /** Fiber-optic types: whole blocks of fiber off the spool, for the HUD. */
    private static final DataParameter<Integer> FIBER_USED = EntityDataManager.createKey(EntityHandFlownDrone.class, DataSerializers.VARINT);
    private static final SyncedLockCharges.Keys LOCK_KEYS = new SyncedLockCharges.Keys(LOCK_MAX, LOCK_CHARGES, LOCK_READY_TICK, LOCK_RELOAD_LENGTH);
    private static final String OUT_OF_RANGE = "message.combat_drones.out_of_range";
    private static final String FIBER_CUT = "message.combat_drones.fiber_cut";
    /** Blocks from the drone (first flight) or the fiber's loose end (later ones) within which a pilot can plug in. */
    private static final double FIBER_PLUG_RANGE = 16;
    /** Height of the fiber's end over the pilot's feet. */
    private static final double FIBER_PLUG_HEIGHT = 1;
    /** Inputs the server holds ahead of simulation; anything beyond this is dropped (per-drone rate limit). */
    private static final int MAX_QUEUED_INPUTS = 3;
    private final ChunkAnchor anchor = new ChunkAnchor(this);
    private final SyncedLockCharges lockCharges = new SyncedLockCharges(this, LOCK_KEYS);

    protected final HandFlownFlight.State flightState = new HandFlownFlight.State();
    @Nullable
    private UUID owner;
    private float health;
    /** Server-side battery charge in charge units; capacity depends on the type and installed pack. */
    private double charge;

    // Server-side piloting state
    @Nullable
    private EntityPlayerMP pilot;
    private final ArrayDeque<InputFrame> inputQueue = new ArrayDeque<>();
    /** Just shot down: world time until which further damage is ignored (not saved: a restart only shortens it). */
    private long graceUntil;
    /** Ticks left EMP-disabled. */
    private int empTicks;
    private HandFlownFlight.Input lastInput = HandFlownFlight.Input.MOTORS_OFF;
    private int lastQueuedSequence = Integer.MIN_VALUE;
    /** Ticks until the trigger can fire again (rate limit for TriggerPacket). */
    private int triggerCooldown;
    private static final int TRIGGER_COOLDOWN_TICKS = 10;
    /**
     * Set whenever the pilot leaves (G, out of range, goggles off, remote away, death, logout): it keeps flying on the
     * pilot's last input instead of hovering, so leaving a drone mid-flight is a real risk (a racer just carries on
     * until it hits something).
     * shortcut: not saved to NBT; a drifting drone that gets unloaded resumes in hover hold.
     */
    @Nullable
    private HandFlownFlight.Input driftInput;
    protected int lastProcessedSequence;
    /** Server, fiber-optic types: the fiber laid since the first flight, null before it. */
    @Nullable
    private FiberLine fiber;
    /** The fiber is severed for good: this drone can't be flown until it's picked up and set down with a fresh spool. */
    private boolean fiberCut;
    /** The owner holds the fiber's end, and it follows them; otherwise it lies loose where they let go. */
    private boolean fiberHeld;
    /** Server: where the owner last held the fiber's end, and what it's attached to (their body while they fly), or -1. */
    @Nullable
    private Vec3d fiberPlug;
    private int fiberAnchorId = -1;

    public float prevRoll;

    // Client-side prediction, only active on the pilot's own client
    private boolean locallyPiloted;
    /** Pilot's client: last battery level the server reported (HUD + prediction). */
    private float knownBatteryFraction;
    @Nullable
    private InputFrame pendingPrediction;
    private final ArrayDeque<InputFrame> predictionHistory = new ArrayDeque<>();
    /** Orientation before this tick's predicted step; the FPV camera interpolates from it. */
    public final Quat4d prevOrientation = new Quat4d(0, 0, 0, 1);
    /** Inputs kept for replay; must cover a round trip (40 ticks = 2 s of latency). */
    private static final int PREDICTION_HISTORY = 40;

    public EntityHandFlownDrone(World world) {
        super(world);
        setSize(0.6F, 0.3F);
    }

    public EntityHandFlownDrone(World world, VehicleType type, double x, double y, double z, float yaw) {
        this(world);
        dataManager.set(TYPE_ID, type.getId());
        setHealth(type.getMaxHP());
        setPosition(x, y, z);
        flightState.position.set(x, y, z);
        flightState.orientation.set(HandFlownFlight.fromEuler(yaw, 0, 0));
        rotationYaw = yaw;
    }

    @Override
    protected void entityInit() {
        dataManager.register(TYPE_ID, "");
        dataManager.register(ROLL, 0.0F);
        dataManager.register(PILOT_ID, -1);
        dataManager.register(MOTORS_ON, false);
        dataManager.register(STATE, (byte) 0);
        dataManager.register(BATTERY_PACK, -1);
        dataManager.register(THRUST, 0.0F);
        dataManager.register(FLIGHT_MODE, -1);
        dataManager.register(FLIGHT_THROTTLE, 0.0F);
        dataManager.register(HEALTH_FRACTION, 1.0F);
        dataManager.register(PAYLOAD, 0);
        dataManager.register(FIBER_USED, 0);
        LOCK_KEYS.register(dataManager);
    }

    public float getHealthFraction() {
        return dataManager.get(HEALTH_FRACTION);
    }

    private void setHealth(float value) {
        health = value;
        VehicleType type = getVehicleType();
        dataManager.set(HEALTH_FRACTION, type == null ? 1.0F : Math.max(0, Math.min(1, value / type.getMaxHP())));
    }

    public void setHealthFraction(float fraction) {
        VehicleType type = getVehicleType();
        if (type != null) {
            setHealth(Math.min(1, fraction) * type.getMaxHP());
        }
    }

    @Override
    public float repairableHealth() {
        return isDead || isShotDown() ? -1 : getHealthFraction();
    }

    @Override
    public void repair(float fraction) {
        setHealthFraction(getHealthFraction() + fraction);
    }

    /** Client: ticks left of the red hit flash. */
    public int hitFlashTicks;

    /** Client: {@code ticksExisted} when it was last handled (battery, payload, link), for the settle animation. */
    public int handledAt = -100;

    @Override
    public void handleStatusUpdate(byte id) {
        if (id == DamageEffects.HIT_STATUS) {
            hitFlashTicks = DamageEffects.HIT_FLASH_TICKS;
        } else if (id == Feedback.HANDLED_STATUS) {
            handledAt = ticksExisted;
            Feedback.handled(this);
        } else {
            super.handleStatusUpdate(id);
        }
    }


    public float getThrust() {
        return dataManager.get(THRUST);
    }

    /** Motors need an installed pack with charge left. */
    private boolean hasPower() {
        return getBatteryPack() != null && charge > 0;
    }

    @Nullable
    public BatteryPack getBatteryPack() {
        return BatteryPack.byIndex(dataManager.get(BATTERY_PACK));
    }

    /** Full charge for the installed pack, or 0 without one. */
    private double getCapacity() {
        VehicleType type = getVehicleType();
        BatteryPack pack = getBatteryPack();
        return type == null || pack == null ? 0 : pack.capacityFor(type);
    }

    /** Server: 0..1 charge of the installed pack (0 without one). */
    public double getChargeFraction() {
        double capacity = getCapacity();
        return capacity > 0 ? Math.min(1, charge / capacity) : 0;
    }

    public int getPilotId() {
        return dataManager.get(PILOT_ID);
    }

    /** The mode it last flew with motors on, or null if it never has. */
    @Nullable
    public HandFlownFlight.Mode getFlightMode() {
        int ordinal = dataManager.get(FLIGHT_MODE);
        return ordinal < 0 || ordinal >= HandFlownFlight.Mode.values().length ? null : HandFlownFlight.Mode.values()[ordinal];
    }

    /** The stick throttle it last flew with motors on. */
    public double getFlightThrottle() {
        return dataManager.get(FLIGHT_THROTTLE);
    }

    public boolean areMotorsOn() {
        return dataManager.get(MOTORS_ON);
    }

    @Nullable
    public VehicleType getVehicleType() {
        return VehicleTypes.get(dataManager.get(TYPE_ID));
    }

    public float getRoll() {
        return dataManager.get(ROLL);
    }

    /** 0..1 of the fiber left on the spool (fiber-optic types). */
    public double getFiberLeft(VehicleType type) {
        return Math.max(0, 1 - dataManager.get(FIBER_USED) / type.getFiberLength());
    }

    public int getPayloadCount() {
        return dataManager.get(PAYLOAD) & 0xFF;
    }

    /** Which bomb size is in the bay, or null (empty bay, or a grenade drone). */
    @Nullable
    public DropBombType getPayloadBomb() {
        return DropBombType.byIndex((dataManager.get(PAYLOAD) >> 8) - 1);
    }

    private void setPayload(int count, @Nullable DropBombType bomb) {
        dataManager.set(PAYLOAD, count | (count > 0 && bomb != null ? bomb.ordinal() + 1 : 0) << 8);
    }

    /** Takes the type's hitbox size, also after a config reload; setSize keeps the min corner, so re-centre. */
    private void fitHitbox(@Nullable VehicleType type) {
        if (type != null && (width != type.getHitboxWidth() || height != type.getHitboxHeight())) {
            setSize(type.getHitboxWidth(), type.getHitboxHeight());
            setPosition(posX, posY, posZ);
        }
    }

    @Override
    public void onUpdate() {
        prevRoll = getRoll();
        super.onUpdate();
        fitHitbox(getVehicleType());
        if (world.isRemote) {
            if (locallyPiloted) {
                predictStep();
            }
            if (hitFlashTicks > 0) {
                hitFlashTicks--;
            }
            DamageEffects.damageSmoke(this, getHealthFraction());
            if (isEmpDisabled() && rand.nextInt(3) == 0) {
                Emp.crackle(this);
            }
            if (isShotDown()) {
                DamageEffects.burningTrail(this);
            }
            return;
        }
        VehicleType type = getVehicleType();
        if (type == null) {
            CombatDrones.logger.warn("Removing drone with unknown type '{}'", dataManager.get(TYPE_ID));
            setDead();
            return;
        }
        if (triggerCooldown > 0) {
            triggerCooldown--;
        }
        if (type.isSensor()) {
            lockCharges.tick(getLockOnSettings());
        }
        if (pilot != null) {
            String problem = checkPilot(pilot);
            if (problem != null) {
                clearPilot(problem.equals(OUT_OF_RANGE) ? LinkLoss.SIGNAL : problem.equals(FIBER_CUT) ? LinkLoss.FIBER : LinkLoss.OTHER);
            }
        }
        HandFlownFlight.Input input = nextInput();
        if (isDisabled()) {
            // The pilot's input still arrives but does nothing; afterwards the motors stay off until a pilot spins them up
            input = HandFlownFlight.Input.MOTORS_OFF;
            if (isEmpDisabled() && --empTicks <= 0) {
                empTicks = 0;
                setState(VehicleState.FLYING);
            }
        }
        if (input.motorsOn && !hasPower()) {
            input = HandFlownFlight.Input.MOTORS_OFF;
            if (pilot != null && areMotorsOn()) {
                pilot.sendStatusMessage(new TextComponentTranslation("message.combat_drones.battery_empty"), true);
            }
        }
        dataManager.set(MOTORS_ON, input.motorsOn);
        if (input.motorsOn) {
            dataManager.set(FLIGHT_MODE, input.mode.ordinal());
            dataManager.set(FLIGHT_THROTTLE, (float) input.throttle);
        }
        // The entity position is the truth: picks up /tp, pistons, or a position set after NBT load
        flightState.position.set(posX, posY, posZ);
        double thrust = stepFlight(input, type);
        dataManager.set(THRUST, (float) thrust);
        if (input.motorsOn) {
            charge = Math.max(0, charge - DroneSystems.drainPerTick(type.getDrainRatePerTick(), thrust));
        }
        applyStepToEntity(type);
        if (fiber != null && !isDead) {
            payOutFiber(type);
        }
        // While its motors run it stays loaded, so a drone left flying far away (pilot gone, signal lost) keeps
        // flying, draining its battery, and stays reachable; once they stop, its chunk can unload normally
        if (input.motorsOn && !isDead) {
            anchor.hold(posX + flightState.velocity.x * 20, posZ + flightState.velocity.z * 20);
        } else {
            anchor.release();
        }
        if (pilot != null && !isDead) {
            ModNetwork.CHANNEL.sendTo(new DroneStatePacket(this, lastProcessedSequence), pilot);
        }
    }

    private void payOutFiber(VehicleType type) {
        FiberServer.track(this, fiber);
        long now = world.getTotalWorldTime();
        Vec3d plug = followOwner();
        fiber.extendTo(posX, posY, posZ, type.getFiberLength(), now, this::groundBelow);
        if (plug != null) {
            fiber.extendFrom(plug.x, plug.y, plug.z, type.getFiberLength(), now, this::groundBelow);
        }
        double used = fiber.usedAt(new double[]{posX, posY, posZ}, plug == null ? null : new double[]{plug.x, plug.y, plug.z});
        dataManager.set(FIBER_USED, (int) used);
        if (used >= type.getFiberLength()) {
            FiberServer.tearOff(this);
        }
    }

    private double groundBelow(double x, double y, double z) {
        RayTraceResult hit = world.rayTraceBlocks(new Vec3d(x, y, z), new Vec3d(x, 0, z), true, true, false);
        return hit == null ? 0 : hit.hitVec.y + 0.04;
    }

    /** Server: the held end of the fiber moves with the owner (their body while they fly); it drops if they die or leave. */
    @Nullable
    private Vec3d followOwner() {
        if (!fiberHeld) {
            return null;
        }
        EntityPlayer player = owner == null ? null : world.getPlayerEntityByUUID(owner);
        if (player == null || !player.isEntityAlive()) {
            dropFiber();
            return null;
        }
        Vec3d home = RemoteSessions.homeOf(player);
        Entity body = RemoteSessions.bodyOf(player);
        fiberPlug = (home != null ? home : player.getPositionVector()).add(0, FIBER_PLUG_HEIGHT, 0);
        fiberAnchorId = (body != null ? body : player).getEntityId();
        return fiberPlug;
    }

    /** Server: where the owner holds the fiber's end, or null if it lies loose. */
    @Nullable
    public Vec3d getFiberPlug() {
        return fiberHeld ? fiberPlug : null;
    }

    /** Server: the entity holding the fiber's end, or -1. */
    public int getFiberAnchorId() {
        return fiberHeld && fiberPlug != null ? fiberAnchorId : -1;
    }

    /** The end of the fiber falls where it was held. */
    private void dropFiber() {
        if (fiberHeld && fiber != null && fiberPlug != null) {
            fiber.dropFirst(fiberPlug.x, fiberPlug.y, fiberPlug.z, world.getTotalWorldTime(), this::groundBelow);
        }
        fiberHeld = false;
    }

    /**
     * Server: Shift + right-click with the linked remote. The owner lets go of the fiber where they stand, so it stops
     * following them. Returns the message to show, or null if this isn't a fiber-optic drone.
     */
    @Nullable
    public String letGoOfFiber(EntityPlayer player) {
        VehicleType type = getVehicleType();
        if (type == null || !type.isFiberOptic() || !isOwnedBy(player)) {
            return null;
        }
        if (!fiberHeld || fiber == null) {
            return "message.combat_drones.fiber_not_held";
        }
        followOwner();
        dropFiber();
        return "message.combat_drones.fiber_dropped";
    }

    /** Server: the fiber was severed; the next pilot check drops the link. */
    public void onFiberCut() {
        dropFiber();
        fiber = null;
        fiberCut = true;
    }

    /**
     * One queued input per tick, in order; if the client fell behind, repeat its last intent. A drone nobody is
     * flying keeps its motors as they were: running means it carries on with its last input (or holds position in
     * hover if it has none), off means it falls.
     */
    private HandFlownFlight.Input nextInput() {
        if (pilot == null) {
            return unattendedInput();
        }
        InputFrame frame = inputQueue.poll();
        if (frame != null) {
            lastInput = frame.input;
            lastProcessedSequence = frame.sequence;
        }
        return lastInput;
    }

    private HandFlownFlight.Input unattendedInput() {
        if (!areMotorsOn()) {
            driftInput = null;
            return HandFlownFlight.Input.MOTORS_OFF;
        }
        return driftInput != null ? driftInput : holdInput();
    }

    private boolean isDjiScheme() {
        VehicleType type = getVehicleType();
        return type != null && type.getControlScheme() == VehicleType.ControlScheme.DJI;
    }

    /** Neutral position hold in the drone's own scheme. */
    private HandFlownFlight.Input holdInput() {
        return isDjiScheme() ? HandFlownFlight.Input.GPS_HOLD : HandFlownFlight.Input.HOLD_POSITION;
    }

    /**
     * Clients choose the flight mode, so a modified client could ask for any of them; only the modes of this
     * drone's scheme are allowed (a DJI can't be flown in acro, an FPV quad can't use GPS velocity hold).
     */
    public static HandFlownFlight.Mode clampMode(boolean dji, HandFlownFlight.Mode requested) {
        if (dji == (requested == HandFlownFlight.Mode.GPS)) {
            return requested;
        }
        return dji ? HandFlownFlight.Mode.GPS : HandFlownFlight.Mode.HOVER;
    }

    private HandFlownFlight.Input restrictToScheme(HandFlownFlight.Input input) {
        HandFlownFlight.Mode allowed = clampMode(isDjiScheme(), input.mode);
        if (allowed == input.mode) {
            return input;
        }
        return new HandFlownFlight.Input(input.throttle, input.vertical, input.pitch, input.roll, input.yaw, allowed, input.motorsOn);
    }

    /**
     * Server: the pilot pulled the trigger. Bomb-carrying drones release one bomb below the airframe; racers with a
     * grenade loaded detonate on the spot.
     */
    public void onTrigger(EntityPlayerMP sender) {
        VehicleType type = getVehicleType();
        if (sender != pilot || triggerCooldown > 0 || type == null || isDisabled()) {
            return;
        }
        triggerCooldown = TRIGGER_COOLDOWN_TICKS;
        // FPV racer with a grenade aboard: the trigger is an airburst
        if (type.isImpactDetonates() && type.getPayload() == VehicleType.PayloadKind.GRENADE && getPayloadCount() > 0) {
            detonate(type);
            return;
        }
        DropBombType bomb = getPayloadBomb();
        int count = getPayloadCount();
        if (type.getPayload() != VehicleType.PayloadKind.BOMB || bomb == null || count <= 0) {
            return;
        }
        setPayload(count - 1, bomb);
        HandFlownFlight.State state = flightState;
        world.spawnEntity(new EntityBomb(world, bomb, posX, posY - 0.35, posZ, state.velocity.x, state.velocity.y, state.velocity.z, owner, this));
        world.playSound(null, posX, posY, posZ, ModSounds.BOMB_RELEASE, SoundCategory.NEUTRAL, 1.0F, 1.0F);
        world.playSound(null, posX, posY, posZ, ModSounds.DRONE_BATTERY, SoundCategory.NEUTRAL, 1.0F, 0.6F);
    }

    /** Server: accept a control input from the network. Only the current pilot's inputs count. */
    public void queueInput(EntityPlayerMP sender, int sequence, HandFlownFlight.Input input) {
        if (sender != pilot || sequence <= lastQueuedSequence) {
            return;
        }
        lastQueuedSequence = sequence;
        if (inputQueue.size() >= MAX_QUEUED_INPUTS) {
            inputQueue.poll();
        }
        inputQueue.add(new InputFrame(sequence, restrictToScheme(input)));
    }

    /**
     * Why {@code player} can't fly this drone right now, as a translation key, or null if they can. Checked on
     * takeoff and every tick while flying.
     */
    @Nullable
    public String checkPilot(EntityPlayerMP player) {
        VehicleType type = getVehicleType();
        if (!player.isEntityAlive() || player.hasDisconnected() || player.world != world || type == null) {
            return "message.combat_drones.cannot_pilot";
        }
        if (!isOwnedBy(player)) {
            return "message.combat_drones.owned_by_other";
        }
        if (player.getItemStackFromSlot(EntityEquipmentSlot.HEAD).getItem() != ModItems.fpvGoggles) {
            return "message.combat_drones.need_goggles";
        }
        if (!getUniqueID().equals(heldRemoteLink(player))) {
            return "message.combat_drones.need_remote";
        }
        // Signal runs from where the pilot stands: their body (home) while flying, since they ride the drone
        Vec3d home = RemoteSessions.homeOf(player);
        if (type.isFiberOptic()) {
            return checkFiber(home != null ? home : player.getPositionVector());
        }
        double distanceSq = home != null ? getDistanceSq(home.x, home.y, home.z) : getDistanceSq(player);
        if (distanceSq > type.getSignalRange() * type.getSignalRange()) {
            return OUT_OF_RANGE;
        }
        return null;
    }

    /** A fiber has no range to check, but the pilot has to sit where it is plugged in. */
    @Nullable
    private String checkFiber(Vec3d home) {
        if (fiberCut) {
            return FIBER_CUT;
        }
        if (fiber == null) {
            return getDistanceSq(home.x, home.y, home.z) > FIBER_PLUG_RANGE * FIBER_PLUG_RANGE ? "message.combat_drones.fiber_too_far" : null;
        }
        FiberLine.Node end = fiber.first();
        boolean reaches = fiberHeld || home.squareDistanceTo(end.x, end.restY, end.z) <= FIBER_PLUG_RANGE * FIBER_PLUG_RANGE;
        return reaches ? null : "message.combat_drones.fiber_end_too_far";
    }

    private void setPilot(EntityPlayerMP player) {
        pilot = player;
        VehicleType type = getVehicleType();
        if (type != null && type.isFiberOptic()) {
            if (fiber == null) {
                fiber = new FiberLine(player.posX, player.posY + FIBER_PLUG_HEIGHT, player.posZ, world.getTotalWorldTime(), this::groundBelow);
            }
            fiberHeld = true;
        }
        driftInput = null;
        inputQueue.clear();
        // Until the pilot's first input arrives, keep doing what the drone was already doing
        lastInput = unattendedInput();
        lastQueuedSequence = Integer.MIN_VALUE;
        dataManager.set(PILOT_ID, player.getEntityId());
        RemoteSessions.startDrone(player, this);
    }

    private enum LinkLoss {
        /** The pilot left on purpose (G): no message. */
        NONE,
        /** Flew out of range: "signal lost". */
        SIGNAL,
        /** The fiber was cut, or ran out. */
        FIBER,
        /** Goggles off, remote put away, death, logout: "link lost". */
        OTHER
    }

    private void clearPilot(LinkLoss reason) {
        if (pilot != null && reason != LinkLoss.NONE) {
            pilot.sendStatusMessage(new TextComponentTranslation(reason == LinkLoss.SIGNAL ? "message.combat_drones.signal_lost"
                    : reason == LinkLoss.FIBER ? "message.combat_drones.fiber_lost" : "message.combat_drones.link_lost"), true);
        }
        // However the link ends, the drone carries on with the current motion rather than parking in hover.
        // DJI mouse yaw is a momentary turn, not a held stick: don't let a drifting drone spin forever
        driftInput = lastInput.mode == HandFlownFlight.Mode.GPS
                ? new HandFlownFlight.Input(lastInput.throttle, lastInput.vertical, lastInput.pitch, lastInput.roll, 0, lastInput.mode, lastInput.motorsOn)
                : lastInput;
        EntityPlayerMP former = pilot;
        pilot = null;
        inputQueue.clear();
        dataManager.set(PILOT_ID, -1);
        if (former != null) {
            RemoteSessions.end(former, null); // back to their body
        }
    }

    /** Server: the pilot's session ended elsewhere (death, logout, this drone removed): drop the link, keep flying. */
    public void releasePilot(EntityPlayerMP player) {
        if (pilot == player) {
            clearPilot(LinkLoss.OTHER);
        }
    }

    @Override
    public void setDead() {
        if (!world.isRemote) {
            RemoteSessions.onUnitRemoved(this); // pilot back to their body before any explosion
            dropFiber();
            anchor.release();
        }
        super.setDead();
    }

    @Override
    public void adoptChunkTicket(ForgeChunkManager.Ticket ticket) {
        anchor.adopt(ticket);
    }

    /** The pilot rides along invisibly; centre their hitbox on the airframe. */
    @Override
    public double getMountedYOffset() {
        return height / 2 - 0.55;
    }

    /** Server: G key. Exits FPV if already flying the remote's drone, otherwise tries to take off with it. */
    public static void togglePilot(EntityPlayerMP player) {
        UUID linked = heldRemoteLink(player);
        if (linked == null) {
            player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.need_remote"), true);
            return;
        }
        Entity entity = ((WorldServer) player.world).getEntityFromUuid(linked);
        if (!(entity instanceof EntityHandFlownDrone) || entity.isDead) {
            player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.drone_not_found"), true);
            return;
        }
        EntityHandFlownDrone drone = (EntityHandFlownDrone) entity;
        if (drone.pilot == player) {
            drone.clearPilot(LinkLoss.NONE);
            return;
        }
        String problem = drone.checkPilot(player);
        if (problem != null) {
            player.sendStatusMessage(new TextComponentTranslation(problem), true);
            return;
        }
        drone.setPilot(player);
    }

    @Nullable
    private static UUID heldRemoteLink(EntityPlayer player) {
        for (EnumHand hand : EnumHand.values()) {
            ItemStack stack = player.getHeldItem(hand);
            if (stack.getItem() == ModItems.fpvRemote) {
                return ItemRemote.getLinkedDrone(stack);
            }
        }
        return null;
    }

    private static final class InputFrame {
        final int sequence;
        final HandFlownFlight.Input input;

        InputFrame(int sequence, HandFlownFlight.Input input) {
            this.sequence = sequence;
            this.input = input;
        }
    }

    /** Flight tuning for this drone: its type's stats, slowed down by the weight of the installed pack. */
    HandFlownFlight.Params flightParams(VehicleType type) {
        BatteryPack pack = getBatteryPack();
        double weight = pack == null ? 1.0 : pack.getPerformanceMultiplier();
        DropBombType bomb = getPayloadBomb();
        if (bomb != null) {
            // Each bomb carried costs a little speed; capped so a full bay never cripples the drone
            weight *= Math.max(0.5, 1 - bomb.getWeight() * getPayloadCount());
        }
        return new HandFlownFlight.Params(type.getMaxSpeed() * weight, type.getAcceleration() * weight);
    }

    /**
     * Moves the entity to where physics wants it, letting vanilla block collision clip the move, then feeds the
     * clipped result back into the flight state. Returns the speed lost to collisions this tick.
     */
    protected double moveWithCollision() {
        double wantedX = flightState.position.x - posX;
        double wantedY = flightState.position.y - posY;
        double wantedZ = flightState.position.z - posZ;
        double startX = posX;
        double startY = posY;
        double startZ = posZ;
        move(MoverType.SELF, wantedX, wantedY, wantedZ);
        double movedX = posX - startX;
        double movedY = posY - startY;
        double movedZ = posZ - startZ;
        flightState.position.set(posX, posY, posZ);
        flightState.velocity.set(movedX, movedY, movedZ);
        double blockedX = wantedX - movedX;
        double blockedY = wantedY - movedY;
        double blockedZ = wantedZ - movedZ;
        return Math.sqrt(blockedX * blockedX + blockedY * blockedY + blockedZ * blockedZ);
    }

    /** Server-side: collide, then copy orientation into the vanilla-synced rotation fields. */
    private void applyStepToEntity(VehicleType type) {
        double speedBefore = flightState.velocity.length();
        // Swept volume of this tick's move: at racer speeds the drone covers more than a player's width per tick,
        // so checking only where it ends up would let it pass straight through people
        AxisAlignedBB swept = getEntityBoundingBox().expand(flightState.position.x - posX, flightState.position.y - posY, flightState.position.z - posZ);
        double impactSpeed = moveWithCollision();
        if (impactSpeed < ARM_SPEED && speedBefore >= ARM_SPEED && hitsEntity(swept)) {
            impactSpeed = speedBefore;
        }
        syncRotation();
        if (impactSpeed >= ARM_SPEED || (isShotDown() && (impactSpeed > 1e-3 || onGround || isInWater()))) {
            onImpact(type, impactSpeed);
        }
    }

    protected void syncRotation() {
        double[] euler = HandFlownFlight.toEuler(flightState.orientation);
        rotationYaw = (float) euler[0];
        rotationPitch = (float) euler[1];
        if (!world.isRemote) {
            dataManager.set(ROLL, (float) euler[2]);
        }
    }

    public HandFlownFlight.State getFlightState() {
        return flightState;
    }

    /** Where the fixed FPV camera points, as {yaw, pitch} in entity degrees (server: aims lock-ons, never the client). */
    public float[] cameraYawPitch() {
        double[] euler = HandFlownFlight.fpvCameraEuler(flightState.orientation);
        return new float[] {(float) euler[0], (float) euler[1]};
    }

    @Override
    public boolean spendLockCharge() {
        return lockCharges.spend();
    }

    @Override
    public LockOnSettings getLockOnSettings() {
        return ModConfig.droneSettings(getVehicleType()).lockOn;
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

    public boolean isLocallyPiloted() {
        return locallyPiloted;
    }

    /** Client: this player just became the pilot. Seed prediction from what the tracker last told us. */
    public void startLocalPiloting() {
        locallyPiloted = true;
        flightState.position.set(posX, posY, posZ);
        flightState.velocity.set(0, 0, 0);
        flightState.orientation.set(HandFlownFlight.fromEuler(rotationYaw, rotationPitch, getRoll()));
        prevOrientation.set(flightState.orientation);
        predictionHistory.clear();
        pendingPrediction = null;
        // Assume powered until the first state packet says otherwise, so takeoff isn't held back
        knownBatteryFraction = 1;
    }

    public void stopLocalPiloting() {
        locallyPiloted = false;
        predictionHistory.clear();
        pendingPrediction = null;
    }

    /** Client: the input to predict with on this tick's update (same one just sent to the server). */
    public void setPredictionInput(int sequence, HandFlownFlight.Input input) {
        pendingPrediction = new InputFrame(sequence, input);
    }

    private void predictStep() {
        prevOrientation.set(flightState.orientation);
        VehicleType type = getVehicleType();
        if (pendingPrediction == null || type == null) {
            return;
        }
        flightState.position.set(posX, posY, posZ);
        stepFlight(predictedInput(pendingPrediction.input), type);
        moveWithCollision();
        syncRotation();
        predictionHistory.add(pendingPrediction);
        if (predictionHistory.size() > PREDICTION_HISTORY) {
            predictionHistory.poll();
        }
        pendingPrediction = null;
    }

    /**
     * Client: authoritative state after the server processed input {@code sequence}. Rewind to it and replay the
     * inputs the server hasn't seen yet, so the pilot keeps a responsive view that still converges on the truth.
     */
    public void reconcile(int sequence, HandFlownFlight.State serverState, float batteryFraction) {
        knownBatteryFraction = batteryFraction;
        while (!predictionHistory.isEmpty() && predictionHistory.peek().sequence <= sequence) {
            predictionHistory.poll();
        }
        VehicleType type = getVehicleType();
        if (type == null) {
            return;
        }
        flightState.position.set(serverState.position);
        flightState.velocity.set(serverState.velocity);
        flightState.orientation.set(serverState.orientation);
        setPosition(serverState.position.x, serverState.position.y, serverState.position.z);
        for (InputFrame frame : predictionHistory) {
            stepFlight(predictedInput(frame.input), type);
            moveWithCollision();
        }
        syncRotation();
    }

    /**
     * One tick of flight from {@code input}, or of the uncontrolled fall while EMP-disabled or shot down. Shared by the
     * server and the pilot's prediction (the fall settings are synced). Returns the thrust used.
     */
    private double stepFlight(HandFlownFlight.Input input, VehicleType type) {
        VehicleState state = getState();
        if (state == VehicleState.FLYING) {
            return HandFlownFlight.step(flightState, input, flightParams(type));
        }
        HandFlownFlight.stepDowned(flightState, state == VehicleState.SHOT_DOWN ? ModConfig.shotDownFall() : ModConfig.empedFall());
        return 0;
    }

    /** Mirror the server's empty-battery motor cut so prediction doesn't fly on with dead motors. */
    private HandFlownFlight.Input predictedInput(HandFlownFlight.Input input) {
        boolean powered = getBatteryPack() != null && knownBatteryFraction > 0;
        return input.motorsOn && !powered ? HandFlownFlight.Input.MOTORS_OFF : input;
    }

    public float getKnownBatteryFraction() {
        return knownBatteryFraction;
    }

    /** Tracker updates would fight our own prediction, so the pilot's client ignores them. */
    @Override
    public void setPositionAndRotationDirect(double x, double y, double z, float yaw, float pitch, int posRotationIncrements, boolean teleport) {
        if (!locallyPiloted) {
            super.setPositionAndRotationDirect(x, y, z, yaw, pitch, posRotationIncrements, teleport);
        }
    }

    private boolean hitsEntity(AxisAlignedBB box) {
        List<Entity> touching = world.getEntitiesWithinAABBExcludingEntity(this, box);
        for (Entity entity : touching) {
            if (entity.canBeCollidedWith() && entity.isEntityAlive() && !isPassenger(entity)) {
                return true;
            }
        }
        return false;
    }

    private void onImpact(VehicleType type, double impactSpeed) {
        if (isShotDown()) {
            // Going down: whatever it hits ends it, as if flown into the ground
            if (type.isImpactDetonates()) {
                detonate(type);
            } else {
                destroy();
            }
        } else if (isEmpDisabled() && type.isImpactDetonates()) {
            empDestroy((float) ModConfig.empedCrashBlastPower); // its fuze is dead: only the small blast
        } else if (type.isImpactDetonates()) {
            detonate(type);
        } else {
            damage((float) (impactSpeed * CRASH_DAMAGE_PER_SPEED));
        }
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (isEntityInvulnerable(source) || isDead || (isShotDown() && world.getTotalWorldTime() < graceUntil)) {
            return false;
        }
        if (!world.isRemote) {
            markVelocityChanged();
            damage(amount * (float) ModConfig.droneDamageTakenMultiplier);
        }
        return true;
    }

    private void damage(float amount) {
        setHealth(health - amount);
        if (health > 0) {
            DamageEffects.hit(this);
            return;
        }
        shotDown();
    }

    /**
     * Server: knocked out (shot down, or fried by an EMP). In the air, where {@code [state.shot_down] drones} allows it,
     * it first goes down burning (also from an EMP's fall). Otherwise, or shot again on the way down, a kamikaze in the
     * air goes off; anything else is destroyed.
     */
    void shotDown() {
        VehicleType kind = getVehicleType();
        if (kind != null && !isShotDown() && !onGround && ModConfig.isShotDownEnabled(kind.getCategory())) {
            goDown();
            return;
        }
        if (isEmpDisabled()) {
            empDestroy((float) ModConfig.empedCrashBlastPower);
            return;
        }
        VehicleType type = getVehicleType();
        if (type != null && type.isImpactDetonates() && !onGround) {
            detonate(type);
        } else {
            destroy();
        }
    }

    /** Server: shot down: motors dead, tumbling down out of control with {@code fallingHP} left; the pilot stays on. */
    private void goDown() {
        setState(VehicleState.SHOT_DOWN);
        empTicks = 0;
        setHealth((float) ModConfig.shotDownFallingHP);
        graceUntil = world.getTotalWorldTime() + Math.round(ModConfig.shotDownGraceSeconds * 20);
        DamageEffects.goingDown(this);
    }

    protected void detonate(VehicleType type) {
        int grenades = type.getPayload() == VehicleType.PayloadKind.GRENADE ? getPayloadCount() : 0;
        DroneSettings settings = ModConfig.droneSettings(type);
        float power = type.getBlastPower() + grenades * (float) settings.grenadeBlastBonus;
        setDead();
        if (power > 0) {
            // Kamikaze racers also throw shrapnel, so a near miss still hurts; each grenade adds more
            float shrapnel = (float) (settings.shrapnelDamage + grenades * settings.grenadeShrapnelDamage);
            VehicleExplosion.detonate((WorldServer) world, this, getBlameTarget(), posX, posY + height / 2, posZ, power,
                    shrapnel, (float) settings.shrapnelRadius);
        }
    }

    public VehicleState getState() {
        return VehicleState.byIndex(dataManager.get(STATE));
    }

    private void setState(VehicleState state) {
        dataManager.set(STATE, (byte) state.ordinal());
    }

    public boolean isEmpDisabled() {
        return getState() == VehicleState.EMPED;
    }

    public boolean isShotDown() {
        return getState() == VehicleState.SHOT_DOWN;
    }

    /** EMP-disabled or shot down: motors dead, falling, the pilot's input ignored. */
    @Override
    public boolean isDisabled() {
        return getState() != VehicleState.FLYING;
    }

    /** Server: an EMP knocks it out for good: only a small blast, no grenade or bombs going off. */
    public void empDestroy(float fizzlePower) {
        setDead();
        Emp.fizzle(this, getBlameTarget(), fizzlePower);
    }

    /**
     * Server: an EMP disables it for {@code ticks} (topped up while it stays in the field): the motors cut out and it
     * glides down; the pilot stays on but can't fly it until it wears off. A kamikaze hitting anything meanwhile only
     * gives {@code [state.emped] crashBlastPower}.
     */
    public void empDisable(int ticks) {
        if (isShotDown()) {
            return; // going down for good anyway
        }
        if (!isEmpDisabled()) {
            setState(VehicleState.EMPED);
        }
        empTicks = Math.max(empTicks, ticks);
    }

    /** Kill credit goes to the owner (the only player who can fly it), if they're online. */
    @Nullable
    protected EntityLivingBase getBlameTarget() {
        return owner != null ? world.getPlayerEntityByUUID(owner) : null;
    }

    /** Destroyed without exploding: drop the drone and anything loaded into it. */
    /**
     * Shot down or wrecked. Nothing drops: a destroyed drone is gone, along with its battery. A loaded bomb bay goes
     * off with the bombs' power (one bomb's blast, +25% per extra bomb).
     */
    protected void destroy() {
        setDead();
        DropBombType bomb = getPayloadBomb();
        int count = getPayloadCount();
        if (bomb != null && count > 0) {
            float power = (float) (bomb.getBlastPower() * (1 + 0.25 * (count - 1)));
            VehicleExplosion.detonate((WorldServer) world, this, getBlameTarget(), posX, posY + height / 2, posZ, power);
            return;
        }
        DamageEffects.wreck(this);
    }

    @Nullable
    public UUID getOwner() {
        return owner;
    }

    public boolean isOwnedBy(EntityPlayer player) {
        return player.getUniqueID().equals(owner);
    }

    @Override
    public boolean processInitialInteract(EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        if (world.isRemote) {
            boolean handled = stack.getItem() == ModItems.fpvRemote || stack.getItem() == ModItems.fragGrenade || stack.getItem() instanceof ItemBomb
                    || stack.getItem() instanceof ItemBattery || (stack.isEmpty() && player.isSneaking());
            if (handled) {
                player.swingArm(hand);
            }
            return handled;
        }
        // Anyone may repair it: the torch works through item use, not this interaction
        if (stack.getItem() == ModItems.repairTool) {
            return false;
        }
        if (owner != null && !isOwnedBy(player)) {
            player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.owned_by_other"), true);
            Feedback.deny(player);
            return true;
        }
        if (stack.getItem() == ModItems.fpvRemote) {
            owner = player.getUniqueID();
            String nameKey = getDroneItemTranslationKey();
            ItemRemote.link(stack, getUniqueID(), nameKey);
            Feedback.done(this, ModSounds.DRONE_LINK, 1.0F);
            player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.linked", new TextComponentTranslation(nameKey)), true);
            return true;
        }
        if (stack.getItem() == ModItems.fragGrenade || stack.getItem() instanceof ItemBomb) {
            attachPayload(player, stack);
            return true;
        }
        if (stack.getItem() instanceof ItemBattery) {
            swapBattery(player, stack);
            return true;
        }
        if (stack.isEmpty() && player.isSneaking()) {
            pickUp(player);
            return true;
        }
        return false;
    }

    /** Puts one pack from the held stack in; the pack that was installed (if any) goes to the player's inventory. */
    private void swapBattery(EntityPlayer player, ItemStack stack) {
        BatteryPack pack = ((ItemBattery) stack.getItem()).getPack();
        double fraction = ItemBattery.getCharge(stack);
        String nameKey = stack.getItem().getTranslationKey() + ".name";
        ItemStack removed = removeBattery();
        dataManager.set(BATTERY_PACK, pack.ordinal());
        charge = fraction * getCapacity();
        if (!player.capabilities.isCreativeMode) {
            stack.shrink(1);
        }
        if (!removed.isEmpty()) {
            ItemHandlerHelper.giveItemToPlayer(player, removed);
        }
        Feedback.done(this, ModSounds.DRONE_BATTERY, 1.0F);
        player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.battery_installed",
                new TextComponentTranslation(nameKey), Math.round(fraction * 100)), true);
    }

    /** Takes the installed pack out as an item carrying its remaining charge (empty stack if none). */
    private ItemStack removeBattery() {
        BatteryPack pack = getBatteryPack();
        if (pack == null) {
            return ItemStack.EMPTY;
        }
        ItemStack battery = ItemBattery.withCharge(ModItems.batteryItem(pack), getChargeFraction());
        dataManager.set(BATTERY_PACK, -1);
        charge = 0;
        return battery;
    }

    /**
     * Loads grenades or bombs into matching payload slots. A bomb bay holds one bomb size at a
     * time; how many fit depends on the size (bay units).
     */
    private void attachPayload(EntityPlayer player, ItemStack stack) {
        VehicleType type = getVehicleType();
        boolean grenade = stack.getItem() == ModItems.fragGrenade;
        VehicleType.PayloadKind wanted = grenade ? VehicleType.PayloadKind.GRENADE : VehicleType.PayloadKind.BOMB;
        if (type == null || type.getPayloadCapacity() == 0 || type.getPayload() != wanted) {
            player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.wrong_payload"), true);
            Feedback.deny(player);
            return;
        }
        int count = getPayloadCount();
        DropBombType bomb = grenade ? null : ((ItemBomb) stack.getItem()).getBombType();
        DropBombType loaded = getPayloadBomb();
        if (!grenade && count > 0 && loaded != bomb) {
            player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.bay_holds_other",
                    new TextComponentTranslation(ModItems.bombItem(loaded).getTranslationKey() + ".name")), true);
            Feedback.deny(player);
            return;
        }
        int capacity = DroneEquipment.payloadCapacity(type, bomb);
        if (count >= capacity) {
            player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.payload_full"), true);
            Feedback.deny(player);
            return;
        }
        String itemName = stack.getItem().getTranslationKey() + ".name";
        int loadedCount = count + AmmoLoading.load(player, stack, capacity - count, 1);
        setPayload(loadedCount, bomb);
        Feedback.done(this, ModSounds.DRONE_ATTACH, 1.0F);
        player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.payload_attached",
                new TextComponentTranslation(itemName), loadedCount, capacity), true);
    }

    private String getDroneItemTranslationKey() {
        Item droneItem = getDroneItem();
        return droneItem != null ? droneItem.getTranslationKey() + ".name" : "entity.combat_drones.hand_flown_drone.name";
    }

    @Nullable
    private Item getDroneItem() {
        return ForgeRegistries.ITEMS.getValue(new ResourceLocation(CombatDrones.MOD_ID, dataManager.get(TYPE_ID)));
    }

    private void pickUp(EntityPlayer player) {
        Item droneItem = getDroneItem();
        if (isDead || droneItem == null) {
            return;
        }
        ItemStack stack = pack(droneItem);
        FiberServer.reelIn(this);
        world.playSound(null, posX, posY, posZ, ModSounds.DRONE_PICKUP, SoundCategory.PLAYERS, 1.0F, 1.0F);
        setDead();
        ItemHandlerHelper.giveItemToPlayer(player, stack);
    }

    ItemStack pack(Item item) {
        ItemStack stack = ItemVehicle.withHealth(new ItemStack(item), getHealthFraction());
        if (getBatteryPack() != null || getPayloadCount() > 0) {
            writeEquipment(stack.getOrCreateSubCompound(DroneEquipment.ITEM_TAG));
        }
        return stack;
    }

    public void restoreFromItem(ItemStack stack) {
        setHealthFraction(ItemVehicle.getHealth(stack));
        readEquipment(stack.getSubCompound(DroneEquipment.ITEM_TAG));
    }

    @Override
    public boolean canBeCollidedWith() {
        return !isDead;
    }

    /** Vanilla scales render distance with hitbox size, which would hide a small drone past ~30 blocks. */
    @Override
    @SideOnly(Side.CLIENT)
    public boolean isInRangeToRenderDist(double distanceSq) {
        return distanceSq < RENDER_DISTANCE * RENDER_DISTANCE;
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound compound) {
        compound.setString("Type", dataManager.get(TYPE_ID));
        lockCharges.write(compound);
        compound.setInteger("EmpTicks", empTicks);
        compound.setBoolean("ShotDown", isShotDown());
        if (owner != null) {
            compound.setUniqueId("Owner", owner);
        }
        compound.setFloat("Health", health);
        writeEquipment(compound);
        Quat4d orientation = flightState.orientation;
        compound.setDouble("QX", orientation.x);
        compound.setDouble("QY", orientation.y);
        compound.setDouble("QZ", orientation.z);
        compound.setDouble("QW", orientation.w);
        // Motors and momentum persist so an unattended hovering drone is still airborne after a reload
        compound.setBoolean("MotorsOn", areMotorsOn());
        compound.setDouble("VX", flightState.velocity.x);
        compound.setDouble("VY", flightState.velocity.y);
        compound.setDouble("VZ", flightState.velocity.z);
        compound.setBoolean("FiberCut", fiberCut);
        compound.setBoolean("FiberHeld", fiberHeld);
        if (fiber != null) {
            compound.setIntArray("Fiber", fiber.save());
            compound.setInteger("FiberDimension", world.provider.getDimension());
        }
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound compound) {
        dataManager.set(TYPE_ID, compound.getString("Type"));
        lockCharges.read(compound);
        empTicks = compound.getInteger("EmpTicks");
        setState(compound.getBoolean("ShotDown") ? VehicleState.SHOT_DOWN : empTicks > 0 ? VehicleState.EMPED : VehicleState.FLYING);
        owner = compound.hasUniqueId("Owner") ? compound.getUniqueId("Owner") : null;
        setHealth(compound.getFloat("Health"));
        readEquipment(compound);
        flightState.orientation.set(compound.getDouble("QX"), compound.getDouble("QY"), compound.getDouble("QZ"), compound.getDouble("QW"));
        if (flightState.orientation.w == 0 && flightState.orientation.x == 0 && flightState.orientation.y == 0 && flightState.orientation.z == 0) {
            flightState.orientation.set(0, 0, 0, 1);
        }
        dataManager.set(MOTORS_ON, compound.getBoolean("MotorsOn"));
        flightState.velocity.set(compound.getDouble("VX"), compound.getDouble("VY"), compound.getDouble("VZ"));
        fiber = FiberLine.load(compound.getIntArray("Fiber"));
        fiberCut = compound.getBoolean("FiberCut");
        fiberHeld = compound.getBoolean("FiberHeld");
        if (fiber != null && compound.getInteger("FiberDimension") != world.provider.getDimension()) {
            onFiberCut(); // a portal severs it
        }
    }

    private void writeEquipment(NBTTagCompound compound) {
        new DroneEquipment(getBatteryPack(), charge, getPayloadCount(), getPayloadBomb()).write(compound);
    }

    private void readEquipment(@Nullable NBTTagCompound compound) {
        DroneEquipment equipment = DroneEquipment.read(compound, getVehicleType());
        setPayload(equipment.payloadCount, equipment.bomb);
        dataManager.set(BATTERY_PACK, equipment.battery == null ? -1 : equipment.battery.ordinal());
        charge = equipment.charge;
    }
}
