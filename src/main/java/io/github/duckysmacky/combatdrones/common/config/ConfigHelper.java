package io.github.duckysmacky.combatdrones.common.config;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import io.github.duckysmacky.combatdrones.CombatDrones;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Shared TOML default-tracking, validation and bounds helpers for config section classes. */
final class ConfigHelper {
    static final String[] SPARES = {"none", "owner", "team"};
    static final String[] ON_CONTACT = {"destroy", "disable"};
    static final String[] FIELD_MODES = {"travelling", "burst"};
    private static final String DEFAULT_MARK = "Default: ";

    private ConfigHelper() {
    }

    static double clamp(double value, double min, double max) {
        return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : min;
    }

    static boolean followsDefault(Object stored, @Nullable String recordedDefault) {
        return recordedDefault != null && sameValue(stored, recordedDefault);
    }

    static boolean sameValue(Object stored, String text) {
        if (stored instanceof Number) {
            try {
                return Math.abs(((Number) stored).doubleValue() - Double.parseDouble(text)) < 1e-9;
            } catch (NumberFormatException e) {
                return false;
            }
        }
        return String.valueOf(stored).equals(text);
    }

    @Nullable
    static String recordedDefault(@Nullable String comment) {
        if (comment == null) {
            return null;
        }
        int index = comment.lastIndexOf(DEFAULT_MARK);
        return index < 0 ? null : comment.substring(index + DEFAULT_MARK.length()).trim();
    }

    /**
     * Reads values, writing defaults (with comments) for anything missing or of the wrong type. Every entry's comment
     * records its default, so changed defaults in a mod update reach values the admin never touched.
     */
    static final class Defaults {
        private final CommentedFileConfig config;
        boolean changed;

        Defaults(CommentedFileConfig config) {
            this.config = config;
        }

        CommentedFileConfig config() {
            return config;
        }

        void comment(String path, String comment) {
            if (config.getComment(path) == null) {
                config.setComment(path, comment);
                changed = true;
            }
        }

        boolean get(String path, boolean fallback, @Nullable String description) {
            return (Boolean) track(path, fallback, description, Boolean.class);
        }

        String string(String path, String fallback, @Nullable String description) {
            return (String) track(path, fallback, description, String.class);
        }

        @SuppressWarnings("unchecked")
        List<String> list(String path, List<String> fallback, String description) {
            List<Object> value = (List<Object>) track(path, fallback, description, List.class);
            for (Object element : value) {
                if (!(element instanceof String)) {
                    CombatDrones.logger.error("{} in {} must list only strings, using {}", path, ModConfig.FILE_NAME, fallback);
                    return fallback;
                }
            }
            return Collections.unmodifiableList(new ArrayList<>((List<String>) (List<?>) value));
        }

        String choice(String path, String fallback, String[] allowed, @Nullable String description) {
            String value = (String) track(path, fallback, description, String.class);
            for (String option : allowed) {
                if (option.equalsIgnoreCase(value)) {
                    return option;
                }
            }
            CombatDrones.logger.error("{} = {} in {} must be one of {}, using {}",
                    path, value, ModConfig.FILE_NAME, String.join(", ", allowed), fallback);
            return fallback;
        }

        double number(String path, double fallback, double min, double max, @Nullable String description) {
            double number = ((Number) track(path, fallback, description, Number.class)).doubleValue();
            if (number >= min && number <= max) {
                return number;
            }
            CombatDrones.logger.error("{} = {} in {} is outside {}..{}, using {}",
                    path, number, ModConfig.FILE_NAME, min, max, fallback);
            return fallback;
        }

        Number stat(String path, Number fallback) {
            // Avoid writing float noise such as 1.600000023841858
            Number clean = fallback instanceof Float ? Double.valueOf(fallback.toString()) : fallback;
            return (Number) track(path, clean, null, Number.class);
        }

        private Object track(String path, Object fallback, @Nullable String description, Class<?> type) {
            Object value = config.get(path);
            boolean valid = type.isInstance(value);
            String recorded = recordedDefault(config.getComment(path));
            String comment = (description == null ? "" : description + " ") + DEFAULT_MARK + fallback;
            if (valid && !followsDefault(value, recorded)) {
                setComment(path, comment);
                return value;
            }
            if (value != null && !valid) {
                CombatDrones.logger.error("{} in {} has the wrong type, resetting it to {}", path, ModConfig.FILE_NAME, fallback);
            }
            if (!valid || !sameValue(value, String.valueOf(fallback))) {
                config.set(path, fallback);
                changed = true;
            }
            setComment(path, comment);
            return fallback;
        }

        private void setComment(String path, String comment) {
            if (!comment.equals(config.getComment(path))) {
                config.setComment(path, comment);
                changed = true;
            }
        }
    }
}
