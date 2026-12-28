package io.github.duckysmacky.combatdrones.client.gui.hud;

import io.github.duckysmacky.combatdrones.client.input.DroneKeys;
import io.github.duckysmacky.combatdrones.client.input.RemoteController;
import io.github.duckysmacky.combatdrones.client.render.overlay.Tooltips;
import io.github.duckysmacky.combatdrones.common.config.ModConfig;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.github.duckysmacky.combatdrones.common.item.ItemVehicle;
import io.github.duckysmacky.combatdrones.common.physics.BombBallistics;
import io.github.duckysmacky.combatdrones.common.physics.HandFlownFlight;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.data.Loadout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

import javax.vecmath.Quat4d;
import java.util.Locale;

/**
 * Ramp units seen through their camera (remote view or Take control), one look per kind of feed: the planes' green
 * head-up display, the gunship's gunner sight, the recon surveillance picture, the light munition's seeker and the
 * heavy one's bare nose camera.
 */
public final class AircraftFeed {
    /** Pitch of the weapon list: a text line plus room for the reload bar under it. */
    private static final int WEAPON_LINE = 14;

    private AircraftFeed() {
    }

    public static void draw(ScaledResolution resolution, EntityAircraft unit, VehicleType type, Feed feed, float partialTicks) {
        int centerX = resolution.getScaledWidth() / 2;
        int centerY = resolution.getScaledHeight() / 2;
        int left = centerX - Widgets.HALF_WIDTH;
        int right = centerX + Widgets.HALF_WIDTH;
        int top = centerY - Widgets.HALF_HEIGHT;
        int bottom = centerY + Widgets.HALF_HEIGHT;

        if (RemoteController.isDualModeSwitching()) {
            switching(unit, type, centerX, centerY, partialTicks);
            return;
        }

        double speed = unit.getSyncedSpeed() * 20;
        double altitude = Widgets.altitudeAboveGround(unit);
        double heading = MathHelper.positiveModulo(unit.rotationYaw + 180, 360);
        double fuel = unit.getFuelFraction();
        float health = unit.getHealthFraction();
        int fuelColor = fuel < Widgets.LOW ? Ui.DANGER : Ui.TEXT;
        int healthColor = health < 0.5F ? Ui.DANGER : Ui.TEXT;
        String fuelText = I18n.format("hud.combat_drones.percent", Ui.percent(fuel));
        String healthText = I18n.format("hud.combat_drones.percent", Ui.percent(health));
        String mode = I18n.format("hud.combat_drones.mode." + (!RemoteController.isControl() ? "view" : RemoteController.isGunner() ? "gunner"
                : !RemoteController.isStickControl() ? "designate" : RemoteController.isFreeMode() ? "free" : "assisted"));
        // The camera's own attitude: the airframe's under stick control, the stabilised gimbal's otherwise
        double pitch;
        double roll;
        if (RemoteController.isStickControl()) {
            double[] euler = HandFlownFlight.toEuler(unit.renderOrientation(partialTicks));
            pitch = euler[1];
            roll = euler[2];
        } else {
            pitch = RemoteController.getCameraPitch();
            roll = 0;
        }
        int warningY = centerY + 40;

        switch (feed) {
            case GUNSHIP_FLIGHT:
                gunshipFlight(resolution, centerX, centerY, left, right, top, bottom, heading, altitude, speed, fuelText, fuelColor,
                        healthText, healthColor, pitch, roll);
                break;
            case GUNNER:
                gunner(unit, type, partialTicks, centerX, centerY, left, right, top, bottom, mode, heading, altitude, speed, fuelText, fuelColor, healthText, healthColor);
                break;
            case BOMBSIGHT:
                bombsight(resolution, unit, type, centerX, centerY, left, right, top, bottom, heading, altitude, speed, fuelText, fuelColor,
                        healthText, healthColor);
                break;
            case RECON:
                recon(unit, type, centerX, centerY, left, right, top, bottom, heading, altitude, speed, fuelText, fuelColor, healthText, healthColor);
                break;
            case SEEKER:
                seeker(unit, centerX, centerY, left, right, top, bottom, mode, heading, altitude, speed, fuelText, fuelColor, healthText, healthColor);
                break;
            case NOSECAM:
                nosecam(unit, centerX, centerY, left, right, top, bottom, mode, heading, altitude, speed, fuel, fuelText, fuelColor, healthText, healthColor);
                break;
            case FIGHTER:
                fighter(resolution, unit, type, centerX, centerY, left, right, top, bottom, mode, heading, altitude, speed, fuelText, fuelColor,
                        healthText, healthColor, pitch, roll);
                break;
            default:
                flight(resolution, unit, type, centerX, centerY, left, right, top, bottom, mode, heading, altitude, speed, fuelText, fuelColor,
                        healthText, healthColor, pitch, roll);
                break;
        }

        boolean uavFlight = feed == Feed.FLIGHT && type.getControlScheme() == VehicleType.ControlScheme.GIMBAL_OBSERVE && RemoteController.isControl();
        if (uavFlight || (feed == Feed.BOMBER && RemoteController.hasDropBay())) {
            String hint = uavFlight ? "hud.combat_drones.uav.scan_hint"
                    : type.getCrateCapacity() > 0 ? "hud.combat_drones.cargo.sight_hint" : "hud.combat_drones.bomb.sight_hint";
            Ui.textCentered(I18n.format(hint, GameSettings.getKeyDisplayString(DroneKeys.BOMB_SIGHT.getKeyCode())),
                    centerX, bottom + 16 + Ui.LINE, Ui.alpha(Ui.HUD_GREEN, 0.7F));
        }
        if (feed != Feed.GUNSHIP_FLIGHT) {
            Widgets.lock(centerX, centerY);
        }
        if (fuel <= 0) {
            Ui.textCentered(I18n.format("hud.combat_drones.warning.fuel_empty"), centerX, warningY, Ui.DANGER);
        } else if (fuel < Widgets.LOW) {
            Widgets.warning("hud.combat_drones.warning.low_fuel", centerX, warningY);
        }
    }

    /** Lines down the top-left corner that only show while they apply. */
    private static void states(EntityAircraft unit, int x, int y, int color) {
        if (unit.isStrikingDesignated()) {
            Ui.text(I18n.format("hud.combat_drones.striking"), x, y, Ui.blink(2) ? Ui.DANGER : Ui.alpha(Ui.DANGER, 0.5F));
            y += Ui.LINE;
        }
        if (unit.isBoosting()) {
            VehicleType type = unit.getVehicleType();
            String boostKey = type != null && type.hasAfterburner() ? "hud.combat_drones.afterburner" : "hud.combat_drones.boost";
            Ui.text(I18n.format(boostKey), x, y, Ui.WARN);
            y += Ui.LINE;
        }
        if (unit.isDispensingFlares()) {
            Ui.text(I18n.format("hud.combat_drones.flares_active"), x, y, Ui.blink(3) ? Ui.WARN : Ui.alpha(Ui.WARN, 0.55F));
            y += Ui.LINE;
        }
        if (RemoteController.getZoom() > 1) {
            Ui.text(I18n.format("hud.combat_drones.zoom", RemoteController.getZoom()), x, y, color);
        }
    }

    private static OsdFont.Icon weaponIcon(VehicleType.WeaponType weapon) {
        switch (weapon) {
            case ROCKET_POD:
            case AIR_MISSILE:
                return OsdFont.Icon.ROCKET;
            case GUN_MOUNT:
                return OsdFont.Icon.BULLET;
            case BOMB_BAY:
                return OsdFont.Icon.BOMB;
            case CARGO_BAY:
                return OsdFont.Icon.CRATE;
            case FLARE_POD:
                return OsdFont.Icon.WARNING;
            default:
                return OsdFont.Icon.SHELL;
        }
    }

    /** Weapon stations stacked up from {@code bottomY}, right-aligned: icon, rounds left, a reload bar underneath. */
    private static void weapons(EntityAircraft unit, VehicleType type, int right, int bottomY, int selected, int idleColor) {
        Loadout loadout = unit.getLoadout();
        int armed = 0;
        for (int station = 0; station < Loadout.STATIONS; station++) {
            VehicleType.WeaponType weapon = type.getWeapon(station);
            if (weapon != VehicleType.WeaponType.NONE && !weapon.isCountermeasure()) {
                armed++;
            }
        }
        int line = 0;
        for (int station = 0; station < Loadout.STATIONS; station++) {
            VehicleType.WeaponType weapon = type.getWeapon(station);
            if (weapon == VehicleType.WeaponType.NONE || weapon.isCountermeasure()) {
                continue;
            }
            String ammo = I18n.format("hud.combat_drones.ammo." + ItemVehicle.ammoKey(type, station, loadout), loadout.getAmmo(station),
                    loadout.capacity(type, station));
            int y = bottomY - (armed - 1 - line++) * WEAPON_LINE;
            int color = loadout.getAmmo(station) <= 0 && weapon != VehicleType.WeaponType.CARGO_BAY ? Ui.DANGER : station == selected ? Ui.WARN : idleColor;
            if (station == selected && type.getControlScheme() == VehicleType.ControlScheme.GUNNER) {
                int start = right - Ui.width(ammo) - 16;
                Ui.rect(start, y - 2, right + 3, y + 9, Ui.SHADE);
                Ui.rect(start, y - 2, start + 2, y + 9, Ui.WARN);
            }
            Ui.labelledRight(weaponIcon(weapon), ammo, right, y, color);
            Widgets.reload(unit, station, right - Ui.width(ammo), y + 9, Ui.width(ammo));
        }
    }

    /** Countermeasure flare counter and cooldown bar, for any plane feed whose type carries flares. */
    private static void drawFlares(EntityAircraft unit, VehicleType type, int right, int y, int baseColor) {
        int flareStation = type.stationOf(VehicleType.WeaponType.FLARE_POD);
        if (flareStation < 0) {
            return;
        }
        Loadout loadout = unit.getLoadout();
        int flares = loadout.getAmmo(flareStation);
        int maxFlares = loadout.capacity(type, flareStation);
        String flareText = I18n.format("hud.combat_drones.weapon.flares", flares, maxFlares, Tooltips.keyName(DroneKeys.COUNTERMEASURES));
        int flareColor = flares <= 0 ? Ui.DANGER : unit.isDispensingFlares() ? Ui.WARN : baseColor;
        Ui.labelledRight(OsdFont.Icon.WARNING, flareText, right, y, flareColor);
        Widgets.reload(unit, flareStation, right - Ui.width(flareText), y + 9, Ui.width(flareText));
    }

    private static String flightMode() {
        String mode = !RemoteController.isControl() ? "view" : RemoteController.isFreeMode() ? "flight_free" : "flight_assist";
        return I18n.format("hud.combat_drones.mode." + mode);
    }

    /** Green head-up display over a clear picture. */
    private static void flight(ScaledResolution resolution, EntityAircraft unit, VehicleType type, int centerX, int centerY, int left, int right,
                               int top, int bottom, String mode, double heading, double altitude, double speed, String fuelText, int fuelColor,
                               String healthText, int healthColor, double pitch, double roll) {
        int green = Ui.HUD_GREEN;
        Widgets.tape(centerX, top - 12, heading, green);
        Ui.text(type.hasDropBay() ? flightMode() : mode, left, top, green);
        states(unit, left, top + Ui.LINE, green);
        Ui.labelledRight(OsdFont.Icon.FUEL, fuelText, right, top, fuelColor == Ui.TEXT ? green : fuelColor);
        Widgets.marks(right, top + Ui.LINE);
        Widgets.speedLadder(left, centerY, speed, green);
        if (altitude >= 0) {
            Widgets.ladder(right, centerY, altitude, Widgets.ALTITUDE_PIXELS, Widgets.ALTITUDE_TICK, false, green);
        }
        weapons(unit, type, right, bottom - 10, -1, type.hasDropBay() ? Ui.DIM : Ui.WARN);
        if (type.hasDropBay()) {
            Ui.textRight(I18n.format("hud.combat_drones.weapons_safe"), right, bottom + 16, Ui.DIM);
        } else {
            drawFlares(unit, type, right, bottom + 16, Ui.alpha(green, 0.9F));
        }
        if (RemoteController.isStickControl()) {
            Ui.labelled(OsdFont.Icon.THROTTLE, I18n.format("hud.combat_drones.percent", Ui.percent(RemoteController.getThrottle())), left, bottom + 16, green);
        }
        Ui.labelled(OsdFont.Icon.HEALTH, healthText, left, bottom + 16 + Ui.LINE, healthColor == Ui.TEXT ? green : healthColor);

        Widgets.horizon(resolution, centerX, centerY, pitch, roll, green, true);
        flightPath(centerX, centerY, green);
    }

    private static void flightPath(int centerX, int centerY, int color) {
        // Flight path marker: a circle with wings and a fin
        BufferBuilder buffer = Ui.beginLines(2.0F);
        Ui.circle(buffer, centerX + 0.5, centerY + 0.5, 4, 12, color);
        Ui.line(buffer, centerX - 11.5, centerY + 0.5, centerX - 3.5, centerY + 0.5, color);
        Ui.line(buffer, centerX + 4.5, centerY + 0.5, centerX + 12.5, centerY + 0.5, color);
        Ui.line(buffer, centerX + 0.5, centerY - 3.5, centerX + 0.5, centerY - 8.5, color);
        Ui.endLines();
    }

    /** Viper fighter jet: military green HUD with forward missile seeker circle, weapon selector and flare dispenser readout. */
    private static void fighter(ScaledResolution resolution, EntityAircraft unit, VehicleType type, int centerX, int centerY, int left, int right,
                                int top, int bottom, String mode, double heading, double altitude, double speed, String fuelText, int fuelColor,
                                String healthText, int healthColor, double pitch, double roll) {
        int green = Ui.HUD_GREEN;
        int selected = RemoteController.isControl() ? RemoteController.getStickStation() : unit.getSelectedStation();
        Widgets.tape(centerX, top - 12, heading, green);
        Ui.text(mode, left, top, green);
        states(unit, left, top + Ui.LINE, green);
        Ui.labelledRight(OsdFont.Icon.FUEL, fuelText, right, top, fuelColor == Ui.TEXT ? green : fuelColor);
        Widgets.marks(right, top + Ui.LINE);
        Widgets.speedLadder(left, centerY, speed, green);
        if (altitude >= 0) {
            Widgets.ladder(right, centerY, altitude, Widgets.ALTITUDE_PIXELS, Widgets.ALTITUDE_TICK, false, green);
        }
        weapons(unit, type, right, bottom - 10, selected, Ui.alpha(green, 0.85F));
        drawFlares(unit, type, right, bottom + 16, Ui.alpha(green, 0.9F));
        if (RemoteController.isStickControl()) {
            Ui.labelled(OsdFont.Icon.THROTTLE, I18n.format("hud.combat_drones.percent", Ui.percent(RemoteController.getThrottle())), left, bottom + 16, green);
            Ui.textCentered(I18n.format("hud.combat_drones.fighter.hint", Tooltips.keyName(DroneKeys.SWITCH_WEAPON)),
                    centerX, bottom + 16 + Ui.LINE, Ui.alpha(green, 0.7F));
        }
        Ui.labelled(OsdFont.Icon.HEALTH, healthText, left, bottom + 16 + Ui.LINE, healthColor == Ui.TEXT ? green : healthColor);

        Widgets.horizon(resolution, centerX, centerY, pitch, roll, green, true);
        flightPath(centerX, centerY, green);

        // Forward air-to-air / SEAD seeker ring whenever the missile station is active
        if (type.getWeapon(selected) == VehicleType.WeaponType.AIR_MISSILE) {
            drawFighterSeeker(resolution, unit, selected, centerX, centerY, green);
        }
    }

    private static void drawFighterSeeker(ScaledResolution resolution, EntityAircraft unit, int station, int centerX, int centerY, int green) {
        float progress = unit.getSeekerProgress();
        boolean locked = progress >= 1.0F;
        boolean hasAmmo = unit.getLoadout().getAmmo(station) > 0;
        int tone = !hasAmmo ? Ui.DANGER : locked ? Ui.DANGER : progress > 0 ? Ui.WARN : Ui.alpha(green, 0.6F);
        double fov = Math.max(20.0, StingerScope.getFov());
        double radius = Math.tan(Math.toRadians(ModConfig.airMissileLockConeDegrees)) / Math.tan(Math.toRadians(fov / 2.0))
                * resolution.getScaledHeight() / 2.0;
        radius = Math.max(22.0, Math.min(72.0, radius));
        int segments = 60;

        BufferBuilder ring = Ui.beginLines(1.5F);
        Ui.circle(ring, centerX + 0.5, centerY + 0.5, radius, segments, Ui.alpha(tone, locked ? 0.95F : 0.55F));
        for (int quarter = 0; quarter < 4; quarter++) {
            double angle = Math.PI / 2 * quarter;
            Ui.line(ring, centerX + 0.5 + Math.cos(angle) * (radius - 4), centerY + 0.5 + Math.sin(angle) * (radius - 4),
                    centerX + 0.5 + Math.cos(angle) * (radius + 4), centerY + 0.5 + Math.sin(angle) * (radius + 4), tone);
        }
        Ui.endLines();

        if (progress > 0 && hasAmmo) {
            BufferBuilder arc = Ui.beginLines(2.5F);
            int steps = locked ? segments : Math.max(1, Math.round(segments * progress));
            for (int step = 0; step < steps; step++) {
                double from = Math.PI * 2 * step / segments - Math.PI / 2;
                double to = Math.PI * 2 * (step + 1) / segments - Math.PI / 2;
                Ui.line(arc, centerX + 0.5 + Math.cos(from) * radius, centerY + 0.5 + Math.sin(from) * radius,
                        centerX + 0.5 + Math.cos(to) * radius, centerY + 0.5 + Math.sin(to) * radius, tone);
            }
            Ui.endLines();
            int gap = (int) Math.round(locked ? radius * 0.42 : radius * (1.2 - 0.5 * progress));
            if (!locked || Ui.blink(4)) {
                Ui.brackets(centerX, centerY, gap, gap, locked ? 6 : 4, tone);
            }
        }

        int targetId = unit.getSeekerTargetId();
        Entity target = targetId >= 0 && Minecraft.getMinecraft().world != null ? Minecraft.getMinecraft().world.getEntityByID(targetId) : null;
        if (target != null && progress > 0 && hasAmmo) {
            int labelY = (int) (centerY - radius - 20);
            Ui.textCentered(target.getName(), centerX, labelY, tone);
            Ui.textCentered(I18n.format("hud.combat_drones.stinger.range", Math.round(unit.getDistance(target))), centerX, labelY + 10, tone);
        }
        int statusY = (int) (centerY + radius + 8);
        if (!hasAmmo) {
            Ui.textCentered(I18n.format("hud.combat_drones.fighter.missiles_empty"), centerX, statusY, Ui.DANGER);
        } else if (locked) {
            if (Ui.blink(3)) {
                Ui.textCentered(I18n.format("hud.combat_drones.fighter.shoot"), centerX, statusY, Ui.DANGER);
            }
        } else if (progress > 0) {
            Ui.textCentered(I18n.format("hud.combat_drones.locking", Ui.percent(progress)), centerX, statusY, Ui.WARN);
        } else {
            Ui.textCentered(I18n.format("hud.combat_drones.fighter.seeking"), centerX, statusY, Ui.alpha(green, 0.65F));
        }
    }

    private static void gunshipFlight(ScaledResolution resolution, int x, int y, int left, int right, int top, int bottom,
                                      double heading, double altitude, double speed, String fuelText, int fuelColor,
                                      String healthText, int healthColor, double pitch, double roll) {
        int amber = 0xFFFFB957;
        Widgets.tape(x, top - 12, heading, amber);
        Widgets.speedLadder(left, y, speed, amber);
        if (altitude >= 0) {
            Widgets.ladder(right, y, altitude, Widgets.ALTITUDE_PIXELS, Widgets.ALTITUDE_TICK, false, amber);
        }
        Widgets.horizon(resolution, x, y, pitch, roll, amber, false);
        flightPath(x, y, amber);

        Ui.text(flightMode(), left, top + 8, amber);
        Ui.textRight(I18n.format("hud.combat_drones.weapons_safe"), right, top + 8, Ui.DIM);
        Widgets.marks(right, top + 19);
        Ui.panel(left, bottom - 8, right - left, 16);
        Ui.labelled(OsdFont.Icon.FUEL, fuelText, left + 6, bottom - 4, fuelColor);
        Ui.labelledRight(OsdFont.Icon.HEALTH, healthText, right - 6, bottom - 4, healthColor);
        if (RemoteController.isGunshipFlight()) {
            double throttle = RemoteController.getThrottle();
            Ui.labelled(OsdFont.Icon.THROTTLE, I18n.format("hud.combat_drones.percent", Ui.percent(throttle)), x - 44, bottom - 4, amber);
            Ui.bar(x + 2, bottom - 2, 42, 4, throttle, amber);
            Ui.textCentered(I18n.format("hud.combat_drones.weapon.gunner_hint",
                    GameSettings.getKeyDisplayString(DroneKeys.BOMB_SIGHT.getKeyCode())), x, bottom + 14, amber);
        }
    }

    private static void switching(EntityAircraft unit, VehicleType type, int x, int y, float partialTicks) {
        float progress = unit.getModeSwitchProgress(partialTicks);
        String seconds = String.format(Locale.ROOT, "%.1f", unit.getModeSwitchSecondsLeft(partialTicks));
        String target = unit.isSwitchingToSecondary() ? type.secondaryModeKey() : type.primaryModeKey();
        Ui.panel(x - 86, y - 24, 172, 48);
        Ui.brackets(x, y, 88, 26, 8, Ui.SELECT);
        Ui.textCentered(I18n.format("hud.combat_drones.mode_switch.to_" + target), x, y - 16, Ui.TEXT);
        Ui.bar(x - 74, y - 2, 148, 4, progress, Ui.SELECT);
        Ui.text(I18n.format("hud.combat_drones.percent", Ui.percent(progress)), x - 74, y + 8, Ui.SELECT);
        Ui.textRight(I18n.format("hud.combat_drones.mode_switch.countdown", seconds), x + 74, y + 8, Ui.TEXT);
    }

    private static void gunner(EntityAircraft unit, VehicleType type, float partialTicks, int x, int y, int left, int right, int top, int bottom,
                               String mode, double heading, double altitude, double speed, String fuelText, int fuelColor, String healthText,
                               int healthColor) {
        Quat4d relative = unit.renderOrientation(partialTicks);
        relative.inverse();
        relative.mul(HandFlownFlight.fromEuler(RemoteController.getCameraYaw(), RemoteController.getCameraPitch(), 0));
        double[] aim = HandFlownFlight.toEuler(relative);
        Ui.panel(left, top - 12, right - left, 16);
        Ui.text(mode, left + 5, top - 8, Ui.TEXT);
        Ui.textCentered(I18n.format("hud.combat_drones.camera", Math.round(aim[0]), Math.round(-aim[1])), x, top - 8, Ui.TEXT);
        Ui.textRight(I18n.format("hud.combat_drones.zoom", RemoteController.getZoom()), right - 5, top - 8, Ui.TEXT);
        if (unit.isDispensingFlares()) {
            Ui.text(I18n.format("hud.combat_drones.flares_active"), left, top + 9, Ui.blink(3) ? Ui.WARN : Ui.alpha(Ui.WARN, 0.55F));
        }
        Widgets.marks(right, top + 9);

        int station = unit.getSelectedStation();
        boolean loaded = unit.getLoadout().getAmmo(station) > 0;
        String status = !loaded ? "empty" : unit.getCooldownLeft(station) > 0 ? "reload" : "ready";
        Ui.brackets(x, y - 45, 37, 8, 4, Ui.DIM);
        Ui.textCentered(I18n.format("hud.combat_drones.gunship." + status), x, y - 49, loaded ? Ui.TEXT : Ui.DANGER);
        gunnerReticle(type.getWeapon(station), x, y);
        weapons(unit, type, right, bottom, station, Ui.DIM);

        Ui.text(I18n.format("hud.combat_drones.heading", Math.round(heading)), left, bottom - 4 * Ui.LINE, Ui.DIM);
        Ui.labelled(OsdFont.Icon.ALTITUDE, I18n.format("hud.combat_drones.metres", Widgets.number(altitude)), left, bottom - 3 * Ui.LINE, Ui.TEXT);
        Ui.labelled(OsdFont.Icon.SPEED, I18n.format("hud.combat_drones.blocks_per_second", Math.round(speed)), left, bottom - 2 * Ui.LINE, Ui.TEXT);
        Ui.labelled(OsdFont.Icon.FUEL, fuelText, left, bottom - Ui.LINE, fuelColor);
        Ui.labelled(OsdFont.Icon.HEALTH, healthText, left, bottom, healthColor);
        if (RemoteController.isGunner()) {
            Ui.textCentered(I18n.format("hud.combat_drones.gunship.controls", GameSettings.getKeyDisplayString(DroneKeys.SWITCH_WEAPON.getKeyCode()),
                    GameSettings.getKeyDisplayString(DroneKeys.BOMB_SIGHT.getKeyCode())), x, bottom + 16, Ui.TEXT);
        }
    }

    private static void gunnerReticle(VehicleType.WeaponType weapon, int x, int y) {
        switch (weapon) {
            case ROCKET_POD:
                Ui.brackets(x, y, 32, 16, 10, Ui.TEXT);
                Ui.brackets(x, y, 23, 10, 5, Ui.DIM);
                Ui.block(x, y, x + 1, y + 1, Ui.SELECT);
                for (int step = 1; step <= 4; step++) {
                    int drop = y + step * 8;
                    int span = 4 + step * 2;
                    Ui.hline(x - span, x - 2, drop, Ui.TEXT);
                    Ui.hline(x + 3, x + span + 1, drop, Ui.TEXT);
                }
                break;
            case HOWITZER:
                BufferBuilder buffer = Ui.beginLines(2.0F);
                Ui.circle(buffer, x + 0.5, y + 0.5, 24, 48, Ui.TEXT);
                Ui.endLines();
                for (int side = -1; side <= 1; side += 2) {
                    int offset = side * 29;
                    Ui.block(x + offset - 4, y - 1, x + offset + 5, y + 2, Ui.TEXT);
                    Ui.block(x - 1, y + offset - 4, x + 2, y + offset + 5, Ui.TEXT);
                    for (int tick = 1; tick <= 3; tick++) {
                        int elevation = y + side * tick * 6;
                        int half = tick == 2 ? 6 : 3;
                        Ui.hline(x - half, x + half + 1, elevation, Ui.TEXT);
                    }
                }
                Ui.hline(x - 10, x + 11, y, Ui.TEXT);
                Ui.vline(x, y - 4, y + 5, Ui.TEXT);
                Ui.rect(x, y, x + 1, y + 1, Ui.SELECT);
                break;
            case CANNON:
            default:
                cannonReticle(x, y);
                break;
        }
    }

    private static void cannonReticle(int x, int y) {
        Ui.brackets(x, y, 10, 8, 4, Ui.TEXT);
        Ui.block(x, y, x + 1, y + 1, Ui.SELECT);
        for (int side = -1; side <= 1; side += 2) {
            int start = side < 0 ? x - 57 : x + 15;
            Ui.hline(start, start + 43, y, Ui.TEXT);
            for (int tick = 1; tick <= 5; tick++) {
                int half = tick % 2 == 0 ? 4 : 2;
                Ui.vline(x + side * (14 + tick * 8), y - half, y + half + 1, Ui.TEXT);
            }
        }
        for (int step = 0; step < 4; step++) {
            int half = 9 - step * 2;
            Ui.hline(x - half, x + half + 1, y + 13 + step * 5, Ui.TEXT);
        }
    }

    /**
     * A bomber's bombsight or a freighter's drop sight, looking down: a drift line the whole height of the picture (the ground runs along
     * it), a range ladder across it, the bay and its reload, and the fall time and forward throw of a drop made now.
     * A yellow diamond on the ground marks where that would land ({@code MarkerRenderer}).
     */
    private static void bombsight(ScaledResolution resolution, EntityAircraft unit, VehicleType type, int centerX, int centerY, int left, int right,
                                  int top, int bottom, double heading, double altitude, double speed, String fuelText, int fuelColor,
                                  String healthText, int healthColor) {
        int height = resolution.getScaledHeight();
        Ui.vline(centerX, 16, centerY - 5, Ui.TEXT);
        Ui.vline(centerX, centerY + 6, height - 16, Ui.TEXT);
        Ui.hline(centerX - 96, centerX - 5, centerY, Ui.TEXT);
        Ui.hline(centerX + 6, centerX + 97, centerY, Ui.TEXT);
        for (int tick = 12; tick <= 96; tick += 12) {
            int half = tick % 48 == 0 ? 5 : 2;
            Ui.vline(centerX - tick, centerY - half, centerY + half + 1, Ui.TEXT);
            Ui.vline(centerX + tick, centerY - half, centerY + half + 1, Ui.TEXT);
            if (centerY - tick > 16) {
                Ui.hline(centerX - half, centerX + half + 1, centerY - tick, Ui.TEXT);
                Ui.hline(centerX - half, centerX + half + 1, centerY + tick, Ui.TEXT);
            }
        }
        Ui.vline(centerX - 96, centerY - 30, centerY + 31, Ui.DIM);
        Ui.vline(centerX + 96, centerY - 30, centerY + 31, Ui.DIM);
        Ui.rect(centerX, centerY, centerX + 1, centerY + 1, Ui.TEXT);

        Ui.text(I18n.format("hud.combat_drones.mode." + type.secondaryModeKey()), left, top, Ui.TEXT);
        Ui.text(I18n.format("hud.combat_drones.zoom", RemoteController.getZoom()), left, top + Ui.LINE, Ui.TEXT);
        Ui.labelled(OsdFont.Icon.ALTITUDE, I18n.format("hud.combat_drones.metres", Widgets.number(altitude)), left, top + Ui.LINE * 2, Ui.DIM);
        Ui.labelled(OsdFont.Icon.SPEED, I18n.format("hud.combat_drones.blocks_per_second", Math.round(speed)), left, top + Ui.LINE * 3, Ui.DIM);
        Ui.text(I18n.format("hud.combat_drones.heading", Math.round(heading)), left, top + Ui.LINE * 4, Ui.DIM);
        if (unit.isDispensingFlares()) {
            Ui.text(I18n.format("hud.combat_drones.flares_active"), left, top + Ui.LINE * 5, Ui.blink(3) ? Ui.WARN : Ui.alpha(Ui.WARN, 0.55F));
        }
        Ui.labelledRight(OsdFont.Icon.FUEL, fuelText, right, top, fuelColor);
        Ui.labelledRight(OsdFont.Icon.HEALTH, healthText, right, top + Ui.LINE, healthColor);
        Widgets.marks(right, top + Ui.LINE * 2);

        BombBallistics.Fall fall = RemoteController.getBombFall();
        if (fall != null) {
            Ui.textRight(I18n.format("hud.combat_drones.bomb.fall", String.format(Locale.ROOT, "%.1f", fall.ticks / 20.0)), right,
                    bottom - 10 - WEAPON_LINE - Ui.LINE, Ui.WARN);
            Ui.textRight(I18n.format("hud.combat_drones.bomb.throw", Math.round(fall.forward)), right, bottom - 10 - WEAPON_LINE, Ui.WARN);
        }
        Widgets.reload(unit, 0, centerX - 14, centerY + 13, 28);
        weapons(unit, type, right, bottom - 10, 0, Ui.DIM);
        drawFlares(unit, type, right, bottom + 16, Ui.TEXT);
        if (RemoteController.isBombSight()) {
            Ui.textCentered(I18n.format("hud.combat_drones.bomb.flight_hint", GameSettings.getKeyDisplayString(DroneKeys.BOMB_SIGHT.getKeyCode())),
                    centerX, height - 12, Ui.DIM);
        }
    }

    /** Recon UAV: a surveillance picture between two data bars. */
    private static void recon(EntityAircraft unit, VehicleType type, int centerX, int centerY, int left, int right, int top, int bottom, double heading,
                              double altitude, double speed, String fuelText, int fuelColor, String healthText, int healthColor) {
        int width = Widgets.HALF_WIDTH * 2;
        Ui.panel(left, top - 34, width, 13);
        Ui.text(I18n.format("hud.combat_drones.feed.recon"), left + 4, top - 31, Ui.OK);
        Ui.textCentered(I18n.format("hud.combat_drones.heading", Math.round(heading)), centerX - 24, top - 31, Ui.TEXT);
        Ui.textCentered(I18n.format("hud.combat_drones.altitude", Widgets.number(altitude)), centerX + 34, top - 31, Ui.TEXT);
        Ui.textRight(I18n.format("hud.combat_drones.blocks_per_second", Math.round(speed)), right - 4, top - 31, Ui.TEXT);
        Widgets.tape(centerX, top - 12, heading, Ui.TEXT);

        Ui.panel(left, bottom + 14, width, 13);
        float yaw = MathHelper.wrapDegrees(RemoteController.getCameraYaw() - unit.rotationYaw);
        Ui.text(I18n.format("hud.combat_drones.camera", Math.round(yaw), Math.round(-RemoteController.getCameraPitch())), left + 4, bottom + 17, Ui.TEXT);
        Ui.textCentered(I18n.format("hud.combat_drones.zoom", RemoteController.getZoom()), centerX + 6, bottom + 17,
                RemoteController.getZoom() > 1 ? Ui.SELECT : Ui.DIM);
        Ui.textRight(I18n.format("hud.combat_drones.position", MathHelper.floor(unit.posX), MathHelper.floor(unit.posZ)), right - 4, bottom + 17, Ui.DIM);

        Ui.labelled(OsdFont.Icon.FUEL, fuelText, left, bottom - 4, fuelColor);
        Ui.labelledRight(OsdFont.Icon.HEALTH, healthText, right, bottom - 4, healthColor);
        drawFlares(unit, type, right, bottom - 4 - Ui.LINE - 6, Ui.TEXT);
        if (unit.isDispensingFlares()) {
            Ui.text(I18n.format("hud.combat_drones.flares_active"), left, bottom - 4 - Ui.LINE - 6, Ui.blink(3) ? Ui.WARN : Ui.alpha(Ui.WARN, 0.55F));
        }
        Widgets.marks(right, top);
        int y = top + Ui.LINE;
        if (unit.getLockMaxCharges() > 0) {
            y = Widgets.lockCharges(unit, right, y);
            if (RemoteController.isUavScan()) {
                Widgets.lockReload(unit, centerX - 14, centerY + 13, 28);
            }
        }
        Widgets.lockOns(right, y);
        if (RemoteController.isUavScan()) {
            Ui.textCentered(I18n.format("hud.combat_drones.uav.flight_hint", GameSettings.getKeyDisplayString(DroneKeys.BOMB_SIGHT.getKeyCode())),
                    centerX, bottom - 4, Ui.DIM);
        }

        Ui.hline(centerX - 11, centerX - 3, centerY, Ui.TEXT);
        Ui.hline(centerX + 4, centerX + 12, centerY, Ui.TEXT);
        Ui.vline(centerX, centerY - 10, centerY - 2, Ui.TEXT);
        Ui.vline(centerX, centerY + 3, centerY + 11, Ui.TEXT);
        Ui.brackets(centerX, centerY, 64, 42, 7, Ui.DIM);
    }

    /** Light munition: an electro-optical seeker. A target gate with hairlines, range and time to the strike point. */
    private static void seeker(EntityAircraft unit, int centerX, int centerY, int left, int right, int top, int bottom, String mode,
                               double heading, double altitude, double speed, String fuelText, int fuelColor, String healthText, int healthColor) {
        Widgets.tape(centerX, top - 12, heading, Ui.TEXT);
        Ui.text(mode, left, top, Ui.TEXT);
        states(unit, left, top + Ui.LINE, Ui.TEXT);
        Ui.labelledRight(OsdFont.Icon.FUEL, fuelText, right, top, fuelColor);
        Ui.labelledRight(OsdFont.Icon.HEALTH, healthText, right, top + Ui.LINE, healthColor);
        Widgets.marks(right, top + Ui.LINE * 2);
        Ui.labelled(OsdFont.Icon.SPEED, I18n.format("hud.combat_drones.blocks_per_second", Math.round(speed)), left, bottom + 16, Ui.TEXT);
        Ui.labelled(OsdFont.Icon.ALTITUDE, I18n.format("hud.combat_drones.metres", Widgets.number(altitude)), left, bottom + 16 + Ui.LINE, Ui.TEXT);

        Ui.brackets(centerX, centerY, 16, 16, 5, Ui.TEXT);
        Ui.hline(centerX - 62, centerX - 23, centerY, Ui.TEXT);
        Ui.hline(centerX + 24, centerX + 63, centerY, Ui.TEXT);
        Ui.vline(centerX, centerY - 46, centerY - 23, Ui.TEXT);
        Ui.vline(centerX, centerY + 24, centerY + 47, Ui.TEXT);
        Ui.rect(centerX, centerY, centerX + 1, centerY + 1, Ui.TEXT);

        BlockPos target = unit.getStrikePoint();
        if (target != null) {
            double range = Math.sqrt(unit.getDistanceSq(target.getX() + 0.5, target.getY(), target.getZ() + 0.5));
            Ui.textRight(I18n.format("hud.combat_drones.range", Math.round(range)), right, bottom + 16, Ui.WARN);
            if (unit.getSyncedSpeed() > 0.01F) {
                Ui.textRight(I18n.format("hud.combat_drones.time_to_target", String.format(Locale.ROOT, "%.1f", range / unit.getSyncedSpeed() / 20)),
                        right, bottom + 16 + Ui.LINE, Ui.WARN);
            }
        }
    }

    /** Heavy munition: a cheap nose camera. Just the numbers in the corners, a fuel bar and a cross. */
    private static void nosecam(EntityAircraft unit, int centerX, int centerY, int left, int right, int top, int bottom, String mode,
                                double heading, double altitude, double speed, double fuel, String fuelText, int fuelColor, String healthText,
                                int healthColor) {
        Ui.textCentered(I18n.format("hud.combat_drones.heading", Math.round(heading)), centerX, top - 12, Ui.TEXT);
        Ui.text(mode, left, top, Ui.TEXT);
        states(unit, left, top + Ui.LINE, Ui.TEXT);
        Ui.labelledRight(OsdFont.Icon.HEALTH, healthText, right, top, healthColor);
        Widgets.marks(right, top + Ui.LINE);
        Ui.labelled(OsdFont.Icon.SPEED, I18n.format("hud.combat_drones.blocks_per_second", Math.round(speed)), left, bottom + 16, Ui.TEXT);
        Ui.labelledRight(OsdFont.Icon.ALTITUDE, I18n.format("hud.combat_drones.metres", Widgets.number(altitude)), right, bottom + 16, Ui.TEXT);
        if (RemoteController.isStickControl()) {
            Ui.labelled(OsdFont.Icon.THROTTLE, I18n.format("hud.combat_drones.percent", Ui.percent(RemoteController.getThrottle())), left,
                    bottom + 16 + Ui.LINE, Ui.TEXT);
        }
        OsdFont.icon(OsdFont.Icon.FUEL, centerX - 44, bottom + 16, fuelColor);
        Ui.bar(centerX - 32, bottom + 18, 64, 3, fuel, fuelColor);
        Ui.text(fuelText, centerX + 36, bottom + 16, fuelColor);
        Ui.hline(centerX - 6, centerX + 7, centerY, Ui.TEXT);
        Ui.vline(centerX, centerY - 6, centerY + 7, Ui.TEXT);
    }
}
