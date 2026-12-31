package io.github.duckysmacky.combatdrones.client.gui.hud;

import io.github.duckysmacky.combatdrones.client.cache.ClientIntel;
import io.github.duckysmacky.combatdrones.client.input.DroneKeys;
import io.github.duckysmacky.combatdrones.client.input.RemoteController;
import io.github.duckysmacky.combatdrones.client.render.overlay.CameraHandler;
import io.github.duckysmacky.combatdrones.client.render.overlay.Tooltips;
import io.github.duckysmacky.combatdrones.common.data.Loadout;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.math.MathHelper;

import java.util.Locale;

/** Flight instruments. Sample telemetry and format the labels once per client tick, keeping attitude at camera rate. */
final class FlightDisplay {
    private static final int AMBER = 0xFFFFB957;
    private static final int MINT = 0xFF98FBC3;
    private static final int ICE = 0xFF8CDBFF;
    private static final int ORANGE = 0xFFFF9866;
    private static final String[] ammo = new String[Loadout.STATIONS];
    private static final int[] ammoColor = new int[Loadout.STATIONS];
    private static Feed display;
    private static int entityId;
    private static int crates, capacity;
    private static String mode, heading, speed, altitude, throttle, fuel, health, marks;
    private static String hint, safe, position, boost, flares, zoom, striking, warning, verticalSpeed;

    private FlightDisplay() {
    }

    static boolean supports(Feed feed) {
        return feed == Feed.NOSECAM || feed == Feed.GUNSHIP_FLIGHT || feed == Feed.STEALTH || feed == Feed.UAV_FLIGHT || feed == Feed.CARGO;
    }

    static float alertScale(int width, int height, int alerts) {
        // The longest English lock subtitle and its frame fit in 460 GUI pixels.
        return Math.min(1, Math.min(width / 460F, Math.max(1, height / 2 - 80) / (38F * alerts)));
    }

    static void update(EntityAircraft unit, Feed feed) {
        display = feed;
        entityId = unit.getEntityId();
        VehicleType type = unit.getVehicleType();
        mode = AircraftFeed.flightMode();
        heading = I18n.format("hud.combat_drones.heading", Math.round(MathHelper.positiveModulo(unit.rotationYaw + 180, 360)) % 360);
        speed = I18n.format("hud.combat_drones.blocks_per_second", String.format(Locale.ROOT, "%.1f", unit.getSyncedSpeed() * 20));
        altitude = I18n.format("hud.combat_drones.metres", Widgets.number(Widgets.altitudeAboveGround(unit)));
        throttle = RemoteController.isStickControl() ? percent(RemoteController.getThrottle()) : null;
        fuel = percent(unit.getFuelFraction());
        health = percent(unit.getHealthFraction());
        marks = ClientIntel.getMarks().isEmpty() ? null : String.valueOf(ClientIntel.getMarks().size());
        boost = unit.isBoosting() ? I18n.format("hud.combat_drones.boost") : null;
        flares = unit.isDispensingFlares() ? I18n.format("hud.combat_drones.flares_active") : null;
        zoom = RemoteController.getZoom() > 1 ? I18n.format("hud.combat_drones.zoom", RemoteController.getZoom()) : null;
        striking = unit.isStrikingDesignated() ? I18n.format("hud.combat_drones.striking") : null;
        warning = unit.isParked() || unit.getFuelFraction() >= Widgets.LOW ? null : I18n.format(unit.getFuelFraction() <= 0
                ? "hud.combat_drones.warning.fuel_empty" : "hud.combat_drones.warning.low_fuel");

        if (feed == Feed.NOSECAM) {
            return;
        }
        String key = feed == Feed.GUNSHIP_FLIGHT ? "hud.combat_drones.gunship.gunner_hint"
                : feed == Feed.STEALTH ? "hud.combat_drones.bomb.sight_hint"
                : feed == Feed.CARGO ? "hud.combat_drones.cargo.sight_hint" : "hud.combat_drones.uav.scan_hint";
        hint = RemoteController.isDualModeFlight() ? I18n.format(key, Tooltips.keyName(DroneKeys.BOMB_SIGHT)) : null;
        safe = feed == Feed.GUNSHIP_FLIGHT || feed == Feed.STEALTH ? I18n.format("hud.combat_drones.weapons_safe") : null;
        Loadout loadout = unit.getLoadout();
        if (feed == Feed.UAV_FLIGHT) {
            position = I18n.format("hud.combat_drones.position", MathHelper.floor(unit.posX), MathHelper.floor(unit.posZ));
        } else if (feed == Feed.CARGO) {
            double climb = -Math.sin(Math.toRadians(unit.rotationPitch)) * unit.getSyncedSpeed() * 20;
            verticalSpeed = I18n.format("hud.combat_drones.vertical_speed", String.format(Locale.ROOT, "%+.1f", Math.round(climb * 10) / 10.0));
            crates = loadout.getAmmo(0);
            capacity = Math.max(1, type.getCrateCapacity());
        }
        for (int station = 0; station < Loadout.STATIONS; station++) {
            if (type.getWeapon(station) == VehicleType.WeaponType.NONE) {
                ammo[station] = null;
                continue;
            }
            ammo[station] = station == Loadout.FLARES
                    ? I18n.format("hud.combat_drones.weapon.flares", loadout.getAmmo(station), loadout.capacity(type, station),
                            Tooltips.keyName(DroneKeys.COUNTERMEASURES))
                    : AircraftFeed.ammoText(type, station, loadout);
            ammoColor[station] = loadout.getAmmo(station) <= 0 ? Ui.DANGER : station == Loadout.FLARES ? Ui.TEXT : Ui.DIM;
        }
    }

    private static String percent(double value) {
        return I18n.format("hud.combat_drones.percent", Ui.percent(value));
    }

    static void draw(ScaledResolution resolution, EntityAircraft unit, Feed feed) {
        if (display != feed || entityId != unit.getEntityId()) {
            update(unit, feed);
        }
        int x = resolution.getScaledWidth() / 2;
        int y = resolution.getScaledHeight() / 2;
        int left = x - Widgets.HALF_WIDTH - 14;
        int right = x + Widgets.HALF_WIDTH + 14;
        int top = y - 72;
        int color = feed == Feed.GUNSHIP_FLIGHT ? AMBER : feed == Feed.STEALTH ? MINT : feed == Feed.UAV_FLIGHT ? ICE
                : feed == Feed.CARGO ? ORANGE : Ui.SELECT;
        int fuelColor = !unit.isParked() && unit.getFuelFraction() < Widgets.LOW ? Ui.DANGER : color;

        if (feed == Feed.UAV_FLIGHT) {
            Ui.panel(left - 4, top - 4, right - left + 8, 15);
            Ui.panel(left - 4, y + 93, right - left + 8, 15);
        }
        Ui.text(mode, left, top, color);
        Ui.textCentered(heading, x, top, color);
        Ui.labelledRight(OsdFont.Icon.HEALTH, health, right, top, unit.getHealthFraction() < 0.5 ? Ui.DANGER : color);
        if (marks != null) {
            Ui.labelledRight(OsdFont.Icon.TARGET, marks, right, top + 14, Ui.DANGER);
        }
        if (boost != null) {
            Ui.text(boost, left, top + 14, Ui.WARN);
        }
        if (striking != null) {
            Ui.text(striking, left, top + 26, Ui.DANGER);
        }
        if (zoom != null) {
            Ui.textCentered(zoom, x, top + 14, Ui.TEXT);
        }
        if (warning != null && (unit.getFuelFraction() <= 0 || Ui.blink(2))) {
            Ui.textCentered(warning, feed == Feed.GUNSHIP_FLIGHT ? x - 17 : x, y + 47, Ui.DANGER);
        }

        Ui.labelled(OsdFont.Icon.SPEED, speed, left, y - 3, color);
        Ui.labelledRight(OsdFont.Icon.ALTITUDE, altitude, right, y - 3, color);
        Ui.labelled(OsdFont.Icon.FUEL, fuel, left, y + 52, fuelColor);
        Ui.bar(left + 40, y + 54, 40, 3, unit.getFuelFraction(), fuelColor);
        if (throttle != null) {
            Ui.labelled(OsdFont.Icon.THROTTLE, throttle, left, y + 66, color);
            Ui.bar(left + 40, y + 68, 40, 3, RemoteController.getThrottle(), color);
        }
        if (Widgets.showEngineStatus(unit)) {
            Widgets.engineStatus(throttle != null ? left + 85 : left, y + 66, unit.isEngineRunning());
        }

        if (feed == Feed.NOSECAM) {
            Ui.brackets(x, y, 22, 16, 7, color);
            Widgets.crosshair(x, y, Ui.TEXT);
            for (int step = 1; step <= 3; step++) {
                int half = 13 - step * 3;
                Ui.hline(x - half, x + half + 1, y + 16 + 6 * step, color);
            }
            return;
        }

        Widgets.compactHorizon(resolution, x, y, CameraHandler.getViewPitch(), CameraHandler.getViewRoll(), color, feed != Feed.GUNSHIP_FLIGHT);
        AircraftFeed.flightPath(x, y, color);
        if (feed == Feed.GUNSHIP_FLIGHT) {
            Ui.brackets(x, y, 62, 33, 12, color);
            Ui.panel(right - 115, y + 48, 120, 45);
        } else if (feed == Feed.STEALTH) {
            for (int side = -1; side <= 1; side += 2) {
                for (int step = 0; step < 4; step++) {
                    int wing = x + side * (47 + step * 6);
                    int row = y + 12 + step * 3;
                    Ui.hline(wing - 3, wing + 4, row, color);
                    if (step > 0) {
                        int join = wing - side * 3;
                        Ui.rect(join, row - 2, join + 1, row, color);
                    }
                }
            }
            Ui.brackets(right - 53, y + 69, 58, 12, 5, color);
        } else if (feed == Feed.CARGO) {
            Ui.textRight(verticalSpeed, right, y + 11, Ui.TEXT);
            Ui.panel(right - 102, y + 48, 108, 38);
            Ui.labelled(OsdFont.Icon.CRATE, ammo[0], right - 96, y + 54, crates > 0 ? color : Ui.DIM);
            if (capacity <= 16) {
                for (int slot = 0; slot < capacity; slot++) {
                    int start = right - 96 + slot * 96 / capacity;
                    int end = right - 96 + (slot + 1) * 96 / capacity;
                    Ui.rect(start, y + 69, end - 2, y + 76, slot < crates ? color : Ui.FRAME);
                }
            } else {
                Ui.bar(right - 96, y + 69, 96, 7, crates / (double) capacity, color);
            }
            Widgets.reload(unit, 0, right - 96, y + 79, 96);
        } else {
            Ui.textRight(position, right, y + 66, Ui.TEXT);
            Ui.brackets(x, y, 53, 28, 4, color);
        }
        if (safe != null) {
            Ui.textRight(safe, right, top + 26, Ui.DIM);
        }
        if (hint != null) {
            Ui.text(hint, left, y + 97, color);
        }
        if (flares != null) {
            Ui.text(flares, left, top + 26, Ui.WARN);
        }
        for (int station = 0; station < Loadout.STATIONS; station++) {
            if (ammo[station] == null || (feed == Feed.CARGO && station == 0)) {
                continue;
            }
            int row = station == Loadout.FLARES ? y + 97 : feed == Feed.STEALTH ? y + 65 : y + 52 + station * 14;
            int width = Ui.width(ammo[station]);
            Ui.labelledRight(AircraftFeed.weaponIcon(unit.getVehicleType().getWeapon(station)), ammo[station], right, row, ammoColor[station]);
            Widgets.reload(unit, station, right - width, row + 9, width);
        }
    }
}
