package io.github.duckysmacky.combatdrones.client;

import io.github.duckysmacky.combatdrones.client.hud.Ui;
import io.github.duckysmacky.combatdrones.item.ItemDroneRadar;
import io.github.duckysmacky.combatdrones.network.ModNetwork;
import io.github.duckysmacky.combatdrones.network.RadarRequestPacket;
import io.github.duckysmacky.combatdrones.network.RadarScanPacket;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.math.Vec2f;

final class GuiDroneRadar extends GuiScreen {
    private final PlannerTerrainMap terrain = new PlannerTerrainMap();
    private RadarScanPacket scan;
    private int age;

    GuiDroneRadar(RadarScanPacket scan) {
        update(scan);
    }

    void update(RadarScanPacket scan) {
        this.scan = scan;
        age = 0;
    }

    @Override
    public void updateScreen() {
        if (mc.player == null || mc.world == null || scan.dimension != mc.player.dimension || !ItemDroneRadar.isHeldBy(mc.player)) {
            mc.displayGuiScreen(null);
            return;
        }
        age++;
        if (age >= scan.interval && (age - scan.interval) % 5 == 0) {
            ModNetwork.CHANNEL.sendToServer(new RadarRequestPacket());
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        int size = Math.min(width - 20, height - 48);
        if (size < 16 || mc.world == null) {
            return;
        }
        int left = (width - size) / 2;
        int top = (height - size) / 2;
        int right = left + size;
        int bottom = top + size;
        int midX = width / 2;
        int midY = height / 2;
        double scale = (double) size / scan.size;

        Ui.panel(left - 4, top - 20, size + 8, size + 38);
        Ui.rect(left, top, right, bottom, Ui.SCREEN);
        terrain.update(mc.world, scan.x, scan.z, scan.size);
        terrain.draw(left, top, right, bottom, scan.x, scan.z, scale);
        Ui.rect(left, top, right, bottom, 0x40192326);

        int sweep = top + Math.min(size - 1, (int) (size * (age + partialTicks) / scan.interval));
        Ui.rect(left, sweep, right, sweep + 1, Ui.alpha(Ui.HUD_GREEN, 0.65F));
        for (Vec2f contact : scan.contacts) {
            int x = Math.max(left + 3, Math.min(right - 3, midX + (int) Math.round(contact.x * scale)));
            int y = Math.max(top + 3, Math.min(bottom - 3, midY + (int) Math.round(contact.y * scale)));
            Ui.block(x - 1, y - 1, x + 2, y + 2, Ui.HUD_GREEN);
        }
        Ui.brackets(midX, midY, 4, 4, 2, Ui.TEXT);
        Ui.frame(left, top, size, size);

        fontRenderer.drawStringWithShadow(I18n.format("item.combat_drones.drone_radar.name"), left, top - 14, Ui.TEXT);
        fontRenderer.drawStringWithShadow(I18n.format("gui.combat_drones.radar.north"), midX - 3, top + 5, Ui.TEXT);
        fontRenderer.drawStringWithShadow(I18n.format("gui.combat_drones.radar.contacts", scan.contacts.size()), left, bottom + 5, Ui.DIM);
        String coverage = I18n.format("gui.combat_drones.radar.coverage", scan.size);
        fontRenderer.drawStringWithShadow(coverage, right - fontRenderer.getStringWidth(coverage), bottom + 5, Ui.DIM);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void onGuiClosed() {
        terrain.delete();
    }
}
