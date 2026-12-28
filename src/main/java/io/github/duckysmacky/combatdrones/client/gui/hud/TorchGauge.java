package io.github.duckysmacky.combatdrones.client.gui.hud;

import io.github.duckysmacky.combatdrones.common.item.ItemRepairTool;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;

/** The Repair Tool's heat under the crosshair while it's warm; blinks while locked after overheating. */
public final class TorchGauge {
    private static final int WIDTH = 40;

    private TorchGauge() {
    }

    public static void draw(ScaledResolution resolution) {
        Minecraft mc = Minecraft.getMinecraft();
        ItemStack stack = mc.player.getHeldItemMainhand();
        if (!(stack.getItem() instanceof ItemRepairTool)) {
            return;
        }
        long now = mc.world.getTotalWorldTime();
        float heat = ItemRepairTool.getHeat(stack, now);
        if (heat <= 0) {
            return;
        }

        boolean overheated = ItemRepairTool.isOverheated(stack, now);
        int tone = overheated ? Ui.DANGER : heat > 0.75F ? Ui.WARN : Ui.OK;
        int centerX = resolution.getScaledWidth() / 2;
        int y = resolution.getScaledHeight() / 2 + 12;
        Ui.bar(centerX - WIDTH / 2, y, WIDTH, 2, heat, tone);
        if (!overheated || Ui.blink(3)) {
            String text = overheated ? I18n.format("hud.combat_drones.repair_tool.overheated")
                    : I18n.format("hud.combat_drones.repair_tool.heat", Ui.percent(heat));
            Ui.textCentered(text, centerX, y + 5, tone);
        }
    }
}
