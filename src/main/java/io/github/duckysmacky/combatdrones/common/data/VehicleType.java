package io.github.duckysmacky.combatdrones.common.data;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import io.github.duckysmacky.combatdrones.common.config.LockOnSettings;
import io.github.duckysmacky.combatdrones.common.physics.HandFlownFlight;

import javax.annotation.Nullable;
import java.io.Reader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * One drone/munition/aircraft/missile model, loaded from {@code vehicles/<id>.json}.
 * Fixed capabilities live in {@link Traits}; tunable defaults live in {@link Stats}.
 * Kept free of Minecraft classes so it can be unit-tested.
 */
public final class VehicleType {
    /** Vehicle category: hand-flown multirotor, plane, loitering munition, or vertical-launch cruise missile. */
    public enum Category {
        DRONE, PLANE, MUNITION, MISSILE;

        public boolean isRampLaunched() {
            return this == PLANE || this == MUNITION;
        }
    }

    /** Live control method; null for vehicles steered only through a separate screen (cruise missile). */
    public enum Control {
        TILT, STICK, DESIGNATE
    }

    /** Optional secondary mission view/behaviour; at most one per vehicle. */
    public enum Focus {
        GUNNER, SCAN, DROP;

        /** Autopilot flies a loiter orbit while the player operates the turret/gimbal. */
        public boolean orbitsAutopilot() {
            return this == GUNNER || this == SCAN;
        }

        /** Autopilot holds heading and altitude while the player turns and adjusts throttle. */
        public boolean holdsCourse() {
            return this == DROP;
        }
    }

    /**
     * BOMB_BAY: free-fall bombs released under the plane, by hand or by the autopilot at a route's drop points.
     * CARGO_BAY: cargo crates, a primary station only, dropped by parachute the same way.
     * AIR_MISSILE: aircraft-mounted homing missile (air-to-air and anti-radiation against active SAM/EMP sites).
     * FLARE_POD: countermeasure flares deployed on demand to decoy incoming homing missiles and disrupt locks.
     */
    public enum WeaponType {
        NONE, ROCKET_POD, GUN_MOUNT, CANNON, HOWITZER, BOMB_BAY, CARGO_BAY, AIR_MISSILE, FLARE_POD;

        /** Lowercase key used in {@code stats.weapons.<key>} and TOML config sections. */
        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** Countermeasure stations fire on their own key rather than entering the offensive weapon cycle. */
        public boolean isCountermeasure() {
            return this == FLARE_POD;
        }
    }

    /** What a hand-flown drone's payload slots hold: grenades boost a racer's impact blast, bombs are dropped. */
    public enum PayloadKind { GRENADE, BOMB }

    /** HUD feed IDs resolved client-side by {@code Feed.valueOf(...)}. */
    public static final class Hud {
        public String flight;
        @Nullable
        public String focus;
    }

    /** Fixed vehicle traits (not tunable in config). */
    public static final class Traits {
        public Category category;
        @Nullable
        public Control control;
        public List<HandFlownFlight.Mode> flightModes = new ArrayList<>();
        public boolean planner;
        @Nullable
        public Focus focus;
        public Hud hud;
        public List<WeaponType> weapons = new ArrayList<>();
        @Nullable
        public PayloadKind payload;
        public boolean heavyRunway;
        public boolean afterburner;
        public boolean sensor;
        public boolean armed = true;
        public boolean impactDetonates;
        @Nullable
        public Sound sound;
    }

    /** Per-weapon capacity and fire-rate stats under {@code stats.weapons.<weapon_id>}. */
    public static final class WeaponStats {
        public int capacity;
        @Nullable
        public Double cooldownTicks;
        @Nullable
        public Double dropIntervalTicks;
        @Nullable
        public Double smallCooldownTicks;
        @Nullable
        public Double mediumCooldownTicks;
        @Nullable
        public Double largeCooldownTicks;
        @Nullable
        public Double smallCarpetIntervalTicks;
        @Nullable
        public Double mediumCarpetIntervalTicks;
        @Nullable
        public Double largeCarpetIntervalTicks;
    }

    /** Optional camera lock-on settings under {@code stats.lockOn}. */
    public static final class LockOnStats {
        public Boolean enabled;
        public Double range;
        public Double coneDegrees;
        public Double aimMargin;
        public Double holdSeconds;
        public Double durationSeconds;
        public Integer charges;
        public Double reloadSeconds;
        public Integer maxActive;
        public Boolean reloadDuringLockOn;
        public Boolean forAllies;
        public Boolean warning;
        public Boolean lockedWarning;
        public Boolean trackNonPlayers;

        public LockOnSettings toSettings() {
            LockOnSettings settings = new LockOnSettings(
                    holdSeconds != null ? holdSeconds : 3.0,
                    durationSeconds != null ? durationSeconds : 30.0);
            if (enabled != null) settings.lockOnEnabled = enabled;
            if (range != null) settings.lockOnRange = range;
            if (coneDegrees != null) settings.lockOnConeDegrees = coneDegrees;
            if (aimMargin != null) settings.lockOnAimMargin = aimMargin;
            if (charges != null) settings.lockOnCharges = charges;
            if (reloadSeconds != null) settings.lockOnReloadSeconds = reloadSeconds;
            if (maxActive != null) settings.maxActiveLockOns = maxActive;
            if (reloadDuringLockOn != null) settings.reloadDuringLockOn = reloadDuringLockOn;
            if (forAllies != null) settings.lockOnForAllies = forAllies;
            if (warning != null) settings.lockOnWarning = warning;
            if (lockedWarning != null) settings.lockedWarning = lockedWarning;
            if (trackNonPlayers != null) settings.trackNonPlayers = trackNonPlayers;
            return settings;
        }
    }

    /** Tunable vehicle stats under {@code stats}. Only fields relevant to a vehicle are set in JSON. */
    public static final class Stats {
        public double maxSpeed;
        public double acceleration;
        public double batteryOrFuelCapacity;
        public double drainRatePerTick;
        public float blastPower;
        public float maxHP;
        public double motorSoundRange = 64;
        public double hitboxWidth = 0.6;
        public double hitboxHeight = 0.3;
        public boolean affectedByEmp = true;
        /** Invisible to enemy radars and homing missiles. */
        public boolean radarImmunity;

        // Hand-flown drones
        @Nullable
        public Integer payloadCapacity;
        @Nullable
        public Double signalRange;
        @Nullable
        public Double fiberLength;
        @Nullable
        public Double fiberLingerSeconds;
        @Nullable
        public Double fiberViewRange;
        @Nullable
        public String fiberSpares;

        // Impact drones / cruise missile
        @Nullable
        public Double shrapnelDamage;
        @Nullable
        public Double shrapnelRadius;
        @Nullable
        public Double grenadeBlastBonus;
        @Nullable
        public Double grenadeShrapnelDamage;

        // Ramp-launched aircraft / munitions
        @Nullable
        public Double defaultCruiseAltitude;
        @Nullable
        public Double minLoiterAltitude;
        @Nullable
        public Double minLoiterRadius;
        @Nullable
        public Double agility;
        @Nullable
        public Double pitchAgility;
        @Nullable
        public Integer flareCapacity;

        // Focus / dual-mode aircraft
        @Nullable
        public Double modeSwitchSeconds;
        @Nullable
        public Double focusSpeed;

        // Boostable vehicles
        @Nullable
        public Double boostSpeedMultiplier;
        @Nullable
        public Double boostFuelMultiplier;

        // Cargo plane wreck
        @Nullable
        public Double wreckHealth;
        @Nullable
        public Double wreckDespawnMinutes;

        // Recon tracking & lock-on
        @Nullable
        public Boolean trackingDotsEnabled;
        @Nullable
        public Double trackingRange;
        @Nullable
        public Double trackingIntervalSeconds;
        @Nullable
        public Boolean trackingNeedsPilot;
        @Nullable
        public Boolean trackingDotsForAllies;
        @Nullable
        public LockOnStats lockOn;

        // Cruise missile
        @Nullable
        public Double ignitionSeconds;
        @Nullable
        public Double liftoffSeconds;
        @Nullable
        public Double slowClimbSeconds;
        @Nullable
        public Double fastClimbSeconds;
        @Nullable
        public Double liftoffSpeed;
        @Nullable
        public Double slowClimbSpeed;
        @Nullable
        public Double fastClimbSpeed;
        @Nullable
        public Double strikeRange;
        @Nullable
        public Double strikeHoldSeconds;
        @Nullable
        public Double strikeAltitude;
        @Nullable
        public Double steerConeDegrees;
        @Nullable
        public Double steerRateDegrees;
        @Nullable
        public Double fuelBlastPower;
        @Nullable
        public Double strikeAlertRadius;

        // Per-weapon capacity and cooldowns, keyed by WeaponType.key()
        @Nullable
        public Map<String, WeaponStats> weapons;
    }

    /** Most crates a cargo bay can be set to hold: its screen addresses their buttons with one byte. */
    public static final int MAX_CRATES = 32;

    private static final Gson GSON = new Gson();

    private transient String id;
    private Traits traits;
    private Stats stats;

    /** Parses and validates one type file. Gson's {@code fromJson(Reader)} is lenient, so {@code //} comments are allowed. */
    public static VehicleType parse(String id, Reader reader) {
        VehicleType type;
        try {
            type = GSON.fromJson(reader, VehicleType.class);
        } catch (JsonParseException e) {
            throw new IllegalArgumentException("Vehicle type '" + id + "': malformed JSON: " + e.getMessage(), e);
        }
        if (type == null) {
            throw new IllegalArgumentException("Vehicle type '" + id + "': file is empty");
        }
        type.id = id;
        type.validate();
        return type;
    }

    /** Recursive view of all numeric stats under {@code stats}, keyed by dotted path (e.g. {@code weapons.rocket_pod.cooldownTicks}). */
    public Map<String, Number> numericStats() {
        Map<String, Number> out = new LinkedHashMap<>();
        collectStats(GSON.toJsonTree(stats).getAsJsonObject(), "", out, true);
        return out;
    }

    /** Recursive view of all primitive stats (numbers, booleans, strings) under {@code stats}, keyed by dotted path. */
    public Map<String, Object> allStats() {
        Map<String, Object> out = new LinkedHashMap<>();
        collectStats(GSON.toJsonTree(stats).getAsJsonObject(), "", out, false);
        return out;
    }

    private static <V> void collectStats(JsonObject obj, String prefix, Map<String, V> out, boolean numbersOnly) {
        for (Map.Entry<String, JsonElement> entry : obj.entrySet()) {
            String key = prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey();
            JsonElement value = entry.getValue();
            if (value == null || value.isJsonNull()) {
                continue;
            }
            if (value.isJsonObject()) {
                collectStats(value.getAsJsonObject(), key, out, numbersOnly);
            } else if (value.isJsonPrimitive()) {
                JsonPrimitive primitive = value.getAsJsonPrimitive();
                if (primitive.isNumber()) {
                    @SuppressWarnings("unchecked")
                    V cast = (V) primitive.getAsNumber();
                    out.put(key, cast);
                } else if (!numbersOnly && primitive.isBoolean()) {
                    @SuppressWarnings("unchecked")
                    V cast = (V) Boolean.valueOf(primitive.getAsBoolean());
                    out.put(key, cast);
                } else if (!numbersOnly && primitive.isString()) {
                    @SuppressWarnings("unchecked")
                    V cast = (V) primitive.getAsString();
                    out.put(key, cast);
                }
            }
        }
    }

    /** A copy with some numeric stats replaced (dotted keys supported), re-validated. */
    public VehicleType withStats(Map<String, Number> overrides) {
        Map<String, Object> widened = new LinkedHashMap<>(overrides);
        return withStatOverrides(widened);
    }

    /** A copy with primitive stats replaced (dotted keys supported), type-checked against existing JSON and re-validated. */
    public VehicleType withStatOverrides(Map<String, Object> overrides) {
        JsonObject root = GSON.toJsonTree(this).getAsJsonObject();
        JsonObject statsObj = root.getAsJsonObject("stats");
        for (Map.Entry<String, Object> override : overrides.entrySet()) {
            applyOverride(statsObj, override.getKey(), override.getValue());
        }
        return parse(id, new StringReader(root.toString()));
    }

    private void applyOverride(JsonObject statsObj, String dottedKey, Object value) {
        String[] parts = dottedKey.split("\\.");
        JsonObject current = statsObj;
        for (int i = 0; i < parts.length - 1; i++) {
            JsonElement next = current.get(parts[i]);
            if (next == null || !next.isJsonObject()) {
                throw new IllegalArgumentException("Vehicle type '" + id + "': '" + dottedKey + "' is not a tunable stat");
            }
            current = next.getAsJsonObject();
        }
        String leaf = parts[parts.length - 1];
        JsonElement existing = current.get(leaf);
        if (existing == null || !existing.isJsonPrimitive()) {
            throw new IllegalArgumentException("Vehicle type '" + id + "': '" + dottedKey + "' is not a tunable stat");
        }
        JsonPrimitive prim = existing.getAsJsonPrimitive();
        if (prim.isNumber() && value instanceof Number) {
            current.addProperty(leaf, (Number) value);
        } else if (prim.isBoolean() && value instanceof Boolean) {
            current.addProperty(leaf, (Boolean) value);
        } else if (prim.isString() && value instanceof String) {
            current.addProperty(leaf, (String) value);
        } else {
            throw new IllegalArgumentException("Vehicle type '" + id + "': invalid type for stat '" + dottedKey + "'");
        }
    }

    /** Serialized form for syncing to clients; {@link #parse} reads it back (the ID travels separately). */
    public String toJson() {
        return GSON.toJson(this);
    }

    private void validate() {
        require(traits != null, "missing 'traits' block");
        require(stats != null, "missing 'stats' block");
        require(traits.category != null, "missing or unknown 'traits.category'");
        require(traits.hud != null && traits.hud.flight != null && !traits.hud.flight.isEmpty(),
                "missing 'traits.hud.flight'");
        require(traits.focus == null || (traits.hud.focus != null && !traits.hud.focus.isEmpty()),
                "types with 'traits.focus' must set 'traits.hud.focus'");

        if (traits.flightModes == null) {
            traits.flightModes = new ArrayList<>();
        }
        if (traits.weapons == null) {
            traits.weapons = new ArrayList<>();
        }
        require(traits.weapons.size() <= Loadout.FLARES, "at most " + Loadout.FLARES + " offensive weapons allowed");
        Set<WeaponType> seen = new HashSet<>();
        for (int i = 0; i < traits.weapons.size(); i++) {
            WeaponType weapon = traits.weapons.get(i);
            require(weapon != null && weapon != WeaponType.NONE, "invalid weapon in 'traits.weapons'");
            require(weapon != WeaponType.FLARE_POD, "flares go in 'stats.flareCapacity', not 'traits.weapons'");
            require(seen.add(weapon), "duplicate weapon '" + weapon + "' in 'traits.weapons'");
            require(weapon != WeaponType.CARGO_BAY || i == 0, "a cargo bay must be the primary weapon (index 0)");
            WeaponStats wStats = stats.weapons == null ? null : stats.weapons.get(weapon.key());
            require(wStats != null && wStats.capacity > 0,
                    "weapon '" + weapon.key() + "' needs 'stats.weapons." + weapon.key() + ".capacity' > 0");
            if (weapon == WeaponType.CARGO_BAY) {
                require(wStats.capacity <= MAX_CRATES, "a cargo bay's capacity must be in 1.." + MAX_CRATES);
                require(wStats.dropIntervalTicks == null || wStats.dropIntervalTicks > 0,
                        "cargo bay 'dropIntervalTicks' must be > 0");
            } else if (weapon == WeaponType.BOMB_BAY) {
                require(positive(wStats.smallCooldownTicks) && positive(wStats.mediumCooldownTicks) && positive(wStats.largeCooldownTicks)
                                && positive(wStats.smallCarpetIntervalTicks) && positive(wStats.mediumCarpetIntervalTicks)
                                && positive(wStats.largeCarpetIntervalTicks),
                        "bomb_bay needs positive per-size cooldownTicks and carpetIntervalTicks");
            } else {
                require(positive(wStats.cooldownTicks),
                        "weapon '" + weapon.key() + "' needs positive 'cooldownTicks'");
            }
        }

        require(stats.maxSpeed > 0, "'stats.maxSpeed' must be > 0");
        require(stats.acceleration > 0, "'stats.acceleration' must be > 0");
        require(stats.batteryOrFuelCapacity > 0, "'stats.batteryOrFuelCapacity' must be > 0");
        require(stats.drainRatePerTick >= 0, "'stats.drainRatePerTick' must be >= 0");
        require(stats.blastPower >= 0, "'stats.blastPower' must be >= 0");
        require(stats.maxHP > 0, "'stats.maxHP' must be > 0");
        require(stats.motorSoundRange >= 0, "'stats.motorSoundRange' must be >= 0");
        require(stats.hitboxWidth >= 0.1 && stats.hitboxWidth <= 4, "'stats.hitboxWidth' must be in 0.1..4");
        require(stats.hitboxHeight >= 0.1 && stats.hitboxHeight <= 8, "'stats.hitboxHeight' must be in 0.1..8");
        require(stats.payloadCapacity == null || stats.payloadCapacity >= 0, "'stats.payloadCapacity' must be >= 0");
        require(stats.fiberLength == null || stats.fiberLength >= 0, "'stats.fiberLength' must be >= 0");
        require(stats.agility == null || stats.agility > 0, "'stats.agility' must be > 0");
        require(stats.pitchAgility == null || stats.pitchAgility > 0, "'stats.pitchAgility' must be > 0");
        require(stats.minLoiterAltitude == null || stats.minLoiterAltitude >= 0, "'stats.minLoiterAltitude' must be >= 0");
        require(stats.minLoiterRadius == null || stats.minLoiterRadius >= 0, "'stats.minLoiterRadius' must be >= 0");
        require(stats.flareCapacity == null || stats.flareCapacity >= 0, "'stats.flareCapacity' must be >= 0");
        require(getFlareCapacity() == 0 || traits.category.isRampLaunched(), "only ramp-launched types can carry flares");
        require(stats.modeSwitchSeconds == null || stats.modeSwitchSeconds >= 0, "'stats.modeSwitchSeconds' must be >= 0");
        require(stats.focusSpeed == null || stats.focusSpeed > 0, "'stats.focusSpeed' must be > 0");
        require(stats.boostSpeedMultiplier == null || stats.boostSpeedMultiplier >= 1, "'stats.boostSpeedMultiplier' must be >= 1");
        require(stats.boostFuelMultiplier == null || stats.boostFuelMultiplier >= 1, "'stats.boostFuelMultiplier' must be >= 1");
        require(stats.shrapnelDamage == null || stats.shrapnelDamage >= 0, "'stats.shrapnelDamage' must be >= 0");
        require(stats.shrapnelRadius == null || stats.shrapnelRadius >= 0, "'stats.shrapnelRadius' must be >= 0");
        require(stats.grenadeBlastBonus == null || stats.grenadeBlastBonus >= 0, "'stats.grenadeBlastBonus' must be >= 0");
        require(stats.grenadeShrapnelDamage == null || stats.grenadeShrapnelDamage >= 0, "'stats.grenadeShrapnelDamage' must be >= 0");
        require(stats.wreckHealth == null || stats.wreckHealth > 0, "'stats.wreckHealth' must be > 0");
        require(stats.wreckDespawnMinutes == null || stats.wreckDespawnMinutes >= 0, "'stats.wreckDespawnMinutes' must be >= 0");
        require(stats.steerConeDegrees == null || (stats.steerConeDegrees >= 0 && stats.steerConeDegrees <= 60),
                "'stats.steerConeDegrees' must be in 0..60");
        require(stats.strikeRange == null || stats.strikeRange > 0, "'stats.strikeRange' must be > 0");
        require(stats.strikeAltitude == null || stats.strikeAltitude > 0, "'stats.strikeAltitude' must be > 0");
        require(stats.fuelBlastPower == null || stats.fuelBlastPower >= 0, "'stats.fuelBlastPower' must be >= 0");
        if (traits.sound != null) {
            traits.sound.validate(this);
        }

        if (traits.category == Category.DRONE) {
            require(traits.control == Control.TILT, "hand-flown drones need 'traits.control' TILT");
            require(!traits.flightModes.isEmpty(), "hand-flown drones need at least one entry in 'traits.flightModes'");
            require(!traits.planner, "hand-flown drones cannot use the mission planner");
            require(getSignalRange() > 0 || getFiberLength() > 0, "hand-flown drones need 'signalRange' or 'fiberLength' > 0");
            require(getPayloadCapacity() == 0 || traits.payload != null, "hand-flown drones with payload slots need 'traits.payload'");
        } else if (traits.category.isRampLaunched()) {
            require(traits.control == Control.STICK || traits.control == Control.DESIGNATE,
                    "ramp-launched types need 'traits.control' STICK or DESIGNATE");
            require(getDefaultCruiseAltitude() > 0, "ramp-launched types need 'stats.defaultCruiseAltitude' > 0");
            require(traits.category == Category.MUNITION ? traits.impactDetonates : !traits.impactDetonates,
                    "MUNITION types must set 'impactDetonates' true; PLANE types must leave it false");
            require(traits.focus == null || traits.control == Control.STICK,
                    "only STICK aircraft may have a 'traits.focus' mode");
        } else {
            require(traits.control == null, "cruise missiles have no live 'traits.control'");
            require(!traits.planner, "cruise missiles cannot use the mission planner");
            require(traits.armed && traits.impactDetonates && traits.weapons.isEmpty() && getPayloadCapacity() == 0,
                    "cruise missiles are armed, detonate on impact and carry no weapon or payload");
        }
        if (!traits.armed) {
            require(!traits.impactDetonates && traits.weapons.isEmpty() && getPayloadCapacity() == 0,
                    "unarmed types can't detonate on impact or carry a weapon or payload");
        }
    }

    private static boolean positive(@Nullable Double value) {
        return value != null && value > 0;
    }

    private void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException("Vehicle type '" + id + "': " + message);
        }
    }

    // ---- Traits ----

    public String getId() {
        return id;
    }

    public Traits getTraits() {
        return traits;
    }

    public Stats getStats() {
        return stats;
    }

    public Category getCategory() {
        return traits.category;
    }

    @Nullable
    public Control getControl() {
        return traits.control;
    }

    public List<HandFlownFlight.Mode> getFlightModes() {
        return Collections.unmodifiableList(traits.flightModes);
    }

    public boolean hasPlanner() {
        return traits.planner;
    }

    @Nullable
    public Focus getFocus() {
        return traits.focus;
    }

    public Hud getHud() {
        return traits.hud;
    }

    public boolean hasDualModes() {
        return traits.focus != null;
    }

    public boolean defaultSecondaryOnAutoLaunch() {
        return traits.focus != null;
    }

    public String primaryModeKey() {
        return "flight";
    }

    public String secondaryModeKey() {
        if (traits.focus == Focus.GUNNER) {
            return "gunner";
        }
        if (traits.focus == Focus.SCAN) {
            return "scan";
        }
        if (stationOf(WeaponType.BOMB_BAY) >= 0) {
            return "bombsight";
        }
        return "drop_sight";
    }

    @Nullable
    public PayloadKind getPayload() {
        return traits.payload;
    }

    public boolean isImpactDetonates() {
        return traits.impactDetonates;
    }

    public boolean hasAfterburner() {
        return traits.afterburner;
    }

    public boolean isHeavyRunway() {
        return traits.heavyRunway;
    }

    public boolean isSensor() {
        return traits.sensor;
    }

    public boolean isArmed() {
        return traits.armed;
    }

    @Nullable
    public Sound getSound() {
        return traits.sound;
    }

    public WeaponType getWeaponType() {
        return getWeapon(0);
    }

    public WeaponType getWeapon(int station) {
        if (station == Loadout.FLARES) {
            return getFlareCapacity() > 0 ? WeaponType.FLARE_POD : WeaponType.NONE;
        }
        if (station >= 0 && station < traits.weapons.size()) {
            return traits.weapons.get(station);
        }
        return WeaponType.NONE;
    }

    public int stationOf(WeaponType weapon) {
        for (int station = 0; station < Loadout.STATIONS; station++) {
            if (weapon != WeaponType.NONE && getWeapon(station) == weapon) {
                return station;
            }
        }
        return -1;
    }

    public boolean isBomber() {
        return stationOf(WeaponType.BOMB_BAY) >= 0;
    }

    public int dropBayStation() {
        return Math.max(stationOf(WeaponType.BOMB_BAY), stationOf(WeaponType.CARGO_BAY));
    }

    public boolean hasDropBay() {
        return dropBayStation() >= 0;
    }

    // ---- Stats ----

    public double getMaxSpeed() {
        return stats.maxSpeed;
    }

    public double getAcceleration() {
        return stats.acceleration;
    }

    public double getBatteryOrFuelCapacity() {
        return stats.batteryOrFuelCapacity;
    }

    public double getDrainRatePerTick() {
        return stats.drainRatePerTick;
    }

    public float getBlastPower() {
        return stats.blastPower;
    }

    public float getMaxHP() {
        return stats.maxHP;
    }

    public double getMotorSoundRange() {
        return stats.motorSoundRange;
    }

    public float getHitboxWidth() {
        return (float) stats.hitboxWidth;
    }

    public float getHitboxHeight() {
        return (float) stats.hitboxHeight;
    }

    public boolean isAffectedByEmp() {
        return stats.affectedByEmp;
    }

    public boolean isRadarImmune() {
        return stats.radarImmunity;
    }

    public int getPayloadCapacity() {
        if (stats.payloadCapacity != null) {
            return stats.payloadCapacity;
        }
        return getStationCapacity(0);
    }

    public double getSignalRange() {
        return stats.signalRange != null ? stats.signalRange : 0;
    }

    public double getFiberLength() {
        return stats.fiberLength != null ? stats.fiberLength : 0;
    }

    public boolean isFiberOptic() {
        return getFiberLength() > 0;
    }

    public double getFiberLingerSeconds() {
        return stats.fiberLingerSeconds != null ? stats.fiberLingerSeconds : 60.0;
    }

    public double getFiberViewRange() {
        return stats.fiberViewRange != null ? stats.fiberViewRange : 64.0;
    }

    public String getFiberSpares() {
        return stats.fiberSpares != null ? stats.fiberSpares : "team";
    }

    public double getShrapnelDamage() {
        return stats.shrapnelDamage != null ? stats.shrapnelDamage : 0;
    }

    public double getShrapnelRadius() {
        return stats.shrapnelRadius != null ? stats.shrapnelRadius : 0;
    }

    public double getGrenadeBlastBonus() {
        return stats.grenadeBlastBonus != null ? stats.grenadeBlastBonus : 0;
    }

    public double getGrenadeShrapnelDamage() {
        return stats.grenadeShrapnelDamage != null ? stats.grenadeShrapnelDamage : 0;
    }

    public double getDefaultCruiseAltitude() {
        return stats.defaultCruiseAltitude != null ? stats.defaultCruiseAltitude : 0;
    }

    public double getMinLoiterAltitude() {
        return stats.minLoiterAltitude != null ? stats.minLoiterAltitude : 0;
    }

    public double getMinLoiterRadius() {
        return stats.minLoiterRadius != null ? stats.minLoiterRadius : 0;
    }

    public double getAgility() {
        return stats.agility != null ? stats.agility : 1.0;
    }

    public double getPitchAgility() {
        return stats.pitchAgility != null ? stats.pitchAgility : 1.0;
    }

    public int getFlareCapacity() {
        return stats.flareCapacity != null ? stats.flareCapacity : 0;
    }

    public double getModeSwitchSeconds() {
        return stats.modeSwitchSeconds != null ? stats.modeSwitchSeconds : 0;
    }

    public double getFocusSpeed() {
        return stats.focusSpeed != null ? stats.focusSpeed : 0.5;
    }

    public boolean hasBoost() {
        return stats.boostSpeedMultiplier != null && stats.boostSpeedMultiplier > 1.0;
    }

    public double getBoostSpeedMultiplier() {
        return stats.boostSpeedMultiplier != null ? stats.boostSpeedMultiplier : 1.0;
    }

    public double getBoostFuelMultiplier() {
        return stats.boostFuelMultiplier != null ? stats.boostFuelMultiplier : 1.0;
    }

    public double getWreckHealth() {
        return stats.wreckHealth != null ? stats.wreckHealth : 100.0;
    }

    public double getWreckDespawnMinutes() {
        return stats.wreckDespawnMinutes != null ? stats.wreckDespawnMinutes : 5.0;
    }

    public boolean isTrackingDotsEnabled() {
        return Boolean.TRUE.equals(stats.trackingDotsEnabled);
    }

    public double getTrackingRange() {
        return stats.trackingRange != null ? stats.trackingRange : 192.0;
    }

    public double getTrackingIntervalSeconds() {
        return stats.trackingIntervalSeconds != null ? stats.trackingIntervalSeconds : 3.0;
    }

    public boolean isTrackingNeedsPilot() {
        return stats.trackingNeedsPilot == null || stats.trackingNeedsPilot;
    }

    public boolean isTrackingDotsForAllies() {
        return stats.trackingDotsForAllies == null || stats.trackingDotsForAllies;
    }

    public LockOnSettings getLockOnSettings() {
        return stats.lockOn != null ? stats.lockOn.toSettings() : new LockOnSettings(3.0, 30.0);
    }

    public double getIgnitionSeconds() {
        return stats.ignitionSeconds != null ? stats.ignitionSeconds : 5.0;
    }

    public double getLiftoffSeconds() {
        return stats.liftoffSeconds != null ? stats.liftoffSeconds : 4.0;
    }

    public double getSlowClimbSeconds() {
        return stats.slowClimbSeconds != null ? stats.slowClimbSeconds : 5.0;
    }

    public double getFastClimbSeconds() {
        return stats.fastClimbSeconds != null ? stats.fastClimbSeconds : 20.0;
    }

    public double getLiftoffSpeed() {
        return stats.liftoffSpeed != null ? stats.liftoffSpeed : 0.1;
    }

    public double getSlowClimbSpeed() {
        return stats.slowClimbSpeed != null ? stats.slowClimbSpeed : 0.4;
    }

    public double getFastClimbSpeed() {
        return stats.fastClimbSpeed != null ? stats.fastClimbSpeed : 1.6;
    }

    public double getStrikeRange() {
        return stats.strikeRange != null ? stats.strikeRange : 1000.0;
    }

    public double getStrikeHoldSeconds() {
        return stats.strikeHoldSeconds != null ? stats.strikeHoldSeconds : 3.0;
    }

    public double getStrikeAltitude() {
        return stats.strikeAltitude != null ? stats.strikeAltitude : 250.0;
    }

    public double getSteerConeDegrees() {
        return stats.steerConeDegrees != null ? stats.steerConeDegrees : 30.0;
    }

    public double getSteerRateDegrees() {
        return stats.steerRateDegrees != null ? stats.steerRateDegrees : 1.5;
    }

    public double getFuelBlastPower() {
        return stats.fuelBlastPower != null ? stats.fuelBlastPower : 6.0;
    }

    public double getStrikeAlertRadius() {
        return stats.strikeAlertRadius != null ? stats.strikeAlertRadius : 128.0;
    }

    @Nullable
    public WeaponStats getWeaponStats(WeaponType weapon) {
        if (stats.weapons == null || weapon == WeaponType.NONE || weapon == WeaponType.FLARE_POD) {
            return null;
        }
        return stats.weapons.get(weapon.key());
    }

    public int getStationCapacity(int station) {
        if (station == Loadout.FLARES) {
            return getFlareCapacity();
        }
        WeaponType weapon = getWeapon(station);
        WeaponStats wStats = getWeaponStats(weapon);
        return wStats != null ? wStats.capacity : 0;
    }

    public int getCrateCapacity() {
        return getWeapon(0) == WeaponType.CARGO_BAY ? getStationCapacity(0) : 0;
    }

    public double getWeaponCooldownTicks(int station, Loadout loadout) {
        WeaponType weapon = getWeapon(station);
        WeaponStats wStats = getWeaponStats(weapon);
        if (wStats == null) {
            return 1.0;
        }
        if (weapon == WeaponType.CARGO_BAY) {
            return wStats.dropIntervalTicks != null ? wStats.dropIntervalTicks : 20.0;
        }
        if (weapon == WeaponType.BOMB_BAY) {
            AerialBombType kind = loadout.getBombKind();
            switch (kind) {
                case MEDIUM:
                    return wStats.mediumCooldownTicks != null ? wStats.mediumCooldownTicks : 20.0;
                case LARGE:
                    return wStats.largeCooldownTicks != null ? wStats.largeCooldownTicks : 40.0;
                default:
                    return wStats.smallCooldownTicks != null ? wStats.smallCooldownTicks : 5.0;
            }
        }
        return wStats.cooldownTicks != null ? wStats.cooldownTicks : 1.0;
    }

    public double getCarpetIntervalTicks(Loadout loadout) {
        if (getCrateCapacity() > 0) {
            WeaponStats cargo = getWeaponStats(WeaponType.CARGO_BAY);
            return cargo != null && cargo.dropIntervalTicks != null ? cargo.dropIntervalTicks : 20.0;
        }
        WeaponStats bay = getWeaponStats(WeaponType.BOMB_BAY);
        if (bay == null) {
            return 10.0;
        }
        switch (loadout.getBombKind()) {
            case MEDIUM:
                return bay.mediumCarpetIntervalTicks != null ? bay.mediumCarpetIntervalTicks : 10.0;
            case LARGE:
                return bay.largeCarpetIntervalTicks != null ? bay.largeCarpetIntervalTicks : 20.0;
            default:
                return bay.smallCarpetIntervalTicks != null ? bay.smallCarpetIntervalTicks : 4.0;
        }
    }

    /**
     * Engine sound: loops under {@code combat_drones:}, one per distance band (close, mid, far), each owning the
     * stretch of {@code motorSoundRange} up to its {@code until} (a fraction, the last one 1). Optional {@code dive}
     * loop swells in a steep fast dive, and the one-shot {@code terminal} plays just before impact.
     */
    public static final class Sound {
        private double crossfade = 0.2;
        private double volume = 1;
        private Band[] bands;
        private String dive;
        private String terminal;

        public static Sound single(String event) {
            Sound sound = new Sound();
            sound.crossfade = 0;
            sound.bands = new Band[]{new Band(event, 1)};
            return sound;
        }

        private void validate(VehicleType type) {
            type.require(bands != null && bands.length > 0, "'sound' needs at least one band");
            double previous = 0;
            double narrowest = 1;
            for (Band band : bands) {
                type.require(band != null && band.event != null && !band.event.isEmpty(), "every sound band needs an 'event'");
                type.require(band.until > previous && band.until <= 1, "sound band 'until' values must increase within 0..1");
                narrowest = Math.min(narrowest, band.until - previous);
                previous = band.until;
            }
            type.require(previous == 1, "the last sound band must reach 'until' 1");
            type.require(crossfade >= 0 && crossfade <= narrowest, "sound 'crossfade' must be in 0..(narrowest band)");
            type.require(volume > 0 && volume <= 1, "sound 'volume' must be in (0, 1]");
        }

        public double getCrossfade() {
            return crossfade;
        }

        public double getVolume() {
            return volume;
        }

        public String[] getEvents() {
            String[] events = new String[bands.length];
            for (int index = 0; index < bands.length; index++) {
                events[index] = bands[index].event;
            }
            return events;
        }

        public double[] getUntils() {
            double[] untils = new double[bands.length];
            for (int index = 0; index < bands.length; index++) {
                untils[index] = bands[index].until;
            }
            return untils;
        }

        @Nullable
        public String getDive() {
            return dive;
        }

        @Nullable
        public String getTerminal() {
            return terminal;
        }
    }

    private static final class Band {
        private String event;
        private double until;

        private Band(String event, double until) {
            this.event = event;
            this.until = until;
        }
    }
}
