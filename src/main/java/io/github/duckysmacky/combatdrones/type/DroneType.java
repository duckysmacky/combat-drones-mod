package io.github.duckysmacky.combatdrones.type;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import javax.annotation.Nullable;
import java.io.Reader;
import java.io.StringReader;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One drone/munition "model", loaded from {@code drone_types/<id>.json}. Every roster variant is an
 * instance of this, not a subclass. Kept free of Minecraft classes so it can be unit-tested.
 */
public final class DroneType {
    /** Hand-flown multirotors, ramp-launched fixed-wing units, or missiles launched straight up from a pad. */
    public enum Category { HAND_FLOWN, RAMP_AUTOPILOT, VERTICAL_STRIKE }

    /** Which {@code [state.*]} switch a type answers to: planes, drones, munitions or missiles. */
    public enum Kind { PLANE, DRONE, MUNITION, MISSILE }

    /**
     * How the drone is flown. Hand-flown: FPV (acro/angle/hover quad) or DJI (stabilized velocity control).
     * Ramp-launched (manual takeover from the Mission Planner): STICK, CLICK_DESIGNATE, GUNNER (the autopilot flies, the
     * player aims and fires the weapons from a gimbal camera) or GIMBAL_OBSERVE.
     * Vertical strike: MISSILE (the dive is steered from the Missile Control Tablet within a cone around straight down).
     */
    public enum ControlScheme {
        FPV, DJI, STICK, CLICK_DESIGNATE, GUNNER, GIMBAL_OBSERVE, MISSILE;

        public boolean isHandFlown() {
            return this == FPV || this == DJI;
        }

        /** Ramp-launched schemes that allow "Take control". */
        public boolean isFlyable() {
            return this == STICK || this == CLICK_DESIGNATE || this == GUNNER || this == GIMBAL_OBSERVE;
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

        /** Countermeasure stations fire on their own key rather than entering the offensive weapon cycle. */
        public boolean isCountermeasure() {
            return this == FLARE_POD;
        }
    }

    /** What a hand-flown drone's payload slots hold: grenades boost a racer's impact blast, bombs are dropped. */
    public enum PayloadKind { GRENADE, BOMB }

    /** Most crates a cargo bay can be set to hold: its screen addresses their buttons with one byte. */
    public static final int MAX_CRATES = 32;

    private static final Gson GSON = new Gson();

    private transient String id;

    private Category category;
    /** Blocks per tick. */
    private double maxSpeed;
    /** Blocks per tick², at full throttle. */
    private double acceleration;
    /** Battery (hand-flown, with a Standard pack) or fuel (ramp-launched) units. */
    private double batteryOrFuelCapacity;
    /** Units drained per tick at full throttle. */
    private double drainRatePerTick;
    /** Explosion strength, same scale as vanilla (TNT = 4). 0 = no blast. */
    private float blastPower;
    /** Payload items the drone can carry. 0 = no payload slot. */
    private int payloadCapacity;
    /** Hand-flown only, when payloadCapacity > 0: what goes in the slots. */
    private PayloadKind payload;
    private float maxHP;
    /** Hand-flown only: blocks from the pilot before the link drops. Not used by fiber-optic types. */
    private double signalRange;
    /** Hand-flown only: blocks of glass fiber on the spool. Above 0 it flies over the fiber instead of a radio link. */
    private double fiberLength;
    /** Hand-flown only: the pack size this airframe is designed around (shown in its tooltip). */
    private BatteryPack defaultBattery;
    /** Blocks from which the motor can be heard. Drones are meant to be loud: hearing one is the counterplay. */
    private double motorSoundRange = 64;
    /** Collision box (blocks): the fuselage core, not the wingtips. What gets hit, so it's a balance stat too. */
    private double hitboxWidth = 0.6;
    private double hitboxHeight = 0.3;
    /** Engine sound heard by others (and by everyone for ramp units), banded over {@code motorSoundRange}. Null = silent. */
    private Sound sound;
    /** Ramp-launched only: blocks above the launch point. */
    private double defaultCruiseAltitude;
    /** Ramp-launched only: lowest orbit height (blocks above the launch point) and radius a Loiter is flown at. */
    private double minLoiterAltitude;
    private double minLoiterRadius;
    /** Ramp-launched only: multiplies roll, pitch and turn rates (1 = plane-like, higher = rocket-like). */
    private double agility = 1.0;
    /** Ramp-launched only: multiplies the pitch rate on top of agility (snappier climbs and dives). */
    private double pitchAgility = 1.0;
    /** Input mapping: FPV/DJI for hand-flown types, the Mission Planner takeover scheme for ramp-launched ones. */
    private ControlScheme controlScheme;
    private WeaponType weaponType = WeaponType.NONE;
    /** Optional second weapon station (the gunship's rocket rack), switched to in flight; its own magazine. */
    private WeaponType secondaryWeapon = WeaponType.NONE;
    /** Rounds (or rocket bay units) the secondary station holds. */
    private int secondaryCapacity;
    /** Optional third weapon station (the gunship's howitzer) and the rounds it holds. */
    private WeaponType tertiaryWeapon = WeaponType.NONE;
    private int tertiaryCapacity;
    /** Flare Cartridges the countermeasure dispenser holds (its own station, see {@link Loadout#FLARES}); 0 = none. */
    private int flareCapacity;
    /** Ticks between rockets for this type's rocket pod; 0 = the global [weapons] rocketCooldownTicks. */
    private double rocketCooldownTicks;
    /** Detonates on any collision (racer family). */
    private boolean impactDetonates;
    /** Jet aircraft equipped with an afterburner: may hold boost (Space) for a burst of speed at higher fuel burn. */
    private boolean afterburner;
    /** Planes too big for the Light Runway: they take off from and land on a Heavy Runway. */
    private boolean heavyRunway;
    private boolean radarStealth;
    /** False for the recon UAV: no warhead or weapon, never dives or strikes (a crash can still set off its fuel). */
    private boolean armed = true;
    /**
     * Carries a detection sensor (recon): its camera locks targets. Ramp units also sweep for enemies (tracking dots);
     * hand-flown ones only lock on. Lock-on settings: [uav] for ramp units, the type's own [<id>] table for hand-flown.
     */
    private boolean sensor;

    /** Parses and validates one type file. Gson's {@code fromJson(Reader)} is lenient, so {@code //} comments are allowed. */
    public static DroneType parse(String id, Reader reader) {
        DroneType type;
        try {
            type = GSON.fromJson(reader, DroneType.class);
        } catch (JsonParseException e) {
            throw new IllegalArgumentException("Drone type '" + id + "': malformed JSON: " + e.getMessage(), e);
        }
        if (type == null) {
            throw new IllegalArgumentException("Drone type '" + id + "': file is empty");
        }
        type.id = id;
        type.validate();
        return type;
    }

    /**
     * The balance numbers a server admin may tune in the config, in declaration order. Stats that don't apply to
     * this category are left out (signal range is hand-flown only, cruise altitude ramp-launched only).
     */
    public Map<String, Number> numericStats() {
        Map<String, Number> stats = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : GSON.toJsonTree(this).getAsJsonObject().entrySet()) {
            JsonElement value = entry.getValue();
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
                continue;
            }
            String name = entry.getKey();
            if ((name.equals("signalRange") && (category != Category.HAND_FLOWN || isFiberOptic()))
                    || (name.equals("fiberLength") && !isFiberOptic())
                    || ((name.equals("defaultCruiseAltitude") || name.equals("agility") || name.equals("pitchAgility")
                            || name.equals("minLoiterAltitude") || name.equals("minLoiterRadius"))
                            && category != Category.RAMP_AUTOPILOT)
                    || (name.equals("secondaryCapacity") && secondaryWeapon == WeaponType.NONE)
                    || (name.equals("tertiaryCapacity") && tertiaryWeapon == WeaponType.NONE)
                    || (name.equals("flareCapacity") && category != Category.RAMP_AUTOPILOT)
                    || (name.equals("rocketCooldownTicks") && stationOf(WeaponType.ROCKET_POD) < 0)) {
                continue;
            }
            stats.put(name, value.getAsNumber());
        }
        return stats;
    }

    /** A copy with some numeric stats replaced, re-validated. Unknown or non-numeric stat names are rejected. */
    public DroneType withStats(Map<String, Number> overrides) {
        JsonObject json = GSON.toJsonTree(this).getAsJsonObject();
        for (Map.Entry<String, Number> override : overrides.entrySet()) {
            JsonElement current = json.get(override.getKey());
            if (current == null || !current.isJsonPrimitive() || !current.getAsJsonPrimitive().isNumber()) {
                throw new IllegalArgumentException("Drone type '" + id + "': '" + override.getKey() + "' is not a tunable stat");
            }
            json.addProperty(override.getKey(), override.getValue());
        }
        return parse(id, new StringReader(json.toString()));
    }

    /** Serialized form for syncing to clients; {@link #parse} reads it back (the ID travels separately). */
    public String toJson() {
        return GSON.toJson(this);
    }

    private void validate() {
        // Unknown enum names deserialize to null, so these also catch typos
        require(category != null, "missing or unknown 'category'");
        require(weaponType != null, "unknown 'weaponType'");
        require(secondaryWeapon != null, "unknown 'secondaryWeapon'");
        require(rocketCooldownTicks >= 0, "'rocketCooldownTicks' must be >= 0");
        require(tertiaryWeapon != null, "unknown 'tertiaryWeapon'");
        require(secondaryWeapon == WeaponType.NONE || (secondaryCapacity > 0 && secondaryWeapon != weaponType && weaponType != WeaponType.NONE),
                "a 'secondaryWeapon' needs 'secondaryCapacity' > 0, a primary weapon, and must differ from it");
        require(tertiaryWeapon == WeaponType.NONE || (tertiaryCapacity > 0 && secondaryWeapon != WeaponType.NONE
                        && tertiaryWeapon != weaponType && tertiaryWeapon != secondaryWeapon),
                "a 'tertiaryWeapon' needs 'tertiaryCapacity' > 0, a secondary weapon, and must differ from both");
        require(weaponType != WeaponType.FLARE_POD && secondaryWeapon != WeaponType.FLARE_POD && tertiaryWeapon != WeaponType.FLARE_POD,
                "flares go in 'flareCapacity', not a weapon station");
        require(secondaryWeapon != WeaponType.CARGO_BAY && tertiaryWeapon != WeaponType.CARGO_BAY, "a cargo bay is always the primary 'weaponType'");
        require(weaponType != WeaponType.CARGO_BAY || (payloadCapacity >= 1 && payloadCapacity <= MAX_CRATES),
                "a cargo bay's 'payloadCapacity' must be in 1.." + MAX_CRATES);
        require(flareCapacity >= 0, "'flareCapacity' must be >= 0");
        require(flareCapacity == 0 || category == Category.RAMP_AUTOPILOT, "only ramp-launched types can carry flares");
        require(maxSpeed > 0, "'maxSpeed' must be > 0");
        require(acceleration > 0, "'acceleration' must be > 0");
        require(batteryOrFuelCapacity > 0, "'batteryOrFuelCapacity' must be > 0");
        require(drainRatePerTick >= 0, "'drainRatePerTick' must be >= 0");
        require(blastPower >= 0, "'blastPower' must be >= 0");
        require(payloadCapacity >= 0, "'payloadCapacity' must be >= 0");
        require(fiberLength >= 0, "'fiberLength' must be >= 0");
        require(maxHP > 0, "'maxHP' must be > 0");
        require(motorSoundRange >= 0, "'motorSoundRange' must be >= 0");
        if (sound != null) {
            sound.validate(this);
        }
        require(agility > 0, "'agility' must be > 0");
        require(pitchAgility > 0, "'pitchAgility' must be > 0");
        require(minLoiterAltitude >= 0 && minLoiterRadius >= 0, "'minLoiterAltitude' and 'minLoiterRadius' must be >= 0");
        require(hitboxWidth >= 0.1 && hitboxWidth <= 4, "'hitboxWidth' must be in 0.1..4");
        require(hitboxHeight >= 0.1 && hitboxHeight <= 8, "'hitboxHeight' must be in 0.1..8");
        if (category == Category.HAND_FLOWN) {
            require(signalRange > 0 || fiberLength > 0, "hand-flown types need 'signalRange' or 'fiberLength' > 0");
            require(defaultBattery != null, "hand-flown types need a valid 'defaultBattery' (LIGHT, STANDARD or HEAVY)");
            require(controlScheme != null && controlScheme.isHandFlown(), "hand-flown types need 'controlScheme' FPV or DJI");
            require(payloadCapacity == 0 || payload != null, "hand-flown types with payload slots need 'payload' GRENADE or BOMB");
        } else if (category == Category.RAMP_AUTOPILOT) {
            require(controlScheme != null && !controlScheme.isHandFlown() && controlScheme != ControlScheme.MISSILE,
                    "ramp-launched types need 'controlScheme' STICK, CLICK_DESIGNATE, GUNNER or GIMBAL_OBSERVE");
            require(defaultCruiseAltitude > 0, "ramp-launched types need 'defaultCruiseAltitude' > 0");
        } else {
            require(controlScheme == ControlScheme.MISSILE, "vertical strike types need 'controlScheme' MISSILE");
            require(armed && impactDetonates && weaponType == WeaponType.NONE && payloadCapacity == 0,
                    "vertical strike types are armed, detonate on impact and carry no weapon or payload");
        }
        if (!armed) {
            // blastPower is allowed: it's the fuel going up in a crash, not a warhead
            require(!impactDetonates && weaponType == WeaponType.NONE && secondaryWeapon == WeaponType.NONE && tertiaryWeapon == WeaponType.NONE
                    && payloadCapacity == 0, "unarmed types can't detonate on impact or carry a weapon or payload");
            require(controlScheme == null || controlScheme == ControlScheme.GIMBAL_OBSERVE, "unarmed types can only use GIMBAL_OBSERVE");
        }
    }

    private void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException("Drone type '" + id + "': " + message);
        }
    }

    public String getId() {
        return id;
    }

    public Category getCategory() {
        return category;
    }

    /** Hand-flown types are drones, the pad-launched one a missile; ramp units that detonate on impact are munitions, the rest planes. */
    public Kind getKind() {
        if (category == Category.HAND_FLOWN) {
            return Kind.DRONE;
        }
        if (category == Category.VERTICAL_STRIKE) {
            return Kind.MISSILE;
        }
        return impactDetonates ? Kind.MUNITION : Kind.PLANE;
    }

    public double getMaxSpeed() {
        return maxSpeed;
    }

    public double getAcceleration() {
        return acceleration;
    }

    public double getBatteryOrFuelCapacity() {
        return batteryOrFuelCapacity;
    }

    public double getDrainRatePerTick() {
        return drainRatePerTick;
    }

    public float getBlastPower() {
        return blastPower;
    }

    public int getPayloadCapacity() {
        return payloadCapacity;
    }

    public PayloadKind getPayload() {
        return payload;
    }

    public float getMaxHP() {
        return maxHP;
    }

    public double getSignalRange() {
        return signalRange;
    }

    public double getFiberLength() {
        return fiberLength;
    }

    public boolean isFiberOptic() {
        return fiberLength > 0;
    }

    public BatteryPack getDefaultBattery() {
        return defaultBattery;
    }

    public double getMotorSoundRange() {
        return motorSoundRange;
    }

    public double getDefaultCruiseAltitude() {
        return defaultCruiseAltitude;
    }

    public double getMinLoiterAltitude() {
        return minLoiterAltitude;
    }

    public double getMinLoiterRadius() {
        return minLoiterRadius;
    }

    public float getHitboxWidth() {
        return (float) hitboxWidth;
    }

    public float getHitboxHeight() {
        return (float) hitboxHeight;
    }

    @Nullable
    public Sound getSound() {
        return sound;
    }

    public double getAgility() {
        return agility;
    }

    public double getPitchAgility() {
        return pitchAgility;
    }

    public ControlScheme getControlScheme() {
        return controlScheme;
    }

    /** True if this airframe carries an aerial bomb bay (Stealth Bomber). */
    public boolean isBomber() {
        return stationOf(WeaponType.BOMB_BAY) >= 0;
    }

    /** The station of the bay it drops from, bombs or crates; -1 without one. */
    public int dropBayStation() {
        return Math.max(stationOf(WeaponType.BOMB_BAY), stationOf(WeaponType.CARGO_BAY));
    }

    /** Flown with a sight for dropping, by hand and at a route's drop points. */
    public boolean hasDropBay() {
        return dropBayStation() >= 0;
    }

    /** True if this aircraft supports timed dual-mode switching (primary Flight <-> secondary mission mode). */
    public boolean hasDualModes() {
        return controlScheme == ControlScheme.GUNNER || controlScheme == ControlScheme.GIMBAL_OBSERVE || hasDropBay();
    }

    /** True if autonomous "Launch" starts in secondary mode while "Launch & Fly" starts in primary Flight mode. */
    public boolean defaultSecondaryOnAutoLaunch() {
        return controlScheme == ControlScheme.GUNNER || controlScheme == ControlScheme.GIMBAL_OBSERVE || hasDropBay();
    }

    /** Translation suffix for this aircraft's primary mode (e.g. "flight"). */
    public String primaryModeKey() {
        return "flight";
    }

    /** Translation suffix for this aircraft's secondary mission mode (e.g. "gunner", "bombsight", "drop_sight", "scan"). */
    public String secondaryModeKey() {
        if (controlScheme == ControlScheme.GUNNER) {
            return "gunner";
        }
        if (stationOf(WeaponType.BOMB_BAY) >= 0) {
            return "bombsight";
        }
        if (getCrateCapacity() > 0) {
            return "drop_sight";
        }
        return "scan";
    }

    public WeaponType getWeaponType() {
        return weaponType;
    }

    public double getRocketCooldownTicks() {
        return rocketCooldownTicks;
    }

    /** The weapon on {@code station} (0 = primary, 1 = secondary, 2 = tertiary, 3 = flares), or NONE. */
    public WeaponType getWeapon(int station) {
        switch (station) {
            case 0:
                return weaponType;
            case 1:
                return secondaryWeapon;
            case 2:
                return tertiaryWeapon;
            case Loadout.FLARES:
                return flareCapacity > 0 ? WeaponType.FLARE_POD : WeaponType.NONE;
            default:
                return WeaponType.NONE;
        }
    }

    /** Rounds (or rocket bay units, for a rocket pod) {@code station} holds. */
    public int getStationCapacity(int station) {
        switch (station) {
            case 0:
                return payloadCapacity;
            case 1:
                return secondaryCapacity;
            case 2:
                return tertiaryCapacity;
            case Loadout.FLARES:
                return flareCapacity;
            default:
                return 0;
        }
    }

    /** Cargo crates its bay holds; 0 without one. */
    public int getCrateCapacity() {
        return weaponType == WeaponType.CARGO_BAY ? payloadCapacity : 0;
    }

    /** The station with {@code weapon}, or -1 if the airframe doesn't carry it. */
    public int stationOf(WeaponType weapon) {
        for (int station = 0; station < Loadout.STATIONS; station++) {
            if (weapon != WeaponType.NONE && getWeapon(station) == weapon) {
                return station;
            }
        }
        return -1;
    }

    public boolean isImpactDetonates() {
        return impactDetonates;
    }

    public boolean hasAfterburner() {
        return afterburner;
    }

    public boolean isHeavyRunway() {
        return heavyRunway;
    }

    public boolean hasRadarStealth() {
        return radarStealth;
    }

    public boolean isSensor() {
        return sensor;
    }

    public boolean isArmed() {
        return armed;
    }

    /**
     * Engine sound: loops under {@code combat_drones:}, one per distance band (close, mid, far), each owning the
     * stretch of {@code motorSoundRange} up to its {@code until} (a fraction, the last one 1). Optional {@code dive}
     * loop swells in a steep fast dive, and the one-shot {@code terminal} plays just before impact.
     */
    public static final class Sound {
        /** Width of the crossfade round each band boundary, as a fraction of the range. */
        private double crossfade = 0.2;
        /** Loudness of the whole engine (bands, dive layer), 0..1. */
        private double volume = 1;
        private Band[] bands;
        private String dive;
        private String terminal;

        /** A single loop over the whole range, at full volume (projectiles in flight). */
        public static Sound single(String event) {
            Sound sound = new Sound();
            sound.crossfade = 0;
            sound.bands = new Band[]{new Band(event, 1)};
            return sound;
        }

        private void validate(DroneType type) {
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
