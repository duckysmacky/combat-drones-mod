package io.github.duckysmacky.combatdrones.client.gui.screen;


import io.github.duckysmacky.combatdrones.client.gui.map.MapIcons;
import io.github.duckysmacky.combatdrones.client.gui.map.MapViewport;
import io.github.duckysmacky.combatdrones.client.gui.map.PlannerTerrainMap;
import io.github.duckysmacky.combatdrones.client.gui.hud.UiSounds;
import io.github.duckysmacky.combatdrones.client.gui.hud.Ui;
import io.github.duckysmacky.combatdrones.common.registry.ModSounds;
import io.github.duckysmacky.combatdrones.common.network.ModNetwork;
import io.github.duckysmacky.combatdrones.common.network.toserver.TabletActionPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.TabletStatusPacket;
import io.github.duckysmacky.combatdrones.common.physics.CruiseMissileFlight;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.BufferUtils;
import org.lwjgl.LWJGLException;
import org.lwjgl.input.Cursor;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.List;
import java.util.Locale;

/**
 * The Missile Control Tablet screen. Normally it's just the missile's status and one big centred button: LAUNCH, or SELECT
 * TARGET once the missile is up and ready. SELECT TARGET opens the target map: a hitmarker follows the mouse (the
 * cursor is hidden over the map) and a left click strikes that point at once. The server decides everything; the
 * screen only shows it and asks.
 */
public class GuiMissileTablet extends GuiScreen {
    /** Tablet bezel around the screen. */
    private static final int BEZEL = 10;
    private static final int TOP_BAR = 14;
    private static final int BUTTON_WIDTH = 220;
    private static final int BUTTON_HEIGHT = 36;
    private static final int LINE = 11;
    private static final int POLL_TICKS = 10;
    /** Target map: default zoom (pixels per block) and limits. */
    private static final double TARGET_SCALE = 1.5;
    private static final double MIN_SCALE = 0.05;
    private static final double MAX_SCALE = 8;
    private static final double LOW_FUEL = 0.2;

    private static final int BEZEL_COLOR = 0xFF333942;
    /** The tablet's own green-tinted screen; everything else is the shared palette. */
    private static final int SCREEN_BACKGROUND = 0xFF0E140E;
    private static final int TEXT = 0xFFD8E8D0;
    private static final int DIM = 0xFF8A9A84;
    private static final int GOOD = Ui.OK;
    private static final int WARNING = Ui.DANGER;
    private static final int AMBER = Ui.WARN;
    private static final int RANGE_COLOR = 0xC0F2CC3C;
    private static final int HITMARKER = Ui.DANGER;
    private static final int HITMARKER_INVALID = Ui.DIM;
    /** Launch stages shown as a row of lamps while the missile climbs. */
    private static final int STAGE_LAMPS = 4;

    /** A transparent 1x1 cursor, to hide the pointer over the target map; null if the system can't do it. */
    @Nullable
    private static Cursor blankCursor;
    private static boolean blankCursorTried;

    private TabletStatusPacket status;
    /** Client ticks since the last status arrived, so countdowns run between polls. */
    private int ticksSinceStatus;
    private int ticks;
    private boolean targetView;
    private boolean strikeSent;
    private boolean cursorHidden;

    private final MapViewport viewport = new MapViewport(0, 0, TARGET_SCALE, MIN_SCALE, MAX_SCALE);
    private int screenLeft;
    private int screenTop;
    private int screenRight;
    private int screenBottom;
    private int mapTop;
    private int buttonLeft;
    private int buttonTop;
    private boolean panning;
    private int lastMouseX;
    private int lastMouseY;
    private PlannerTerrainMap terrain;

    public GuiMissileTablet(TabletStatusPacket status) {
        this.status = status;
    }

    public void update(TabletStatusPacket packet) {
        status = packet;
        ticksSinceStatus = 0;
        if (targetView && !canTarget() && !strikeSent) {
            closeTargetView(); // ran out of fuel (or similar) while choosing
        }
    }

    @Override
    public void initGui() {
        screenLeft = BEZEL;
        screenTop = BEZEL;
        screenRight = width - BEZEL;
        screenBottom = height - BEZEL;
        mapTop = screenTop + TOP_BAR;
        buttonLeft = (width - BUTTON_WIDTH) / 2;
        buttonTop = height / 2 + 30;
    }

    @Override
    public void updateScreen() {
        ticks++;
        ticksSinceStatus++;
        if (ticks % POLL_TICKS == 0) {
            ModNetwork.CHANNEL.sendToServer(new TabletActionPacket(TabletActionPacket.Action.STATUS, 0, 0));
        }
    }

    @Override
    public void onGuiClosed() {
        setCursorHidden(false);
        if (terrain != null) {
            terrain.delete();
            terrain = null;
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawBezel();
        if (targetView) {
            drawTargetView(mouseX, mouseY);
        } else {
            drawStatusView(mouseX, mouseY);
        }
        setCursorHidden(targetView && !strikeSent && insideMap(mouseX, mouseY));
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    /** A rugged tablet: thick dark bezel with a lighter edge and a camera dot, the screen inside. */
    private void drawBezel() {
        drawRect(0, 0, width, height, BEZEL_COLOR);
        Ui.frame(0, 0, width, height);
        Ui.frame(1, 1, width - 2, height - 2);
        // Corner screws, the camera, and a power lamp that breathes
        for (int corner = 0; corner < 4; corner++) {
            int x = corner % 2 == 0 ? 4 : width - 7;
            int y = corner < 2 ? 4 : height - 7;
            drawRect(x, y, x + 3, y + 3, Ui.FRAME_DARK);
            drawRect(x, y, x + 1, y + 1, Ui.FRAME_LIGHT);
        }
        drawRect(width / 2 - 2, 4, width / 2 + 2, 7, Ui.SCREEN);
        drawRect(width / 2 + 8, 5, width / 2 + 10, 7, Ui.blink(1) ? Ui.OK : Ui.alpha(Ui.OK, 0.5F));
        drawRect(screenLeft - 1, screenTop - 1, screenRight + 1, screenBottom + 1, Ui.FRAME_DARK);
        drawRect(screenLeft, screenTop, screenRight, screenBottom, SCREEN_BACKGROUND);
    }

    /** Ready for a target: a cruise missile on standby, or a loaded launcher. */
    private boolean canTarget() {
        return status.state == TabletStatusPacket.State.STANDBY || status.state == TabletStatusPacket.State.ARMED;
    }

    private int ticksLeft() {
        return Math.max(0, status.ticksLeft - ticksSinceStatus);
    }

    private static String seconds(int ticks) {
        return String.valueOf((ticks + 19) / 20);
    }

    // ---- status view --------------------------------------------------------------------------------------------

    private void drawStatusView(int mouseX, int mouseY) {
        fontRenderer.drawStringWithShadow(I18n.format(status.artillery ? "gui.combat_drones.tablet.title_artillery" : "gui.combat_drones.tablet.title"),
                screenLeft + 6, screenTop + 5, GOOD);
        String pad = I18n.format(status.artillery ? "gui.combat_drones.tablet.launcher" : "gui.combat_drones.tablet.pad", status.padX, status.padY, status.padZ);
        fontRenderer.drawStringWithShadow(pad, screenRight - 6 - fontRenderer.getStringWidth(pad), screenTop + 5, DIM);

        int centerX = width / 2;
        int y = height / 2 - 70;
        String key = "gui.combat_drones.tablet.state." + status.state.name().toLowerCase(Locale.ROOT);
        drawScaledCentered(I18n.format(key), centerX, y, 2.5F, stateColor());
        y += 28;
        List<String> info = fontRenderer.listFormattedStringToWidth(I18n.format(key + ".info"), Math.min(320, width - 60));
        for (String line : info) {
            drawCenteredString(fontRenderer, line, centerX, y, DIM);
            y += LINE;
        }
        y += 4;
        switch (status.state) {
            case LAUNCHING:
                // Stage lamps: done green, the running one blinking amber, the rest dark
                for (int lamp = 0; lamp < STAGE_LAMPS; lamp++) {
                    int lampX = centerX - STAGE_LAMPS * 9 + lamp * 18 + 4;
                    int lampColor = lamp < status.stage ? GOOD : lamp == status.stage ? (Ui.blink(2) ? AMBER : Ui.alpha(AMBER, 0.4F)) : Ui.FAINT;
                    drawRect(lampX - 1, y - 1, lampX + 11, y + 7, Ui.FRAME_DARK);
                    drawRect(lampX, y, lampX + 10, y + 6, lampColor);
                }
                y += LINE;
                if (status.stage >= 0 && status.stage < CruiseMissileFlight.Stage.values().length) {
                    String stage = CruiseMissileFlight.Stage.values()[status.stage].name().toLowerCase(Locale.ROOT);
                    drawCenteredString(fontRenderer, I18n.format("gui.combat_drones.tablet.stage." + stage) + "   "
                            + I18n.format("gui.combat_drones.tablet.countdown", seconds(ticksLeft())), centerX, y, AMBER);
                    y += LINE;
                }
                drawHealth(centerX, y);
                break;
            case STANDBY:
                drawFuel(centerX, y);
                break;
            case STRIKING:
                drawHealth(centerX, y);
                break;
            case NO_ROCKETS:
            case ARMED:
                drawTubes(centerX, y);
                break;
            case LAYING:
                drawCenteredString(fontRenderer, I18n.format("gui.combat_drones.tablet.laying", seconds(ticksLeft())), centerX, y, AMBER);
                y += LINE;
                drawTubes(centerX, y);
                break;
            case FIRING:
                drawScaledCentered(I18n.format("gui.combat_drones.tablet.splash", seconds(ticksLeft())), centerX, y, 1.5F, AMBER);
                y += LINE + 6;
                drawTubes(centerX, y);
                break;
            case SKY_BLOCKED:
                if (status.artillery) {
                    drawTubes(centerX, y);
                    break;
                }
                // fall through: a missile's fuel
            case NO_FUEL:
            case READY:
                drawCenteredString(fontRenderer, I18n.format("gui.combat_drones.planner.fuel", Math.round(status.fuelFraction * 100)), centerX, y, TEXT);
                break;
            default:
                break;
        }
        drawBigButton(mouseX, mouseY);
    }

    /** One lamp per tube, lit while loaded, with the count under it. */
    private void drawTubes(int centerX, int y) {
        int left = centerX - status.tubes * 7 + 1;
        for (int tube = 0; tube < status.tubes; tube++) {
            int lampX = left + tube * 14;
            drawRect(lampX - 1, y - 1, lampX + 11, y + 7, Ui.FRAME_DARK);
            drawRect(lampX, y, lampX + 10, y + 6, tube < status.rockets ? GOOD : Ui.FAINT);
        }
        drawCenteredString(fontRenderer, I18n.format("gui.combat_drones.tablet.rockets", status.rockets, status.tubes), centerX, y + LINE, TEXT);
    }

    private void drawHealth(int centerX, int y) {
        drawCenteredString(fontRenderer, I18n.format("gui.combat_drones.tablet.health", Math.round(status.healthFraction * 100)), centerX, y,
                status.healthFraction < 0.5 ? WARNING : TEXT);
    }

    private void drawFuel(int centerX, int y) {
        boolean low = status.fuelFraction < LOW_FUEL;
        drawCenteredString(fontRenderer, I18n.format("gui.combat_drones.tablet.fuel", Math.round(status.fuelFraction * 100), seconds(ticksLeft())),
                centerX, y, low ? WARNING : TEXT);
        if (low && (ticks / 10) % 2 == 0) {
            drawCenteredString(fontRenderer, I18n.format("gui.combat_drones.tablet.fuel_warning"), centerX, y + LINE, WARNING);
        }
    }

    private void drawScaledCentered(String text, int centerX, int y, float textScale, int color) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(centerX, y, 0);
        GlStateManager.scale(textScale, textScale, 1);
        fontRenderer.drawStringWithShadow(text, -fontRenderer.getStringWidth(text) / 2.0F, 0, color);
        GlStateManager.popMatrix();
    }

    private int stateColor() {
        switch (status.state) {
            case READY:
            case STANDBY:
            case ARMED:
                return GOOD;
            case LAUNCHING:
            case STRIKING:
            case LAYING:
            case FIRING:
                return AMBER;
            default:
                return WARNING;
        }
    }

    private boolean buttonEnabled() {
        return status.state.canLaunch() || canTarget();
    }

    private String buttonLabel() {
        if (status.state == TabletStatusPacket.State.STANDBY) {
            return I18n.format("gui.combat_drones.tablet.select_target");
        }
        if (status.state == TabletStatusPacket.State.ARMED) {
            return I18n.format("gui.combat_drones.tablet.fire_mission");
        }
        if (!status.artillery && status.state.ordinal() <= TabletStatusPacket.State.READY.ordinal()) {
            return I18n.format("gui.combat_drones.tablet.launch");
        }
        return I18n.format("gui.combat_drones.tablet.state." + status.state.name().toLowerCase(Locale.ROOT));
    }

    private boolean overButton(int mouseX, int mouseY) {
        return mouseX >= buttonLeft && mouseX < buttonLeft + BUTTON_WIDTH && mouseY >= buttonTop && mouseY < buttonTop + BUTTON_HEIGHT;
    }

    private void drawBigButton(int mouseX, int mouseY) {
        boolean enabled = buttonEnabled();
        boolean hover = enabled && overButton(mouseX, mouseY);
        boolean strike = canTarget();
        int fill = !enabled ? 0xFF212428 : strike ? (hover ? 0xFFB8302A : 0xFF8A1F20) : (hover ? 0xFF2C7A38 : 0xFF1C5A2A);
        // A guarded key: hazard stripes round it while it can fire, a plain dark rim when it can't
        for (int along = -3; along < BUTTON_WIDTH + 3; along += 4) {
            int stripe = !enabled ? Ui.FRAME_DARK : (along / 4 + (hover ? ticks / 3 : 0)) % 2 == 0 ? Ui.WARN : Ui.SCREEN;
            int x0 = buttonLeft + along;
            int x1 = Math.min(x0 + 4, buttonLeft + BUTTON_WIDTH + 3);
            drawRect(x0, buttonTop - 3, x1, buttonTop, stripe);
            drawRect(x0, buttonTop + BUTTON_HEIGHT, x1, buttonTop + BUTTON_HEIGHT + 3, stripe);
        }
        for (int along = 0; along < BUTTON_HEIGHT; along += 4) {
            int stripe = !enabled ? Ui.FRAME_DARK : (along / 4 + (hover ? ticks / 3 : 0)) % 2 == 0 ? Ui.SCREEN : Ui.WARN;
            int y1 = Math.min(buttonTop + along + 4, buttonTop + BUTTON_HEIGHT);
            drawRect(buttonLeft - 3, buttonTop + along, buttonLeft, y1, stripe);
            drawRect(buttonLeft + BUTTON_WIDTH, buttonTop + along, buttonLeft + BUTTON_WIDTH + 3, y1, stripe);
        }
        drawRect(buttonLeft, buttonTop, buttonLeft + BUTTON_WIDTH, buttonTop + BUTTON_HEIGHT, fill);
        Ui.frame(buttonLeft, buttonTop, BUTTON_WIDTH, BUTTON_HEIGHT);
        drawScaledCentered(buttonLabel(), buttonLeft + BUTTON_WIDTH / 2, buttonTop + BUTTON_HEIGHT / 2 - 7, 2, enabled ? Ui.TEXT : Ui.FAINT);
    }

    private void pressBigButton() {
        UiSounds.play(UiSounds.CONFIRM);
        if (status.state.canLaunch()) {
            ModNetwork.CHANNEL.sendToServer(new TabletActionPacket(TabletActionPacket.Action.LAUNCH, 0, 0));
        } else if (canTarget()) {
            openTargetView();
        }
    }

    // ---- target view --------------------------------------------------------------------------------------------

    /** Close in, centred on where the player stands if that's within reach, else on the pad. */
    private void openTargetView() {
        targetView = true;
        strikeSent = false;
        viewport.setScale(TARGET_SCALE);
        boolean playerInRange = mc.player != null && distanceFromPad(mc.player.posX, mc.player.posZ) <= status.strikeRange;
        viewport.centerOn(playerInRange ? mc.player.posX : status.padX + 0.5, playerInRange ? mc.player.posZ : status.padZ + 0.5);
    }

    private void closeTargetView() {
        targetView = false;
        panning = false;
        setCursorHidden(false);
    }

    private void drawTargetView(int mouseX, int mouseY) {
        drawMap();
        drawRect(screenLeft, screenTop, screenRight, mapTop, 0xE0141C14);
        drawRect(screenLeft, mapTop - 1, screenRight, mapTop, Ui.FRAME_DARK);
        fontRenderer.drawStringWithShadow(I18n.format(status.artillery ? "gui.combat_drones.tablet.target_title_artillery" : "gui.combat_drones.tablet.target_title"),
                screenLeft + 6, screenTop + 3, WARNING);
        String reading = status.artillery ? I18n.format("gui.combat_drones.tablet.rockets", status.rockets, status.tubes)
                : I18n.format("gui.combat_drones.tablet.fuel", Math.round(status.fuelFraction * 100), seconds(ticksLeft()));
        fontRenderer.drawStringWithShadow(reading, screenRight - 6 - fontRenderer.getStringWidth(reading), screenTop + 3,
                !status.artillery && status.fuelFraction < LOW_FUEL ? WARNING : TEXT);
        fontRenderer.drawStringWithShadow(I18n.format("gui.combat_drones.tablet.target_help"), screenLeft + 6, screenBottom - 11, DIM);
        if (strikeSent) {
            drawScaledCentered(I18n.format("gui.combat_drones.tablet.striking"), width / 2, height / 2 - 10, 2.5F, WARNING);
        } else if (insideMap(mouseX, mouseY)) {
            drawHitmarker(mouseX, mouseY);
        }
    }

    private void drawMap() {
        if (terrain == null) {
            terrain = new PlannerTerrainMap();
        }
        double scale = viewport.getScale();
        terrain.update(mc.world, viewport.centerX, viewport.centerZ, (screenRight - screenLeft) / scale);
        terrain.draw(screenLeft, mapTop, screenRight, screenBottom, viewport.centerX, viewport.centerZ, scale);
        beginLines();
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        circle(buffer, toScreenX(status.padX + 0.5), toScreenY(status.padZ + 0.5), status.strikeRange * scale, 128, RANGE_COLOR);
        if (status.minRange > 0) {
            circle(buffer, toScreenX(status.padX + 0.5), toScreenY(status.padZ + 0.5), status.minRange * scale, 64, (RANGE_COLOR & 0xFFFFFF) | 0x70000000);
        }
        tessellator.draw();
        endLines();
        int padX = (int) Math.round(toScreenX(status.padX + 0.5));
        int padY = (int) Math.round(toScreenY(status.padZ + 0.5));
        if (insideMap(padX, padY)) {
            if (status.artillery) {
                MapIcons.launcher(padX, padY);
            } else {
                MapIcons.missilePad(padX, padY);
            }
        }
        if (mc.player != null) {
            int playerX = (int) Math.round(toScreenX(mc.player.posX));
            int playerY = (int) Math.round(toScreenY(mc.player.posZ));
            if (insideMap(playerX, playerY)) {
                MapIcons.playerHead(mc.player, playerX, playerY);
            }
        }
        Ui.endClip();
        Ui.textCentered(I18n.format("hud.combat_drones.compass.n"), width / 2.0F + 1, mapTop + 4, Ui.TEXT);
    }

    /** Red crosshair at the mouse with the circle the dive can still be steered within; grey when out of range. */
    private void drawHitmarker(int mouseX, int mouseY) {
        boolean valid = targetValid(toWorldX(mouseX), toWorldZ(mouseY));
        int color = valid ? HITMARKER : HITMARKER_INVALID;
        beginLines();
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        int gap = 3;
        int arm = 10;
        line(buffer, mouseX - gap - arm, mouseY, mouseX - gap, mouseY, color);
        line(buffer, mouseX + gap, mouseY, mouseX + gap + arm, mouseY, color);
        line(buffer, mouseX, mouseY - gap - arm, mouseX, mouseY - gap, color);
        line(buffer, mouseX, mouseY + gap, mouseX, mouseY + gap + arm, color);
        circle(buffer, mouseX, mouseY, status.steerReach * viewport.getScale(), 48, (color & 0xFFFFFF) | 0x70000000);
        tessellator.draw();
        endLines();
        Ui.endClip();
        Gui.drawRect(mouseX, mouseY, mouseX + 1, mouseY + 1, color);
        String readout = valid ? String.format(Locale.ROOT, "%d, %d  %d m", Math.round(toWorldX(mouseX)), Math.round(toWorldZ(mouseY)),
                Math.round(distanceFromPad(toWorldX(mouseX), toWorldZ(mouseY)))) : I18n.format("gui.combat_drones.tablet.out_of_range");
        fontRenderer.drawStringWithShadow(readout, mouseX + 8, mouseY + 6, valid ? TEXT : WARNING);
    }

    /** Line drawing over the map, clipped to it. */
    private void beginLines() {
        Ui.clip(screenLeft, mapTop, screenRight, screenBottom);
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
    }

    private void endLines() {
        GlStateManager.enableTexture2D();
    }

    private static void circle(BufferBuilder buffer, double centerX, double centerY, double radius, int segments, int color) {
        for (int index = 0; index < segments; index++) {
            double from = Math.PI * 2 * index / segments;
            double to = Math.PI * 2 * (index + 1) / segments;
            line(buffer, centerX + Math.cos(from) * radius, centerY + Math.sin(from) * radius,
                    centerX + Math.cos(to) * radius, centerY + Math.sin(to) * radius, color);
        }
    }

    private static void line(BufferBuilder buffer, double fromX, double fromY, double toX, double toY, int color) {
        int alpha = color >>> 24;
        int red = color >> 16 & 0xFF;
        int green = color >> 8 & 0xFF;
        int blue = color & 0xFF;
        buffer.pos(fromX, fromY, 0).color(red, green, blue, alpha).endVertex();
        buffer.pos(toX, toY, 0).color(red, green, blue, alpha).endVertex();
    }

    private double distanceFromPad(double x, double z) {
        return Math.hypot(x - (status.padX + 0.5), z - (status.padZ + 0.5));
    }

    private boolean targetValid(double x, double z) {
        double distance = distanceFromPad(x, z);
        return distance <= status.strikeRange && distance >= status.minRange && mc.world.getWorldBorder().contains(new BlockPos(x, 0, z));
    }

    private double toScreenX(double worldX) {
        return viewport.toScreenX(worldX, width / 2.0);
    }

    private double toScreenY(double worldZ) {
        return viewport.toScreenY(worldZ, (mapTop + screenBottom) / 2.0);
    }

    private double toWorldX(int screenX) {
        return viewport.toWorldX(screenX, width / 2.0);
    }

    private double toWorldZ(int screenY) {
        return viewport.toWorldZ(screenY, (mapTop + screenBottom) / 2.0);
    }

    private boolean insideMap(int screenX, int screenY) {
        return screenX >= screenLeft && screenX < screenRight && screenY >= mapTop && screenY < screenBottom;
    }

    // ---- input --------------------------------------------------------------------------------------------------

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) throws IOException {
        super.mouseClicked(mouseX, mouseY, button);
        if (!targetView) {
            if (button == 0 && overButton(mouseX, mouseY) && buttonEnabled()) {
                pressBigButton();
            }
            return;
        }
        if (button == 1 && insideMap(mouseX, mouseY)) {
            panning = true;
            lastMouseX = mouseX;
            lastMouseY = mouseY;
        } else if (button == 0 && insideMap(mouseX, mouseY) && !strikeSent) {
            double targetX = toWorldX(mouseX);
            double targetZ = toWorldZ(mouseY);
            if (!targetValid(targetX, targetZ)) {
                UiSounds.play(UiSounds.DENY);
                return;
            }
            strikeSent = true;
            setCursorHidden(false);
            UiSounds.play(UiSounds.CONFIRM, 1.25F);
            ModNetwork.CHANNEL.sendToServer(new TabletActionPacket(TabletActionPacket.Action.STRIKE, targetX, targetZ));
            if (status.artillery) {
                closeTargetView(); // the status view follows the laying and the salvo
            }
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long timeSinceLastClick) {
        if (panning) {
            viewport.pan(mouseX - lastMouseX, mouseY - lastMouseY);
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
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && targetView) {
            viewport.zoom(wheel);
        }
    }

    /** Esc on the target map goes back to the status view instead of closing the tablet. */
    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE && targetView) {
            closeTargetView();
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    /** Hides the OS cursor (the hitmarker replaces it); silently does nothing where the system can't. */
    private void setCursorHidden(boolean hidden) {
        if (hidden == cursorHidden) {
            return;
        }
        Cursor cursor = hidden ? blankCursor() : null;
        if (hidden && cursor == null) {
            return;
        }
        try {
            Mouse.setNativeCursor(cursor);
            cursorHidden = hidden;
        } catch (LWJGLException ignored) {
            // keep the visible cursor
        }
    }

    @Nullable
    private static Cursor blankCursor() {
        if (!blankCursorTried) {
            blankCursorTried = true;
            try {
                if ((Cursor.getCapabilities() & Cursor.CURSOR_ONE_BIT_TRANSPARENCY) != 0) {
                    blankCursor = new Cursor(1, 1, 0, 0, 1, BufferUtils.createIntBuffer(1), null);
                }
            } catch (LWJGLException ignored) {
                // no custom cursors here
            }
        }
        return blankCursor;
    }
}
