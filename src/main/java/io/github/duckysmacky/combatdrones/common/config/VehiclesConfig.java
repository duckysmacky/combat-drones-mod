package io.github.duckysmacky.combatdrones.common.config;

import com.electronwill.nightconfig.core.Config;
import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.data.VehicleTypes;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Per-vehicle stats under {@code [vehicles.<id>.stats]} and per-weapon capacities/cooldowns under
 * {@code [vehicles.<id>.weapons.<weapon_id>]}. Defaults come from the bundled vehicle JSONs.
 */
public final class VehiclesConfig {
    private VehiclesConfig() {
    }

    static void load(ConfigHelper.Defaults defaults) {
        for (VehicleType type : VehicleTypes.all()) {
            applyVehicle(defaults, type);
        }
        warnUnknown(defaults.config());
    }

    static void addComments(ConfigHelper.Defaults defaults) {
        defaults.comment("vehicles", "Per-vehicle stats ([vehicles.<id>.stats]) and weapon capacity/cooldown ([vehicles.<id>.weapons.<id>]). "
                + "Defaults come from the bundled vehicle JSON files.");
    }

    private static void applyVehicle(ConfigHelper.Defaults defaults, VehicleType type) {
        String id = type.getId();
        Map<String, Object> overrides = new LinkedHashMap<>();
        for (Map.Entry<String, Object> stat : type.allStats().entrySet()) {
            String key = stat.getKey();
            String path = key.startsWith("weapons.")
                    ? "vehicles." + id + "." + key
                    : "vehicles." + id + ".stats." + key;
            Object fallback = stat.getValue();
            if (fallback instanceof Number) {
                overrides.put(key, defaults.stat(path, (Number) fallback));
            } else if (fallback instanceof Boolean) {
                overrides.put(key, defaults.get(path, (Boolean) fallback, null));
            } else if (fallback instanceof String) {
                if (key.endsWith("Spares")) {
                    overrides.put(key, defaults.choice(path, (String) fallback, ConfigHelper.SPARES, null));
                } else {
                    overrides.put(key, defaults.string(path, (String) fallback, null));
                }
            }
        }
        try {
            VehicleTypes.overrideAll(id, overrides);
        } catch (IllegalArgumentException e) {
            CombatDrones.logger.error("Invalid stats in [vehicles.{}] of {}, using bundled values: {}",
                    id, ModConfig.FILE_NAME, e.getMessage());
        }
    }

    private static void warnUnknown(Config config) {
        Config vehicles = config.get("vehicles");
        if (vehicles == null) {
            return;
        }
        for (String id : vehicles.valueMap().keySet()) {
            if (VehicleTypes.get(id) == null) {
                CombatDrones.logger.warn("Ignoring [vehicles.{}] in {}: no vehicle type with that ID", id, ModConfig.FILE_NAME);
            }
        }
    }
}
