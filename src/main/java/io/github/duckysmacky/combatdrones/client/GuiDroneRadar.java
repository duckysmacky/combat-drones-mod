package io.github.duckysmacky.combatdrones.client;

import io.github.duckysmacky.combatdrones.client.hud.Ui;
import io.github.duckysmacky.combatdrones.client.hud.UiSounds;
import io.github.duckysmacky.combatdrones.item.ItemDroneRadar;
import io.github.duckysmacky.combatdrones.network.ModNetwork;
import io.github.duckysmacky.combatdrones.network.RadarRequestPacket;
import io.github.duckysmacky.combatdrones.network.RadarScanPacket;
import io.github.duckysmacky.combatdrones.network.RadarScanPacket.Affiliation;
import io.github.duckysmacky.combatdrones.network.RadarScanPacket.Contact;
import io.github.duckysmacky.combatdrones.type.DroneType;
import io.github.duckysmacky.combatdrones.type.DroneTypes;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;

import java.util.Locale;

final class GuiDroneRadar extends GuiScreen {
    private static final int ICON_SIZE = 18;
    private final PlannerTerrainMap terrain = new PlannerTerrainMap();
    private RadarScanPacket scan;
    private int age;

    GuiDroneRadar(RadarScanPacket scan) {
        update(scan);
    }

    void update(RadarScanPacket scan) {
        this.scan = scan;
        age = 0;
        UiSounds.play(scan.contacts.isEmpty() ? UiSounds.RADAR_SWEEP : UiSounds.RADAR_CONTACT);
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
        int midX = left + size / 2;
        int midY = top + size / 2;
        double scale = (double) size / scan.size;

        Ui.panel(left - 4, top - 20, size + 8, size + 38);
        Ui.rect(left, top, right, bottom, Ui.SCREEN);
        terrain.update(mc.world, scan.x, scan.z, scan.size);
        terrain.draw(left, top, right, bottom, scan.x, scan.z, scale);
        Ui.rect(left, top, right, bottom, 0x40192326);

        int sweep = top + Math.min(size - 1, (int) (size * (age + partialTicks) / scan.interval));
        Ui.rect(left, sweep, right, sweep + 1, Ui.alpha(Ui.HUD_GREEN, 0.65F));
        Ui.clip(left + 1, top + 1, right - 1, bottom - 1);
        try {
            for (Contact contact : scan.contacts) {
                drawContact(contact, midX, midY, scale);
            }
        } finally {
            Ui.endClip();
        }
        Ui.brackets(midX, midY, 4, 4, 2, Ui.TEXT);
        Ui.frame(left, top, size, size);

        fontRenderer.drawStringWithShadow(I18n.format("item.combat_drones.drone_radar.name"), left, top - 14, Ui.TEXT);
        String coverage = I18n.format("gui.combat_drones.radar.coverage", scan.size);
        fontRenderer.drawStringWithShadow(coverage, right - fontRenderer.getStringWidth(coverage), top - 14, Ui.DIM);
        fontRenderer.drawStringWithShadow(I18n.format("gui.combat_drones.radar.north"), midX - 3, top + 5, Ui.TEXT);
        fontRenderer.drawStringWithShadow(I18n.format("gui.combat_drones.radar.contacts", scan.contacts.size()), left + 6, top + 5, Ui.TEXT);
        drawLegend(left, bottom + 5, size);
    }

    private void drawContact(Contact contact, int midX, int midY, double scale) {
        int x = midX + (int) Math.round(contact.x * scale);
        int y = midY + (int) Math.round(contact.z * scale);
        DroneType type = DroneTypes.get(contact.model);
        String model = type == null ? contact.model : GeoModels.nameFor(type);
        Ui.brackets(x, y, 11, 11, 4, color(contact.affiliation));
        GeoModels.renderTopDown(model, x, y, contact.heading, ICON_SIZE);
    }

    private void drawLegend(int left, int y, int width) {
        Affiliation[] affiliations = Affiliation.values();
        for (Affiliation affiliation : affiliations) {
            String label = I18n.format("gui.combat_drones.radar." + affiliation.name().toLowerCase(Locale.ROOT));
            int center = left + width * (2 * affiliation.ordinal() + 1) / (2 * affiliations.length);
            int x = center - (fontRenderer.getStringWidth(label) + 10) / 2;
            Ui.block(x, y + 2, x + 5, y + 7, color(affiliation));
            fontRenderer.drawStringWithShadow(label, x + 10, y, Ui.TEXT);
        }
    }

    private static int color(Affiliation affiliation) {
        switch (affiliation) {
            case OWN: return Ui.FRIENDLY;
            case TEAM: return Ui.OK;
            default: return Ui.DANGER;
        }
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
