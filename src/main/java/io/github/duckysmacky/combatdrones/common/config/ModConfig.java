package io.github.duckysmacky.combatdrones.common.config;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.toml.TomlFormat;
import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.data.VehicleTypes;

import javax.annotation.Nullable;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Coordinates loading, validation, atomic reload with rollback, and client-only reload for
 * {@code config/combat_drones.toml}. All tunable settings live in the per-section classes:
 * {@link GeneralConfig}, {@link ClientConfig}, {@link StatesConfig}, {@link AmmunitionConfig},
 * {@link WeaponsConfig}, {@link VehiclesConfig}, {@link ItemsConfig}, and {@link StationsConfig}.
 */
public final class ModConfig {
    public static final String FILE_NAME = CombatDrones.MOD_ID + ".toml";

    private static final Class<?>[] SECTION_CLASSES = {
            GeneralConfig.class,
            ClientConfig.class,
            StatesConfig.class,
            AmmunitionConfig.class,
            WeaponsConfig.class,
            ItemsConfig.class,
            StationsConfig.class
    };

    private static final Map<Field, Object> COMPILED_DEFAULTS = currentValues();
    @Nullable
    private static File configDirectory;

    private ModConfig() {
    }

    private static Map<Field, Object> currentValues() {
        Map<Field, Object> values = new LinkedHashMap<>();
        for (Class<?> section : SECTION_CLASSES) {
            for (Field field : section.getDeclaredFields()) {
                int modifiers = field.getModifiers();
                Class<?> type = field.getType();
                if (Modifier.isStatic(modifiers) && !Modifier.isFinal(modifiers)
                        && (type.isPrimitive() || type == List.class || type == String.class)) {
                    try {
                        values.put(field, field.get(null));
                    } catch (IllegalAccessException e) {
                        throw new IllegalStateException(e);
                    }
                }
            }
        }
        return values;
    }

    private static void restore(Map<Field, Object> values) {
        for (Map.Entry<Field, Object> entry : values.entrySet()) {
            try {
                entry.getKey().set(null, entry.getValue());
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    static Object compiledDefault(Class<?> section, String fieldName) {
        for (Map.Entry<Field, Object> entry : COMPILED_DEFAULTS.entrySet()) {
            if (entry.getKey().getDeclaringClass() == section && entry.getKey().getName().equals(fieldName)) {
                return entry.getValue();
            }
        }
        throw new IllegalArgumentException("No config field " + section.getSimpleName() + "." + fieldName);
    }

    public static void load(File configDir) {
        configDirectory = configDir;
        File file = new File(configDir, FILE_NAME);
        try (CommentedFileConfig config = open(file)) {
            config.load();
            ConfigHelper.Defaults defaults = new ConfigHelper.Defaults(config);

            GeneralConfig.load(defaults);
            ClientConfig.load(defaults);
            StatesConfig.load(defaults);
            AmmunitionConfig.load(defaults);
            WeaponsConfig.load(defaults);
            ItemsConfig.load(defaults);
            StationsConfig.load(defaults);
            VehiclesConfig.load(defaults);

            GeneralConfig.addComments(defaults);
            ClientConfig.addComments(defaults);
            StatesConfig.addComments(defaults);
            AmmunitionConfig.addComments(defaults);
            WeaponsConfig.addComments(defaults);
            ItemsConfig.addComments(defaults);
            StationsConfig.addComments(defaults);
            VehiclesConfig.addComments(defaults);

            if (defaults.changed) {
                config.save();
            }
        }
    }

    /**
     * Re-reads the file in game: resets to compiled defaults and bundled vehicle types, then reloads. On any
     * runtime error (such as malformed TOML), restores the exact prior state and rethrows.
     */
    public static List<String> reload() {
        if (configDirectory == null) {
            throw new IllegalStateException("Config was never loaded");
        }
        Map<Field, Object> previous = currentValues();
        Map<String, VehicleType> previousTypes = VehicleTypes.snapshot();
        try {
            restore(COMPILED_DEFAULTS);
            VehicleTypes.resetToBundled();
            load(configDirectory);
        } catch (RuntimeException e) {
            restore(previous);
            VehicleTypes.restore(previousTypes);
            throw e;
        }
        List<String> changes = new ArrayList<>();
        for (Map.Entry<Field, Object> now : currentValues().entrySet()) {
            describeChanges(now.getKey().getDeclaringClass().getSimpleName() + "." + now.getKey().getName(),
                    previous.get(now.getKey()), now.getValue(), changes);
        }
        return changes;
    }

    static void describeChanges(String name, @Nullable Object before, Object now, List<String> changes) {
        if (!now.equals(before)) {
            changes.add(name + ": " + before + " -> " + now);
        }
    }

    public static void reloadClient() {
        if (configDirectory == null) {
            throw new IllegalStateException("Config was never loaded");
        }
        try (CommentedFileConfig config = open(new File(configDirectory, FILE_NAME))) {
            config.load();
            ConfigHelper.Defaults defaults = new ConfigHelper.Defaults(config);
            ClientConfig.load(defaults);
            ClientConfig.addComments(defaults);
            if (defaults.changed) {
                config.save();
            }
        }
    }

    private static CommentedFileConfig open(File file) {
        return CommentedFileConfig.builder(file, TomlFormat.instance()).preserveInsertionOrder().sync().build();
    }
}
