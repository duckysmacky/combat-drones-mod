package io.github.duckysmacky.combatdrones.client.gui.screen;


import io.github.duckysmacky.combatdrones.client.gui.map.PlannerTerrainMap;
import io.github.duckysmacky.combatdrones.client.gui.map.MapViewport;
import io.github.duckysmacky.combatdrones.client.render.model.GeoModels;
import io.github.duckysmacky.combatdrones.client.gui.hud.Ui;
import io.github.duckysmacky.combatdrones.client.gui.hud.UiSounds;
import io.github.duckysmacky.combatdrones.common.item.ItemDroneRadar;
import io.github.duckysmacky.combatdrones.common.network.ModNetwork;
import io.github.duckysmacky.combatdrones.common.network.toserver.RadarRequestPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.RadarScanPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.RadarScanPacket.Affiliation;
import io.github.duckysmacky.combatdrones.common.network.toclient.RadarScanPacket.Contact;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.data.VehicleTypes;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.Locale;

public final class GuiDroneRadar extends GuiScreen {
    private static final int ICON_SIZE = 18;
    private final PlannerTerrainMap terrain = new PlannerTerrainMap();
    private final MapViewport viewport;
    private RadarScanPacket scan;
    private int age;
    private int mapSize;
    private int left;
    private int top;
    private boolean panning;
    private int lastMouseX;
    private int lastMouseY;

    public GuiDroneRadar(RadarScanPacket scan) {
        viewport = new MapViewport(scan.x, scan.z, 1, 0.25, 16);
        update(scan);
    }

    public void update(RadarScanPacket scan) {
        this.scan = scan;
        age = 0;
        UiSounds.play(scan.contacts.isEmpty() ? UiSounds.RADAR_SWEEP : UiSounds.RADAR_CONTACT);
    }

    @Override
    public void initGui() {
        mapSize = Math.min(width - 20, height - 48);
        left = (width - mapSize) / 2;
        top = (height - mapSize) / 2;
        panning = false;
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
        if (mapSize < 16 || mc.world == null) {
            return;
        }
        int right = left + mapSize;
        int bottom = top + mapSize;
        double midX = left + mapSize / 2.0;
        double midY = top + mapSize / 2.0;
        double visibleBlocks = viewport.visibleBlocks(scan.size);
        double scale = mapSize / visibleBlocks;

        Ui.panel(left - 4, top - 20, mapSize + 8, mapSize + 38);
        Ui.rect(left, top, right, bottom, Ui.SCREEN);
        terrain.update(mc.world, viewport.centerX, viewport.centerZ, visibleBlocks);
        terrain.draw(left, top, right, bottom, viewport.centerX, viewport.centerZ, scale);
        Ui.rect(left, top, right, bottom, 0x40192326);

        Ui.clip(left + 1, top + 1, right - 1, bottom - 1);
        try {
            drawSweep(midX, midY, scale, partialTicks);
            for (Contact contact : scan.contacts) {
                int x = viewport.screenX(scan.x + contact.x, midX, scale);
                int y = viewport.screenY(scan.z + contact.z, midY, scale);
                if (x + ICON_SIZE >= left && x - ICON_SIZE < right && y + ICON_SIZE >= top && y - ICON_SIZE < bottom) {
                    drawContact(contact, x, y);
                }
            }
            Ui.brackets(viewport.screenX(scan.x, midX, scale), viewport.screenY(scan.z, midY, scale), 4, 4, 2, Ui.TEXT);
        } finally {
            Ui.endClip();
        }
        Ui.frame(left, top, mapSize, mapSize);

        fontRenderer.drawStringWithShadow(I18n.format("item.combat_drones.drone_radar.name"), left, top - 14, Ui.TEXT);
        String coverage = I18n.format("gui.combat_drones.radar.coverage", scan.size);
        fontRenderer.drawStringWithShadow(coverage, right - fontRenderer.getStringWidth(coverage), top - 14, Ui.DIM);
        fontRenderer.drawStringWithShadow(I18n.format("gui.combat_drones.radar.north"), (int) midX - 3, top + 5, Ui.TEXT);
        fontRenderer.drawStringWithShadow(I18n.format("gui.combat_drones.radar.contacts", scan.contacts.size()), left + 6, top + 5, Ui.TEXT);
        drawLegend(left, bottom + 5, mapSize);
    }

    private void drawSweep(double midX, double midY, double scale, float partialTicks) {
        double half = scan.size / 2.0;
        int scanLeft = viewport.screenX(scan.x - half, midX, scale);
        int scanTop = viewport.screenY(scan.z - half, midY, scale);
        int scanRight = viewport.screenX(scan.x + half, midX, scale);
        int scanBottom = viewport.screenY(scan.z + half, midY, scale);
        float progress = Math.min(1, (age + partialTicks) / scan.interval);
        int sweep = scanTop + (int) ((scanBottom - scanTop - 1) * progress);
        Ui.outline(scanLeft, scanTop, scanRight - scanLeft, scanBottom - scanTop, Ui.alpha(Ui.HUD_GREEN, 0.4F));
        Ui.rect(scanLeft, sweep, scanRight, sweep + 1, Ui.alpha(Ui.HUD_GREEN, 0.65F));
    }

    private void drawContact(Contact contact, int x, int y) {
        VehicleType type = VehicleTypes.get(contact.model);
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
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        panning = (button == 0 || button == 1) && mouseX >= left && mouseX < left + mapSize
                && mouseY >= top && mouseY < top + mapSize;
        lastMouseX = mouseX;
        lastMouseY = mouseY;
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long timeSinceLastClick) {
        if (panning) {
            viewport.pan(mouseX - lastMouseX, mouseY - lastMouseY, mapSize / viewport.visibleBlocks(scan.size));
            lastMouseX = mouseX;
            lastMouseY = mouseY;
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        panning = false;
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        viewport.zoom(Mouse.getEventDWheel());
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
