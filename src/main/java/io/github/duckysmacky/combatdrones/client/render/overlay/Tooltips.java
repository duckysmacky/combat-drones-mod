package io.github.duckysmacky.combatdrones.client.render.overlay;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.List;

/**
 * Shared tooltip layout for mod items: an optional one-line summary ({@code <key>.tooltip}), then either a
 * "hold SHIFT" hint or the detail lines {@code <key>.details.1}, {@code .2}, ... Lang entries are optional; items
 * without them just show nothing extra.
 */
@SideOnly(Side.CLIENT)
public final class Tooltips {
    private Tooltips() {
    }

    public static void addSummary(String translationKey, List<String> tooltip) {
        String key = translationKey + ".tooltip";
        if (I18n.hasKey(key)) {
            tooltip.add(TextFormatting.GRAY + I18n.format(key));
        }
    }

    public static void addHealth(float health, List<String> tooltip) {
        addPercent(tooltip, "tooltip.combat_drones.drone.health_remaining", health);
    }

    public static void addDamage(float health, List<String> tooltip) {
        if (health < 1) {
            addHealth(health, tooltip);
        }
    }

    public static void addPercent(List<String> tooltip, String key, double fraction, Object... labelArgs) {
        addField(tooltip, I18n.format(key, labelArgs), TextFormatting.AQUA, amountColor(fraction),
                percent(Math.round(Math.min(1, Math.max(0, fraction)) * 100)));
    }

    public static void addCount(List<String> tooltip, String key, int count, int capacity) {
        addField(tooltip, I18n.format(key), TextFormatting.AQUA, amountColor(capacity > 0 ? (double) count / capacity : 0),
                I18n.format("tooltip.combat_drones.value.count", count, capacity));
    }

    public static void addState(List<String> tooltip, String key, String value, boolean present) {
        addField(tooltip, I18n.format(key), TextFormatting.AQUA, present ? TextFormatting.WHITE : TextFormatting.DARK_GRAY, value);
    }

    public static void addStat(List<String> tooltip, String key, Object value, Object... labelArgs) {
        addField(tooltip, I18n.format(key, labelArgs), TextFormatting.YELLOW, TextFormatting.WHITE, value);
    }

    public static String percent(long value) {
        return I18n.format("tooltip.combat_drones.value.percent", value);
    }

    static TextFormatting amountColor(double fraction) {
        if (fraction < 0.25) {
            return TextFormatting.RED;
        }
        return fraction < 0.5 ? TextFormatting.GOLD : TextFormatting.DARK_GREEN;
    }

    private static void addField(List<String> tooltip, String label, TextFormatting labelColor, TextFormatting valueColor, Object value) {
        tooltip.add(I18n.format("tooltip.combat_drones.field", labelColor + label, valueColor.toString() + value));
    }

    public static boolean showDetails(List<String> tooltip) {
        if (!GuiScreen.isShiftKeyDown()) {
            tooltip.add(TextFormatting.DARK_GRAY + I18n.format("tooltip.combat_drones.hold_shift"));
            return false;
        }
        return true;
    }

    /** Adds the SHIFT hint, or the detail lines when SHIFT is held. */
    public static void addDetails(String translationKey, List<String> tooltip, Object... args) {
        if (!I18n.hasKey(translationKey + ".details.1") || !showDetails(tooltip)) {
            return;
        }
        for (int line = 1; I18n.hasKey(translationKey + ".details." + line); line++) {
            tooltip.add(TextFormatting.GRAY + I18n.format(translationKey + ".details." + line, args));
        }
    }

    public static String formatNumber(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
    }

    /** Display name of a key binding, for "press G"-style hints that follow the player's rebinds. */
    public static String keyName(KeyBinding binding) {
        return binding.getDisplayName();
    }
}
