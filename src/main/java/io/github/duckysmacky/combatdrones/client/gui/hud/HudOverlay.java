package io.github.duckysmacky.combatdrones.client.gui.hud;

import io.github.duckysmacky.combatdrones.common.config.ClientConfig;

import io.github.duckysmacky.combatdrones.client.cache.ClientIntel;
import io.github.duckysmacky.combatdrones.client.input.DroneKeys;
import io.github.duckysmacky.combatdrones.client.input.LauncherController;
import io.github.duckysmacky.combatdrones.client.render.overlay.Tooltips;
import io.github.duckysmacky.combatdrones.client.input.PilotController;
import io.github.duckysmacky.combatdrones.client.input.RemoteController;
import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.client.gui.hud.EmpGunSight;
import io.github.duckysmacky.combatdrones.client.gui.hud.Feed;
import io.github.duckysmacky.combatdrones.client.gui.hud.FpvFeed;
import io.github.duckysmacky.combatdrones.client.gui.hud.MissileFeed;
import io.github.duckysmacky.combatdrones.client.gui.hud.StingerScope;
import io.github.duckysmacky.combatdrones.client.gui.hud.TorchGauge;
import io.github.duckysmacky.combatdrones.client.gui.hud.Ui;
import io.github.duckysmacky.combatdrones.client.gui.hud.UiSounds;
import io.github.duckysmacky.combatdrones.client.gui.hud.AircraftFeed;
import io.github.duckysmacky.combatdrones.client.gui.hud.Widgets;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityCruiseMissile;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityHandFlownDrone;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.github.duckysmacky.combatdrones.common.entity.base.VehicleState;
import io.github.duckysmacky.combatdrones.common.item.ItemEmpGun;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent.ElementType;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The on-screen display of whatever the player is flying or watching. Each vehicle has its own camera feed
 * ({@link Feed}): this class picks it and hands over to the feed's drawing class in {@code client.hud}; all of them
 * share one style ({@link Ui}) and are laid out in a box around the screen centre, so they read the same at any
 * GUI scale.
 */
@Mod.EventBusSubscriber(modid = CombatDrones.MOD_ID, value = Side.CLIENT)
public final class HudOverlay {
    /** Vanilla HUD parts that make no sense on a camera feed. Health and chat stay. */
    private static final Set<ElementType> HIDDEN_WHILE_FLYING = EnumSet.of(ElementType.HOTBAR, ElementType.CROSSHAIRS, ElementType.FOOD,
            ElementType.EXPERIENCE, ElementType.ARMOR, ElementType.AIR, ElementType.JUMPBAR);
    /** How long the INBOUND banner stays up (ms). */
    private static final long STRIKE_ALERT_MILLIS = 6000;
    private static long strikeAlertUntil;
    /** Ticks between the going-down alarm's plays (it lasts 0.44 s) and the EMP tone's. */
    private static final int GOING_DOWN_ALARM_TICKS = 9;
    private static final int EMP_ALARM_TICKS = 12;
    private static int alarmDelay;
    /** How far a launcher has to be raised ({@code LauncherController.scopeAmount}) before its sight replaces the crosshair. */
    private static final float SCOPE_SHOWN = 0.5F;
    /** What the current feed is looking through, and when it came up (for the flight timer and the link-up static). */
    private static Entity session;
    private static long sessionStart;

    private HudOverlay() {
    }

    /** A cruise missile started diving nearby: show the INBOUND banner for a few seconds. */
    public static void showStrikeAlert() {
        strikeAlertUntil = Minecraft.getSystemTime() + STRIKE_ALERT_MILLIS;
    }

    /** The feed the player is looking through right now, or null on foot. */
    @Nullable
    public static Feed currentFeed() {
        EntityAircraft unit = RemoteController.getUnit();
        if (unit != null) {
            VehicleType type = unit.getVehicleType();
            return type == null ? null : Feed.of(type, unit.isSecondaryMode());
        }
        EntityHandFlownDrone drone = PilotController.getPilotedDrone();
        return drone == null || drone.getVehicleType() == null ? null : Feed.of(drone.getVehicleType());
    }

    /** Milliseconds since the current feed came up (0 on foot). */
    public static long sessionMillis() {
        Entity now = RemoteController.getUnit() != null ? RemoteController.getUnit() : PilotController.getPilotedDrone();
        if (now != session) {
            session = now;
            sessionStart = Minecraft.getSystemTime();
        }
        return now == null ? 0 : Minecraft.getSystemTime() - sessionStart;
    }

    @SubscribeEvent
    public static void onRenderPre(RenderGameOverlayEvent.Pre event) {
        if ((PilotController.getPilotedDrone() != null || RemoteController.getUnit() != null) && HIDDEN_WHILE_FLYING.contains(event.getType())) {
            event.setCanceled(true);
        }
        // Through the Stinger's scope: its reticle is the crosshair
        if (event.getType() == ElementType.CROSSHAIRS && LauncherController.scopeAmount(event.getPartialTicks()) > SCOPE_SHOWN) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderPost(RenderGameOverlayEvent.Post event) {
        if (event.getType() != ElementType.ALL) {
            return;
        }
        ScaledResolution resolution = event.getResolution();
        long flown = sessionMillis();
        Feed feed = currentFeed();
        EntityAircraft unit = RemoteController.getUnit();
        EntityHandFlownDrone drone = PilotController.getPilotedDrone();
        if (feed != null && unit != null) {
            Widgets.hitFlash(resolution, unit.hitFlashTicks);
            if (unit instanceof EntityCruiseMissile) {
                MissileFeed.draw(resolution, (EntityCruiseMissile) unit);
            } else {
                AircraftFeed.draw(resolution, unit, unit.getVehicleType(), feed, event.getPartialTicks());
                if (unit.isParked() || unit.getVehicleType().getCategory() == VehicleType.Category.PLANE) {
                    drawEngine(resolution, unit);
                }
            }
        } else if (feed != null && drone != null) {
            Widgets.hitFlash(resolution, drone.hitFlashTicks);
            FpvFeed.draw(resolution, drone, drone.getVehicleType(), feed, flown, event.getPartialTicks());
        }
        if (feed == null) {
            boolean raised = LauncherController.scopeAmount(event.getPartialTicks()) > SCOPE_SHOWN;
            Item launcher = LauncherController.held().getItem();
            if (launcher instanceof ItemEmpGun) {
                EmpGunSight.draw(resolution, event.getPartialTicks(), raised);
            } else if (raised) {
                StingerScope.draw(resolution, event.getPartialTicks());
            } else {
                StingerScope.drawHip(resolution, event.getPartialTicks());
            }
            TorchGauge.draw(resolution);
        }
        int top = 4;
        VehicleState state = viewedState();
        List<ClientIntel.Warning> warnings = ClientIntel.getWarnings();
        boolean strike = Minecraft.getSystemTime() < strikeAlertUntil;
        boolean instruments = FlightDisplay.supports(feed);
        int alerts = Math.min(warnings.size(), ClientConfig.maxLockWarnings) + (strike ? 1 : 0)
                + (state == VehicleState.FLYING ? 0 : 1) + (ClientIntel.getScannedMillisLeft() > 0 ? 1 : 0);
        if (instruments && alerts > 0) {
            float scale = FlightDisplay.alertScale(resolution.getScaledWidth(), resolution.getScaledHeight(), alerts);
            GlStateManager.pushMatrix();
            GlStateManager.translate(resolution.getScaledWidth() / 2 * (1 - scale), 0, 0);
            GlStateManager.scale(scale, scale, 1);
        }
        if (state != VehicleState.FLYING) {
            drawDownedAlert(resolution, top, state);
            top += 38;
        }
        if (strike) {
            drawStrikeAlert(resolution, instruments ? top : 4);
            top += 38;
        }
        int shown = 0;
        for (ClientIntel.Warning warning : warnings) {
            if (shown++ >= ClientConfig.maxLockWarnings) {
                break;
            }
            drawLockAlert(resolution, top, warning);
            top += 38;
        }
        drawScannedAlert(resolution, top);
        if (instruments && alerts > 0) {
            GlStateManager.popMatrix();
        }
    }

    private static void drawEngine(ScaledResolution resolution, EntityAircraft unit) {
        boolean running = unit.isEngineRunning();
        String key = running ? "hud.combat_drones.engine.on" : "hud.combat_drones.engine.off";
        String text = I18n.format(key);
        if (unit.isParked()) {
            text = I18n.format("hud.combat_drones.engine.parked", Tooltips.keyName(DroneKeys.MOTORS));
        } else if (RemoteController.isControl() && !unit.isDisabled()) {
            text = I18n.format("hud.combat_drones.engine.toggle", text, Tooltips.keyName(DroneKeys.MOTORS));
        }
        Ui.textCentered(text, resolution.getScaledWidth() / 2, resolution.getScaledHeight() / 2 + 88, running ? Ui.OK : Ui.WARN);
    }

    /**
     * A Recon UAV or Recon Drone is after this player: a blinking LOCK-ON WARNING with a filling bar while a lock-on builds, then a
     * steady TRACKED banner with the time left while it holds. The same for a Stinger, SAM or fighter after one of the
     * player's aircraft, with the aircraft named and a MISSILE LOCK banner.
     */
    private static void drawLockAlert(ScaledResolution resolution, int top, ClientIntel.Warning warning) {
        float building = warning.getProgress();
        boolean bright = Ui.blink(building > 0 ? 4 : 1);
        String title;
        String sub;
        if (warning.isMissile()) {
            String vehicle = warning.vehicleType.isEmpty() ? I18n.format("hud.combat_drones.aircraft")
                    : I18n.format("item.combat_drones." + warning.vehicleType + ".name");
            title = I18n.format(building > 0 ? "hud.combat_drones.lock_warning.vehicle" : "hud.combat_drones.missile_lock.vehicle",
                    vehicle.toUpperCase(Locale.ROOT));
            sub = I18n.format(building > 0 ? "hud.combat_drones.missile_warning.sub" : "hud.combat_drones.missile_lock.sub");
        } else {
            String drone = warning.isReconDrone() ? ".recon_drone" : "";
            title = I18n.format(building > 0 ? "hud.combat_drones.lock_warning" : "hud.combat_drones.lock_tracked" + drone);
            sub = building > 0 ? I18n.format("hud.combat_drones.lock_warning.sub" + drone)
                    : I18n.format("hud.combat_drones.lock_tracked.sub", Widgets.clock(warning.getLockedMillisLeft()));
        }
        drawAlert(resolution, top, title, sub, bright, building);
    }

    /** A Pilot Detector found this player's stand-in body: a steady banner with the time its dot has left. */
    private static void drawScannedAlert(ScaledResolution resolution, int top) {
        long scannedMillis = ClientIntel.getScannedMillisLeft();
        if (scannedMillis > 0) {
            drawAlert(resolution, top, I18n.format("hud.combat_drones.detector_scanned"),
                    I18n.format("hud.combat_drones.detector_scanned.sub", Widgets.clock(scannedMillis)), Ui.blink(1), 0);
        }
    }

    /** A red warning banner at {@code top}, with a filling bar under it while {@code progress} is above 0. */
    private static void drawAlert(ScaledResolution resolution, int top, String title, String sub, boolean bright, float progress) {
        int centerX = resolution.getScaledWidth() / 2;
        int halfWidth = Math.max(Ui.width(title), Ui.width(sub) / 2) + 14;
        Ui.rect(centerX - halfWidth, top, centerX + halfWidth, top + 34, bright ? 0xF08A1F20 : 0xF05E1418);
        Ui.frame(centerX - halfWidth, top, halfWidth * 2, 34);
        Ui.textScaled(title, centerX, top + 5, 2, bright ? Ui.TEXT : 0xFFEE7A5E);
        Ui.textCentered(sub, centerX, top + 23, Ui.TEXT);
        if (progress > 0) {
            Ui.bar(centerX - halfWidth + 3, top + 31, halfWidth * 2 - 6, 2, progress, Ui.WARN);
        }
    }

    /** What the vehicle the player flies or watches is up to (flying while on foot). */
    private static VehicleState viewedState() {
        EntityAircraft unit = RemoteController.getUnit();
        if (unit != null) {
            return unit.getState();
        }
        EntityHandFlownDrone drone = PilotController.getPilotedDrone();
        return drone != null ? drone.getState() : VehicleState.FLYING;
    }

    /** While the vehicle is going down: the alarm, back to back; while an EMP holds it: the refused-action tone, steadily. */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || Minecraft.getMinecraft().isGamePaused()) {
            return;
        }
        Feed feed = currentFeed();
        if (FlightDisplay.supports(feed)) {
            FlightDisplay.update(RemoteController.getUnit(), feed);
        }
        VehicleState state = viewedState();
        if (state == VehicleState.FLYING) {
            alarmDelay = 0;
        } else if (--alarmDelay <= 0) {
            boolean down = state == VehicleState.SHOT_DOWN;
            UiSounds.play(down ? UiSounds.GOING_DOWN : UiSounds.DENY, down ? 1.0F : 0.8F);
            alarmDelay = down ? GOING_DOWN_ALARM_TICKS : EMP_ALARM_TICKS;
        }
    }

    /** Shot down or EMP-disabled: a blinking banner telling the pilot they've lost control. */
    private static void drawDownedAlert(ScaledResolution resolution, int top, VehicleState state) {
        int centerX = resolution.getScaledWidth() / 2;
        boolean down = state == VehicleState.SHOT_DOWN;
        boolean bright = Ui.blink(down ? 4 : 2);
        String title = I18n.format(down ? "hud.combat_drones.shot_down" : "hud.combat_drones.emped");
        String sub = I18n.format(down ? "hud.combat_drones.shot_down.sub" : "hud.combat_drones.emped.sub");
        int halfWidth = Math.max(Ui.width(title), Ui.width(sub) / 2) + 14;
        int dim = down ? 0xF05E1418 : 0xF0143A5E;
        int lit = down ? 0xF08A1F20 : 0xF01F5A8A;
        Ui.rect(centerX - halfWidth, top, centerX + halfWidth, top + 34, bright ? lit : dim);
        Ui.frame(centerX - halfWidth, top, halfWidth * 2, 34);
        Ui.textScaled(title, centerX, top + 5, 2, bright ? Ui.TEXT : down ? 0xFFEE7A5E : 0xFF7AC8EE);
        Ui.textCentered(sub, centerX, top + 23, Ui.TEXT);
    }

    /** Blinking red banner at the top of the screen, double size: a cruise missile is diving on this area. */
    private static void drawStrikeAlert(ScaledResolution resolution, int top) {
        int centerX = resolution.getScaledWidth() / 2;
        boolean bright = Ui.blink(2);
        String title = I18n.format("hud.combat_drones.strike_alert");
        int halfWidth = Ui.width(title) + 14;
        Ui.rect(centerX - halfWidth, top, centerX + halfWidth, top + 34, bright ? 0xF08A1F20 : 0xF05E1418);
        Ui.frame(centerX - halfWidth, top, halfWidth * 2, 34);
        Ui.textScaled(title, centerX, top + 5, 2, bright ? Ui.TEXT : 0xFFEE7A5E);
        Ui.textCentered(I18n.format("hud.combat_drones.strike_alert.sub"), centerX, top + 23, Ui.TEXT);
    }
}
