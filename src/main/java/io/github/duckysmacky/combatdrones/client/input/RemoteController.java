package io.github.duckysmacky.combatdrones.client.input;

import io.github.duckysmacky.combatdrones.common.config.ClientConfig;

import io.github.duckysmacky.combatdrones.client.cache.ClientIntel;
import io.github.duckysmacky.combatdrones.client.render.overlay.Tooltips;
import io.github.duckysmacky.combatdrones.client.gui.hud.UiSounds;
import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.registry.ModSounds;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityHandFlownDrone;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.github.duckysmacky.combatdrones.common.util.Raytrace;
import io.github.duckysmacky.combatdrones.common.network.toserver.DesignatePacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.FlarePacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.GunnerInputPacket;
import io.github.duckysmacky.combatdrones.common.network.ModNetwork;
import io.github.duckysmacky.combatdrones.common.network.toserver.PlannerRequestPacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.PlaneInputPacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.ReconLookPacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.TogglePilotPacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.SwitchSlotPacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.AircraftEnginePacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.AircraftModePacket;
import io.github.duckysmacky.combatdrones.common.physics.BombBallistics;
import io.github.duckysmacky.combatdrones.common.rules.StallWatch;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.data.Loadout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.entity.Entity;
import net.minecraft.network.play.client.CPacketEntityAction;
import net.minecraft.util.MovementInput;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.client.event.InputUpdateEvent;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import javax.annotation.Nullable;

/**
 * Client side of a remote session with a ramp unit: the camera rides the unit, the body stays put. In view mode (and
 * the click-designate and gunner schemes) the mouse looks around a stabilized camera; under stick control it flies the
 * plane.
 * Like {@link PilotController}, mouse movement still goes through vanilla's player turning and is read back and
 * undone, so the (invisible) body never rotates.
 */
@Mod.EventBusSubscriber(modid = CombatDrones.MOD_ID, value = Side.CLIENT)
public final class RemoteController {
    /** Camera tilt limits (vanilla pitch convention: positive = down); it pans all the way round. */
    private static final float LOOK_UP_LIMIT = -30.0F;
    private static final float LOOK_DOWN_LIMIT = 90.0F;
    /** The bombsight only looks under the plane: no higher than this far below the horizon. */
    private static final float SIGHT_UP_LIMIT = 30.0F;
    /** How far the camera looks for a block or entity to hold on to when you aim it. */
    private static final double ANCHOR_RANGE = 512.0;
    /** How far the camera holds on to an estimated ground point when the line finds nothing (unloaded terrain). */
    private static final double GROUND_FALLBACK_RANGE = 2048.0;
    private static final int MAX_ZOOM = 8;
    /** Gunner seat: the camera starts looking this far down (degrees) along the nose. */
    private static final float GUNNER_START_PITCH = 30.0F;
    /** Mouse pushes a virtual stick (degrees -> stick units) that springs back to centre, like FPV angle mode. */
    private static final double MOUSE_STICK_GAIN = 1.0 / 15.0;
    private static final double STICK_SPRING = 0.1;
    /** Free mode: degrees of mouse movement in one tick that equal full stick (full rotation rate), like FPV acro. */
    private static final double FREE_MOUSE_FULL_STICK = 4.0;
    private static final double THROTTLE_STEP = 0.02;
    /** Throttle a takeover starts at: roughly level cruise. */
    private static final double START_THROTTLE = 0.7;

    private static int unitId = -1;
    private static int droneId = -1;
    private static boolean advanced;
    private static int activeSlot;
    private static boolean parkedHintSent;

    /** Where the body stands during a remote session (signal is measured from here), or null. */
    @Nullable
    private static Vec3d droneHome;
    private static boolean control;
    private static boolean usesController;
    @Nullable
    private static EntityAircraft unit;
    /** Notices when the client stops ticking the unit the camera rides. */
    private static StallWatch stallWatch = new StallWatch(20, 1200);
    private static float heldYaw;
    private static float heldPitch;
    /** Look camera direction in world terms (not relative to the unit), so it doesn't swing when the unit turns. */
    private static float cameraYaw;
    private static float cameraPitch;
    /** What the camera holds on to between mouse movements: an entity (followed live) or a fixed point. */
    @Nullable
    private static Entity anchorEntity;
    @Nullable
    private static Vec3d anchorPoint;
    /** Camera zoom in look modes: 1, 2, 4 or 8 times. */
    private static int zoom = 1;
    /** Mouse movement gathered per frame, handed to the stick once per tick. */
    private static double pendingMouseX;
    private static double pendingMouseY;
    private static double stickPitch;
    private static double stickRoll;
    private static double throttle;
    /** Free (rate) stick instead of the self-levelling assisted one; kept between sessions. */
    private static boolean freeMode;
    /** Gunner seat: the selected weapon station. */
    private static int gunnerStation;
    /** Stick flight (multi-weapon fighters): selected offensive weapon station. */
    private static int stickStation;
    /** Fighter seeker audio: beep countdown while acquiring and steady loop while locked. */
    private static final int SEEKER_MAX_BEEP_TICKS = 10;
    private static final int SEEKER_MIN_BEEP_TICKS = 2;
    private static float lastSeekerProgress;
    private static int seekerBeepDelay;
    @Nullable
    private static ISound seekerLockTone;
    /** Tracks the last synced dual-mode state so transitions reset camera/throttle and play audio cues. */
    private static boolean lastSecondaryMode;
    private static boolean lastModeSwitching;
    /** Bombsight: where a bomb released this tick would land and how it falls, or null. */
    @Nullable
    private static Vec3d bombImpact;
    @Nullable
    private static BombBallistics.Fall bombFall;
    /** False until LMB is up once, so the click that opened the session (e.g. on "Take control") doesn't fire. */
    private static boolean triggerReleased;

    private RemoteController() {
    }

    static int droneId() {
        return droneId;
    }

    @Nullable
    public static Vec3d getDroneHome() {
        return droneHome;
    }

    /** The unit whose camera we're looking through, once the client tracks it. */
    @Nullable
    public static EntityAircraft getUnit() {
        return unit;
    }

    public static boolean isActive() {
        return unitId >= 0;
    }

    public static boolean canOpenPlanner() {
        return isActive() && !usesController && unit != null && !unit.isParked() && !isMissile();
    }

    /** Flying the unit by hand (stick scheme, dual-mode aircraft in Flight mode, or steering a missile's dive): camera fixed to the nose. */
    public static boolean isStickControl() {
        return control && ((control() == VehicleType.Control.STICK && focus() == null) || isDualModeFlight() || isMissile());
    }

    /** At the controls of a plane that drops bombs or crates (in either mode). */
    public static boolean hasDropBay() {
        VehicleType type = unit == null ? null : unit.getVehicleType();
        return control && type != null && type.hasDropBay();
    }

    /** Looking down through a bomber's bombsight: the plane holds its course, the mouse only moves the camera. */
    public static boolean isBombSight() {
        return hasDropBay() && unit != null && unit.isSecondaryMode() && !unit.isModeSwitching();
    }

    /** Bombsight: where a bomb released now would land, or null outside the sight. */
    @Nullable
    public static Vec3d getBombImpact() {
        return isBombSight() ? bombImpact : null;
    }

    /** Bombsight: how a bomb released now would fall, or null outside the sight. */
    @Nullable
    public static BombBallistics.Fall getBombFall() {
        return isBombSight() ? bombFall : null;
    }

    /** Steering a cruise missile's dive. */
    public static boolean isMissile() {
        return control && unit != null && unit.getVehicleType() != null
                && unit.getVehicleType().getCategory() == VehicleType.Category.MISSILE;
    }

    public static boolean isControl() {
        return control;
    }

    /** At the controls of any dual-mode aircraft (Gunship, Recon UAV, ...). */
    public static boolean isDualMode() {
        VehicleType type = unit == null ? null : unit.getVehicleType();
        return control && type != null && type.hasDualModes();
    }

    /** Flying a dual-mode aircraft manually in primary Flight mode. */
    public static boolean isDualModeFlight() {
        return isDualMode() && unit != null && !unit.isSecondaryMode() && !unit.isModeSwitching();
    }

    /** Switching between primary and secondary modes on any dual-mode aircraft. */
    public static boolean isDualModeSwitching() {
        return isDualMode() && unit != null && unit.isModeSwitching();
    }

    /** At the controls of a Gunship (in either mode or switching between them). */
    public static boolean isGunship() {
        return control && focus() == VehicleType.Focus.GUNNER;
    }

    /** Flying a Gunship manually in Flight mode (no weapons). */
    public static boolean isGunshipFlight() {
        return isGunship() && unit != null && !unit.isSecondaryMode() && !unit.isModeSwitching();
    }

    /** In a gunship's Gunner mode: the autopilot orbits, the camera aims the weapons. */
    public static boolean isGunner() {
        return isGunship() && unit != null && unit.isSecondaryMode() && !unit.isModeSwitching();
    }

    /** In a Recon UAV's Scan mode under Take control: autopilot orbits, gimbal scans and locks targets. */
    public static boolean isUavScan() {
        return control && focus() == VehicleType.Focus.SCAN && unit != null && unit.isSecondaryMode() && !unit.isModeSwitching();
    }

    public static boolean isFreeMode() {
        return freeMode;
    }

    public static double getThrottle() {
        return throttle;
    }

    /** Currently selected offensive weapon station under stick flight (0 for single-weapon planes). */
    public static int getStickStation() {
        return stickStation;
    }

    public static int getZoom() {
        return zoom;
    }

    public static float getCameraYaw() {
        return cameraYaw;
    }

    public static float getCameraPitch() {
        return cameraPitch;
    }

    @Nullable
    private static VehicleType.Control control() {
        VehicleType type = unit == null ? null : unit.getVehicleType();
        return type == null ? null : type.getControl();
    }

    @Nullable
    private static VehicleType.Focus focus() {
        VehicleType type = unit == null ? null : unit.getVehicleType();
        return type == null ? null : type.getFocus();
    }

    /**
     * From the server: a session started ({@code id} >= 0) or ended. Hand-flown drone sessions are driven by
     * {@link PilotController}; the session ID keeps the camera off a previous drone while its metadata catches up.
     */
    public static void onSession(int id, boolean underControl, boolean drone, boolean controller, int slot, Vec3d home) {
        Minecraft minecraft = Minecraft.getMinecraft();
        advanced = slot > 0;
        droneId = drone ? id : -1;
        if (id < 0) {
            droneHome = null;
            stop(minecraft);
            // The server forgot a held Shift while we rode, and vanilla only resends it when the key changes
            if (minecraft.player != null && minecraft.gameSettings.keyBindSneak.isKeyDown()) {
                minecraft.player.connection.sendPacket(new CPacketEntityAction(minecraft.player, CPacketEntityAction.Action.START_SNEAKING));
            }
            return;
        }
        droneHome = home;
        if (advanced && minecraft.player != null) {
            minecraft.player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.remote.slot", slot), true);
        }
        if (drone) {
            stop(minecraft);
            return;
        }
        if (advanced && unit != null && unit.getEntityId() != id) {
            stop(minecraft);
        }
        unitId = id;
        control = underControl;
        usesController = controller;
        activeSlot = slot;
        parkedHintSent = false;
        if (controller) {
            while (DroneKeys.MOTORS.isPressed()) {
                // A press queued before connecting must not launch a parked unit.
            }
        }
        anchorEntity = null;
        anchorPoint = null;
        ClientIntel.resetLock();
        zoom = 1;
        gunnerStation = 0;
        stickStation = 0;
        lastSeekerProgress = 0;
        seekerBeepDelay = 0;
        stopSeekerTone(minecraft);
        triggerReleased = false;
        stickPitch = 0;
        stickRoll = 0;
        throttle = START_THROTTLE;
        UiSounds.play(UiSounds.CONFIRM);
        if (!advanced && minecraft.player != null) {
            minecraft.player.sendStatusMessage(new TextComponentTranslation(underControl ? "message.combat_drones.remote.control_started"
                    : "message.combat_drones.remote.view_started", Tooltips.keyName(DroneKeys.TOGGLE_FPV)), true);
        }
    }

    static TextComponentTranslation parkedLaunchMessage(int slot, String launchKey, String exitKey) {
        return slot > 0
                ? new TextComponentTranslation("message.combat_drones.remote.slot_parked", slot, launchKey)
                : new TextComponentTranslation("message.combat_drones.remote.parked_started", launchKey, exitKey);
    }

    private static void stop(Minecraft minecraft) {
        stopSeekerTone(minecraft);
        lastSeekerProgress = 0;
        if (minecraft.player != null && minecraft.getRenderViewEntity() == unit) {
            minecraft.setRenderViewEntity(minecraft.player);
        }
        if (unitId >= 0) {
            UiSounds.play(UiSounds.LINK_DOWN);
        }
        unitId = -1;
        unit = null;
        control = false;
        activeSlot = 0;
        parkedHintSent = false;
    }

    private static void stopSeekerTone(Minecraft minecraft) {
        if (seekerLockTone != null) {
            minecraft.getSoundHandler().stopSound(seekerLockTone);
            seekerLockTone = null;
        }
    }

    private static void updateSeekerTones(Minecraft minecraft, float progress) {
        if (progress > 0 && lastSeekerProgress <= 0) {
            seekerBeepDelay = 0;
        } else if (progress <= 0 && lastSeekerProgress > 0 && lastSeekerProgress < 1) {
            UiSounds.play(UiSounds.LOCK_LOST);
        }
        lastSeekerProgress = progress;
        if (progress > 0 && progress < 1 && --seekerBeepDelay <= 0) {
            UiSounds.play(UiSounds.STINGER_SEEK, 0.85F + progress * 0.5F);
            seekerBeepDelay = Math.round(SEEKER_MAX_BEEP_TICKS - (SEEKER_MAX_BEEP_TICKS - SEEKER_MIN_BEEP_TICKS) * progress);
        }
        boolean locked = progress >= 1;
        if (locked && (seekerLockTone == null || !minecraft.getSoundHandler().isSoundPlaying(seekerLockTone))) {
            seekerLockTone = new PositionedSoundRecord(new ResourceLocation(CombatDrones.MOD_ID, UiSounds.STINGER_LOCK), SoundCategory.MASTER, 0.65F, 1.0F,
                    true, 0, ISound.AttenuationType.NONE, 0, 0, 0);
            minecraft.getSoundHandler().playSound(seekerLockTone);
        } else if (!locked && seekerLockTone != null) {
            stopSeekerTone(minecraft);
        }
    }

    private static void logStalledView(Minecraft minecraft, @Nullable Entity known) {
        boolean ticking = minecraft.world.loadedEntityList.stream().anyMatch(entity -> entity == unit);
        CombatDrones.logger.warn("Camera unit {} is not ticking on the client at {}: dead={}, current copy={}, in tick list={}, chunk loaded={}, player riding it={}",
                unitId, unit.getPositionVector(), unit.isDead, known == unit, ticking,
                minecraft.world.isBlockLoaded(new BlockPos(unit), false), minecraft.player.getRidingEntity() == unit);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START || (unitId < 0 && droneId < 0)) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        EntityPlayerSP player = minecraft.player;
        if (player == null || minecraft.world == null) {
            advanced = false;
            droneId = -1;
            droneHome = null;
            stop(minecraft);
            return;
        }
        if (unitId < 0) {
            return;
        }
        // The unit only appears once the server has moved us next to it and started tracking it
        Entity entity = minecraft.world.getEntityByID(unitId);
        if (control && unit != null && unit.getVehicleType() != null
                && (unit.isParked() || unit.getVehicleType().getCategory() == VehicleType.Category.PLANE)
                && DroneKeys.MOTORS.isPressed() && minecraft.currentScreen == null) {
            ModNetwork.CHANNEL.sendToServer(new AircraftEnginePacket(unitId));
        }
        if (unit != null && unit == entity && unit.isParked()) {
            if (control && !parkedHintSent) {
                parkedHintSent = true;
                player.sendStatusMessage(parkedLaunchMessage(activeSlot,
                        Tooltips.keyName(DroneKeys.MOTORS), Tooltips.keyName(DroneKeys.TOGGLE_FPV)), true);
            }
            takeMouseMovement();
            DroneKeys.BOMB_SIGHT.isPressed();
            consumeFlareTrigger();
            isTriggerHeld(minecraft);
            return;
        }
        if (entity instanceof EntityAircraft && !entity.isDead && unit != entity) {
            unit = (EntityAircraft) entity;
            stallWatch = new StallWatch(20, 1200);
            minecraft.setRenderViewEntity(unit);
            player.rotationPitch = 0;
            player.prevRotationPitch = 0;
            heldYaw = player.rotationYaw;
            heldPitch = 0;
            cameraYaw = unit.rotationYaw;
            cameraPitch = isBombSight() ? LOOK_DOWN_LIMIT : isGunner() ? GUNNER_START_PITCH : 10;
            lastSecondaryMode = unit.isSecondaryMode();
            lastModeSwitching = unit.isModeSwitching();
            gunnerStation = unit.getSelectedStation();
            if (isDualModeFlight()) {
                throttle = throttleForSpeed(unit);
            }
            if (isMissile()) {
                player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.remote.missile_started",
                        Tooltips.keyName(DroneKeys.TOGGLE_FPV)), true);
            }
        }
        if (unit != null && !minecraft.isGamePaused() && stallWatch.check(unit.ticksExisted)) {
            logStalledView(minecraft, entity);
        }
        if (unit != null && isDualMode()) {
            boolean secondary = unit.isSecondaryMode();
            boolean switching = unit.isModeSwitching();
            if (secondary != lastSecondaryMode) {
                lastSecondaryMode = secondary;
                zoom = 1;
                stickPitch = 0;
                stickRoll = 0;
                pendingMouseX = 0;
                pendingMouseY = 0;
                if (secondary) {
                    cameraYaw = unit.rotationYaw;
                    cameraPitch = hasDropBay() ? LOOK_DOWN_LIMIT : focus() == VehicleType.Focus.GUNNER ? GUNNER_START_PITCH : 10;
                } else {
                    throttle = throttleForSpeed(unit);
                }
                // Subtle relay cue at the midpoint swap behind the blackout
                UiSounds.play(UiSounds.SELECT, secondary ? 0.75F : 1.15F);
            }
            if (lastModeSwitching && !switching) {
                if (!secondary) {
                    throttle = throttleForSpeed(unit);
                }
                UiSounds.play(UiSounds.CONFIRM, 0.9F);
            }
            lastModeSwitching = switching;
        }
        if (unit != null && isUavScan() && unit.ticksExisted % 2 == 0) {
            VehicleType type = unit.getVehicleType();
            if (type != null && type.isSensor()) {
                // Where the camera points and what fits on screen; the server works out what's under the crosshair
                double halfHeight = Math.atan(Math.tan(Math.toRadians(minecraft.gameSettings.fovSetting / 2)) / zoom);
                double halfWidth = Math.atan(Math.tan(halfHeight) * minecraft.displayWidth / Math.max(1, minecraft.displayHeight));
                ModNetwork.CHANNEL.sendToServer(new ReconLookPacket(unitId, cameraYaw, cameraPitch, (float) Math.toDegrees(halfWidth),
                        (float) Math.toDegrees(halfHeight), isTriggerHeld(minecraft)));
            }
        }
        if (unit != null && isDualMode() && !unit.isDisabled() && !unit.isModeSwitching() && DroneKeys.BOMB_SIGHT.isPressed()) {
            ModNetwork.CHANNEL.sendToServer(new AircraftModePacket(unitId, false));
            UiSounds.play(UiSounds.CLICK, unit.isSecondaryMode() ? 0.85F : 1.15F);
        }
        if (unit != null && isDualModeSwitching()) {
            // Mode switch in progress: autopilot flies safely, no stick or weapon input
            takeMouseMovement();
        } else if (unit != null && isBombSight()) {
            updateBombImpact();
            // A/D (or the roll keys) steer the held heading; the packet's roll carries that turn
            double steer = axis(DroneKeys.ROLL_RIGHT.isKeyDown() || minecraft.gameSettings.keyBindRight.isKeyDown(),
                    DroneKeys.ROLL_LEFT.isKeyDown() || minecraft.gameSettings.keyBindLeft.isKeyDown());
            ModNetwork.CHANNEL.sendToServer(new PlaneInputPacket(unitId, 0, steer, throttle, isTriggerHeld(minecraft), freeMode, false, true,
                    0, consumeFlareTrigger()));
        } else if (unit != null && isMissile()) {
            sendMissileSteer(minecraft);
        } else if (unit != null && isStickControl()) {
            sendStick(minecraft);
        } else if (unit != null && isGunner()) {
            sendGunner(minecraft);
        } else if (unit != null && control) {
            // Click-designate flies itself; only boost goes up each tick
            ModNetwork.CHANNEL.sendToServer(new PlaneInputPacket(unitId, 0, 0, 0, false, false, isBoostKeyDown(minecraft), false));
        }
        // Watching (or click-designate): no input packet above carried the press
        if (unit != null && !isMissile() && consumeFlareTrigger()) {
            ModNetwork.CHANNEL.sendToServer(new FlarePacket(unitId));
        }
        updateSeekerTones(minecraft, unit != null && isStickControl() && !isMissile() ? unit.getSeekerProgress() : 0);
    }

    /**
     * Bombsight: where a bomb or crate let go this tick would come down, from the plane's speed and its height over the ground
     * there (found in two passes: the ground under the plane first, then under where that lands).
     */
    private static void updateBombImpact() {
        Vec3d velocity = Vec3d.fromPitchYaw(unit.rotationPitch, unit.rotationYaw).scale(unit.getSyncedSpeed());
        double across = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
        double releaseY = unit.releaseY();
        VehicleType type = unit.getVehicleType();
        boolean crates = type != null && type.getCrateCapacity() > 0;
        double x = unit.posX;
        double z = unit.posZ;
        double groundY = 0;
        for (int pass = 0; pass < 2; pass++) {
            groundY = unit.world.getHeight(new BlockPos(x, 0, z)).getY();
            bombFall = crates ? BombBallistics.parachuteFall(across, velocity.y, releaseY - groundY)
                    : BombBallistics.fall(across, velocity.y, releaseY - groundY);
            x = unit.posX + (across > 1e-6 ? velocity.x / across * bombFall.forward : 0);
            z = unit.posZ + (across > 1e-6 ? velocity.z / across * bombFall.forward : 0);
        }
        bombImpact = new Vec3d(x, groundY, z);
    }

    /**
     * Stick flight: mouse plus arrow keys for pitch/roll (A/D roll too), W/S throttle, LMB held fires. H switches
     * between assisted (the mouse pushes a spring-back stick that sets the attitude, which levels out on release)
     * and free (mouse movement is a rotation rate, the attitude stays where you leave it).
     */
    private static void sendStick(Minecraft minecraft) {
        if (DroneKeys.FLIGHT_MODE.isPressed()) {
            freeMode = !freeMode;
            minecraft.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(ModSounds.DRONE_BEEP, freeMode ? 1.5F : 1.2F));
            minecraft.player.sendStatusMessage(new TextComponentTranslation(freeMode ? "message.combat_drones.remote.mode_free"
                    : "message.combat_drones.remote.mode_assisted"), true);
        }
        VehicleType type = unit.getVehicleType();
        if (type != null && DroneKeys.SWITCH_WEAPON.isPressed()) {
            for (int step = 1; step <= Loadout.STATIONS; step++) {
                int next = (stickStation + step) % Loadout.STATIONS;
                VehicleType.WeaponType weapon = type.getWeapon(next);
                if (weapon != VehicleType.WeaponType.NONE && !weapon.isCountermeasure()) {
                    if (next != stickStation) {
                        stickStation = next;
                        minecraft.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(ModSounds.DRONE_BEEP, 1.3F));
                    }
                    break;
                }
            }
        }
        boolean flare = consumeFlareTrigger();
        double[] mouse = takeMouseMovement();
        double mouseRight = mouse[0] * ClientConfig.planeMouseSensitivity;
        // Mouse forward (view pitch goes down) pushes the nose down, like a flight stick
        double mouseForward = (ClientConfig.invertMousePitch ? mouse[1] : -mouse[1]) * ClientConfig.planeMouseSensitivity;
        if (freeMode) {
            stickRoll = clamp(mouseRight / FREE_MOUSE_FULL_STICK);
            stickPitch = clamp(mouseForward / FREE_MOUSE_FULL_STICK);
        } else {
            stickRoll = clamp(stickRoll * (1 - STICK_SPRING) + mouseRight * MOUSE_STICK_GAIN);
            stickPitch = clamp(stickPitch * (1 - STICK_SPRING) + mouseForward * MOUSE_STICK_GAIN);
        }
        boolean rollRight = DroneKeys.ROLL_RIGHT.isKeyDown() || minecraft.gameSettings.keyBindRight.isKeyDown();
        boolean rollLeft = DroneKeys.ROLL_LEFT.isKeyDown() || minecraft.gameSettings.keyBindLeft.isKeyDown();
        double roll = clamp(stickRoll + axis(rollRight, rollLeft));
        double pitch = clamp(stickPitch + axis(DroneKeys.PITCH_FORWARD.isKeyDown(), DroneKeys.PITCH_BACK.isKeyDown()));
        if (minecraft.gameSettings.keyBindForward.isKeyDown()) {
            throttle = Math.min(1, throttle + THROTTLE_STEP);
        }
        if (minecraft.gameSettings.keyBindBack.isKeyDown()) {
            throttle = Math.max(0, throttle - THROTTLE_STEP);
        }
        boolean trigger = !isDualModeFlight() && isTriggerHeld(minecraft);
        ModNetwork.CHANNEL.sendToServer(new PlaneInputPacket(unitId, pitch, roll, throttle, trigger, freeMode, isBoostKeyDown(minecraft), false,
                stickStation, flare));
    }

    /**
     * Missile dive: the mouse points the nose (up on screen is toward the missile's reference heading), like aiming
     * a camera, but only as fast as the missile can turn. Arrows or W/A/S/D steer at full rate, LMB held boosts (the
     * click itself is swallowed by {@link #onMouse}). Sent as pitch (forward) and roll (right) of the plane input.
     */
    private static void sendMissileSteer(Minecraft minecraft) {
        double[] mouse = takeMouseMovement();
        double right = mouse[0] * ClientConfig.planeMouseSensitivity / FREE_MOUSE_FULL_STICK;
        // Mouse forward (view pitch goes up, i.e. negative) points the nose up the screen
        double forward = (ClientConfig.invertMousePitch ? mouse[1] : -mouse[1]) * ClientConfig.planeMouseSensitivity / FREE_MOUSE_FULL_STICK;
        boolean keysRight = DroneKeys.ROLL_RIGHT.isKeyDown() || minecraft.gameSettings.keyBindRight.isKeyDown();
        boolean keysLeft = DroneKeys.ROLL_LEFT.isKeyDown() || minecraft.gameSettings.keyBindLeft.isKeyDown();
        boolean keysForward = DroneKeys.PITCH_FORWARD.isKeyDown() || minecraft.gameSettings.keyBindForward.isKeyDown();
        boolean keysBack = DroneKeys.PITCH_BACK.isKeyDown() || minecraft.gameSettings.keyBindBack.isKeyDown();
        right = clamp(right + axis(keysRight, keysLeft));
        forward = clamp(forward + axis(keysForward, keysBack));
        boolean boost = isTriggerHeld(minecraft);
        ModNetwork.CHANNEL.sendToServer(new PlaneInputPacket(unitId, forward, right, 0, false, false, boost, false));
    }

    /**
     * Gunner seat: the camera direction is the aim, LMB held fires (the click itself is swallowed by {@link #onMouse}),
     * the switch-weapon key cycles through the stations that carry a weapon.
     */
    private static void sendGunner(Minecraft minecraft) {
        VehicleType type = unit.getVehicleType();
        if (type == null) {
            return;
        }
        if (DroneKeys.SWITCH_WEAPON.isPressed()) {
            for (int step = 1; step <= Loadout.STATIONS; step++) {
                int next = (gunnerStation + step) % Loadout.STATIONS;
                VehicleType.WeaponType weapon = type.getWeapon(next);
                if (weapon != VehicleType.WeaponType.NONE && !weapon.isCountermeasure()) {
                    if (next != gunnerStation) {
                        gunnerStation = next;
                        minecraft.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(ModSounds.DRONE_BEEP, 1.3F));
                    }
                    break;
                }
            }
        }
        boolean trigger = isTriggerHeld(minecraft);
        Vec3d aim = Vec3d.fromPitchYaw(cameraPitch, cameraYaw);
        // While firing, also what the crosshair is on, so the server aims at that point from where the unit really is
        Vec3d target = null;
        if (trigger) {
            Vec3d eye = new Vec3d(unit.posX, unit.posY + unit.getEyeHeight(), unit.posZ);
            RayTraceResult hit = Raytrace.firstResult(unit.world, eye, eye.add(aim.scale(ANCHOR_RANGE)), unit);
            target = hit != null ? hit.hitVec : null;
        }
        ModNetwork.CHANNEL.sendToServer(new GunnerInputPacket(unitId, aim, target, trigger, gunnerStation, consumeFlareTrigger()));
    }

    /** Consumes the countermeasure key presses and requests one burst. */
    private static boolean consumeFlareTrigger() {
        boolean flare = false;
        while (DroneKeys.COUNTERMEASURES.isPressed()) {
            flare = true;
        }
        return flare;
    }

    /** LMB held in the world, ignoring a press that began before the session did or that closed a screen. */
    private static boolean isTriggerHeld(Minecraft minecraft) {
        boolean down = Mouse.isButtonDown(0);
        triggerReleased = minecraft.currentScreen == null && (triggerReleased || !down);
        return down && triggerReleased;
    }

    /** Space (jump) boosts a munition: faster, at several times the fuel burn. */
    private static boolean isBoostKeyDown(Minecraft minecraft) {
        return minecraft.currentScreen == null && minecraft.gameSettings.keyBindJump.isKeyDown();
    }

    /** Level-flight throttle matching the unit's current airspeed (quadratic drag: throttle = (speed / maxSpeed)^2). */
    private static double throttleForSpeed(EntityAircraft unit) {
        VehicleType type = unit.getVehicleType();
        if (type == null || type.getMaxSpeed() <= 0) {
            return START_THROTTLE;
        }
        double fraction = MathHelper.clamp(unit.getSyncedSpeed() / type.getMaxSpeed(), 0.0, 1.0);
        return MathHelper.clamp(fraction * fraction, 0.25, 1.0);
    }

    private static double axis(boolean positive, boolean negative) {
        return positive == negative ? 0 : positive ? 1 : -1;
    }

    private static double clamp(double value) {
        return Math.max(-1, Math.min(1, value));
    }

    /**
     * Per rendered frame (from the camera hook): consume mouse movement. Under stick control it's saved for the next
     * tick's stick input. In look modes the camera turns at once (per tick would look steppy) and then holds on to
     * whatever is under the crosshair: an entity it hits is followed, a block stays put, so the view doesn't drift
     * away from the target while the unit flies on. Pointing at the sky just keeps the direction.
     */
    public static void updateLook(float partialTicks) {
        EntityPlayerSP player = Minecraft.getMinecraft().player;
        if (player == null || unit == null) {
            return;
        }
        float mouseX = player.rotationYaw - heldYaw;
        float mouseY = player.rotationPitch - heldPitch;
        player.rotationYaw = heldYaw;
        player.prevRotationYaw = heldYaw;
        player.rotationPitch = heldPitch;
        player.prevRotationPitch = heldPitch;
        if (isStickControl()) {
            pendingMouseX += mouseX;
            pendingMouseY += mouseY;
            return;
        }
        if (isDualModeSwitching()) {
            return;
        }
        Vec3d eye = new Vec3d(unit.prevPosX + (unit.posX - unit.prevPosX) * partialTicks,
                unit.prevPosY + (unit.posY - unit.prevPosY) * partialTicks + unit.getEyeHeight(),
                unit.prevPosZ + (unit.posZ - unit.prevPosZ) * partialTicks);
        if (mouseX != 0 || mouseY != 0) {
            // Finer aim when zoomed in
            cameraYaw = MathHelper.wrapDegrees(cameraYaw + mouseX / zoom);
            cameraPitch = Math.max(isBombSight() ? SIGHT_UP_LIMIT : LOOK_UP_LIMIT, Math.min(LOOK_DOWN_LIMIT, cameraPitch + mouseY / zoom));
            // The gunner's camera holds a direction, not a target: keeping the aim on a point while orbiting is the skill
            // (and so does the bombsight: it looks where it's pointed while the ground slides past)
            if (!isGunner() && !isBombSight()) {
                reanchor(eye);
            }
            return;
        }
        if (isGunner() || isBombSight()) {
            return;
        }
        if (anchorEntity != null && (anchorEntity.isDead || anchorEntity.world != unit.world)) {
            anchorEntity = null;
        }
        Vec3d target = anchorEntity != null
                ? new Vec3d(anchorEntity.lastTickPosX + (anchorEntity.posX - anchorEntity.lastTickPosX) * partialTicks,
                        anchorEntity.lastTickPosY + (anchorEntity.posY - anchorEntity.lastTickPosY) * partialTicks + anchorEntity.height / 2,
                        anchorEntity.lastTickPosZ + (anchorEntity.posZ - anchorEntity.lastTickPosZ) * partialTicks)
                : anchorPoint;
        if (target == null) {
            return;
        }
        Vec3d toTarget = target.subtract(eye);
        double horizontal = Math.sqrt(toTarget.x * toTarget.x + toTarget.z * toTarget.z);
        float pitch = (float) -Math.toDegrees(Math.atan2(toTarget.y, horizontal));
        if (pitch < LOOK_UP_LIMIT) {
            // The target has gone above what the belly gimbal can tilt to: let go of it
            anchorEntity = null;
            anchorPoint = null;
            return;
        }
        cameraYaw = (float) Math.toDegrees(Math.atan2(-toTarget.x, toTarget.z));
        cameraPitch = Math.min(LOOK_DOWN_LIMIT, pitch);
    }

    /**
     * Picks what's under the crosshair to hold on to: an entity (not for a recon camera), else the block it hits, else
     * (aiming below the horizon at terrain this client hasn't loaded) the point where the line meets the ground level
     * under the unit, else nothing (the sky).
     */
    private static void reanchor(Vec3d eye) {
        Vec3d direction = Vec3d.fromPitchYaw(cameraPitch, cameraYaw);
        Vec3d end = eye.add(direction.scale(ANCHOR_RANGE));
        // A recon camera holds the ground, never a person: keeping a target in view is the pilot's job
        VehicleType type = unit.getVehicleType();
        RayTraceResult hit = type != null && type.isSensor()
                ? Raytrace.blocks(unit.world, eye, end) : Raytrace.firstResult(unit.world, eye, end, unit);
        anchorEntity = hit != null ? hit.entityHit : null;
        anchorPoint = hit != null ? (hit.entityHit == null ? hit.hitVec : null) : groundPoint(eye, direction);
    }

    /**
     * Where the line from {@code eye} meets the ground height under the unit (its own chunk is always loaded), or null
     * when it never comes down that far.
     */
    @Nullable
    private static Vec3d groundPoint(Vec3d eye, Vec3d direction) {
        double groundY = unit.world.getHeight(new BlockPos(unit)).getY();
        if (direction.y > -1e-3 || eye.y <= groundY) {
            return null;
        }
        double distance = (eye.y - groundY) / -direction.y;
        return distance > GROUND_FALLBACK_RANGE ? null : eye.add(direction.scale(distance));
    }

    /** Mouse movement since the last call, in degrees (x right, y down), for the stick. */
    static double[] takeMouseMovement() {
        double[] movement = {pendingMouseX, pendingMouseY};
        pendingMouseX = 0;
        pendingMouseY = 0;
        return movement;
    }

    /** W/A/S/D and jump/sneak belong to the unit, not the body (sneaking would also dismount it). */
    @SubscribeEvent
    public static void onInputUpdate(InputUpdateEvent event) {
        if (unitId < 0) {
            return;
        }
        MovementInput movement = event.getMovementInput();
        movement.moveForward = 0;
        movement.moveStrafe = 0;
        movement.forwardKeyDown = false;
        movement.backKeyDown = false;
        movement.leftKeyDown = false;
        movement.rightKeyDown = false;
        movement.jump = false;
        movement.sneak = false;
    }

    /**
     * Anyone riding a ramp unit is a remote pilot: invisible, but vanilla would still draw their armour and held
     * item floating on the plane, for every viewer.
     */
    @SubscribeEvent
    public static void onRenderPlayer(RenderPlayerEvent.Pre event) {
        Entity vehicle = event.getEntityPlayer().getRidingEntity();
        if (vehicle instanceof EntityAircraft || vehicle instanceof EntityHandFlownDrone) {
            event.setCanceled(true);
        }
    }

    /** Clicks would act on whatever the camera looks at; the session uses them itself. */
    @SubscribeEvent
    public static void onMouse(MouseEvent event) {
        // Releases pass through, or the button stays held after the session
        if (unitId >= 0 && Minecraft.getMinecraft().currentScreen == null
                && (event.getButton() != -1 && event.isButtonstate() || event.getDwheel() != 0)) {
            event.setCanceled(true);
            // Wheel zooms the look camera (stick flight and mode transitions keep the plain view)
            if (event.getDwheel() != 0 && !isStickControl() && !isDualModeSwitching()) {
                int zoomed = event.getDwheel() > 0 ? Math.min(MAX_ZOOM, zoom * 2) : Math.max(1, zoom / 2);
                if (zoomed != zoom) {
                    UiSounds.play(UiSounds.CLICK, zoomed > zoom ? 1.2F : 0.9F);
                }
                zoom = zoomed;
            }
            // Click-designate: strike whatever the camera is looking at; the server traces it from the unit
            if (event.getButton() == 0 && event.isButtonstate() && control && unit != null
                    && !unit.isParked() && control() == VehicleType.Control.DESIGNATE) {
                Vec3d direction = Vec3d.fromPitchYaw(cameraPitch, cameraYaw);
                ModNetwork.CHANNEL.sendToServer(new DesignatePacket(unitId, direction));
            }
        }
    }

    /**
     * Esc leaves the session instead of pausing. Checked on the key itself rather than on the pause screen opening,
     * which also happens when the window loses focus.
     */
    @SubscribeEvent
    public static void onKey(InputEvent.KeyInputEvent event) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (advanced && minecraft.currentScreen == null && Keyboard.getEventKeyState()) {
            int key = Keyboard.getEventKey();
            int slot = key >= Keyboard.KEY_1 && key <= Keyboard.KEY_0 ? key - Keyboard.KEY_1 + 1 : 0;
            // Forge fires this event after queuing presses and before vanilla processes the hotbar.
            for (int i = 0; i < minecraft.gameSettings.keyBindsHotbar.length; i++) {
                while (minecraft.gameSettings.keyBindsHotbar[i].isPressed()) {
                    if (slot == 0) {
                        slot = i + 1;
                    }
                }
            }
            if (slot != 0 && !Keyboard.isRepeatEvent()) {
                ModNetwork.CHANNEL.sendToServer(new SwitchSlotPacket(slot));
            }
        }
        if (minecraft.currentScreen == null && canOpenPlanner() && DroneKeys.OPEN_PLANNER.isPressed()) {
            ModNetwork.CHANNEL.sendToServer(new PlannerRequestPacket(true));
        }
        if ((unitId >= 0 || advanced) && Keyboard.getEventKey() == Keyboard.KEY_ESCAPE && Keyboard.getEventKeyState()
                && minecraft.currentScreen instanceof GuiIngameMenu) {
            minecraft.displayGuiScreen(null);
            ModNetwork.CHANNEL.sendToServer(new TogglePilotPacket());
        }
    }
}
