package io.github.duckysmacky.combatdrones.client;

import io.github.duckysmacky.combatdrones.client.FlightTrack.Sample;
import io.github.duckysmacky.combatdrones.client.hud.OsdFont;
import io.github.duckysmacky.combatdrones.client.hud.Ui;
import io.github.duckysmacky.combatdrones.client.hud.UiButton;
import io.github.duckysmacky.combatdrones.client.hud.Widgets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.resources.I18n;
import org.lwjgl.input.Keyboard;

import java.io.IOException;

final class GuiBlackBox extends GuiScreen {
    private static final int EDGE = 12;
    private static final int TOP = 42;
    private static final String LANG = "gui.combat_drones.black_box.";

    private final FlightTrack track;
    private final double centerX, centerZ, floor, rise, radius;
    private double yaw = -0.5;
    private double tilt = 0.6;
    private double tick;
    private long lastFrame;
    private int rate = 1;
    private boolean playing = true;
    private boolean scrubbing, rotating;
    private int dragX, dragY;
    private UiButton play, speed;

    GuiBlackBox(FlightTrack track) {
        this.track = track;
        Sample start = track.get(0);
        double minX = start.x, maxX = start.x;
        double minY = start.y, maxY = start.y;
        double minZ = start.z, maxZ = start.z;
        for (int i = 1; i < track.size(); i++) {
            Sample p = track.get(i);
            minX = Math.min(minX, p.x);
            maxX = Math.max(maxX, p.x);
            minY = Math.min(minY, p.y);
            maxY = Math.max(maxY, p.y);
            minZ = Math.min(minZ, p.z);
            maxZ = Math.max(maxZ, p.z);
        }
        centerX = (minX + maxX) / 2;
        centerZ = (minZ + maxZ) / 2;
        floor = minY;
        rise = maxY - minY;
        radius = Math.max(1, Math.max(maxX - minX, maxZ - minZ) * 0.55);
    }

    @Override
    public void initGui() {
        lastFrame = Minecraft.getSystemTime();
        play = addButton(new UiButton(0, EDGE, height - 26, 54, 18, ""));
        speed = addButton(new UiButton(1, EDGE + 58, height - 26, 32, 18, rate + "x"));
        addButton(new UiButton(2, width - EDGE - 48, height - 26, 48, 18, I18n.format("gui.done")));
    }

    private int timeline() {
        return height - 70;
    }

    private double timeX(double time) {
        return EDGE + (width - 2 * EDGE) * time / track.duration();
    }

    private double graphY(Sample p) {
        return timeline() + 30 - 26 * (p.y - floor) / Math.max(1, rise);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        long now = Minecraft.getSystemTime();
        if (playing) {
            tick = Math.min(track.duration(), tick + (now - lastFrame) * rate / 50.0);
            playing = tick < track.duration();
        }
        lastFrame = now;
        play.displayString = I18n.format(LANG + (playing ? "pause" : tick == track.duration() ? "replay" : "play"));

        Ui.rect(0, 0, width, height, Ui.SCREEN);
        Ui.panel(5, 5, width - 10, 30);
        Ui.text(I18n.format(LANG + "title"), EDGE, 10, Ui.WARN);
        Ui.textRight(I18n.format("item.combat_drones." + track.typeId + ".name"), width - EDGE, 10, Ui.TEXT);

        Sample p = track.at(tick);
        double elapsed = Math.min(tick, 5);
        double velocity = elapsed == 0 ? 0 : (p.distance - track.at(tick - elapsed).distance) * 20 / elapsed;
        Ui.labelled(OsdFont.Icon.SPEED, I18n.format(LANG + "speed", Math.round(velocity)), EDGE, 23, Ui.OK);
        Ui.textCentered(I18n.format(LANG + "height", Math.round(p.y - track.get(0).y)), width / 2, 23, Ui.FRIENDLY);
        Ui.textRight(I18n.format(LANG + "path", Math.round(p.distance)), width - EDGE, 23, Ui.TEXT);

        drawTrack(p);
        Ui.text(I18n.format(LANG + "rotate"), EDGE, TOP, Ui.DIM);
        Ui.text(I18n.format(LANG + "profile"), EDGE, timeline() - 11, Ui.DIM);
        Ui.textRight(Widgets.clock((long) (tick * 50)) + " / " + Widgets.clock(track.duration() * 50L),
                width - EDGE, timeline() - 11, Ui.TEXT);
        Ui.textCentered(I18n.format(LANG + "keys"), width / 2 + 21, height - 20, Ui.DIM);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    /** Orthographic view fitted to the rotated grid and the full height range. */
    private final class View {
        final double sin = Math.sin(yaw), cos = Math.cos(yaw);
        final double depth = Math.sin(tilt), up = Math.cos(tilt);
        final double scale, originY;

        View() {
            double span = 2 * radius * (Math.abs(sin) + Math.abs(cos));
            int available = timeline() - TOP - 36;
            scale = Math.min((width - 2 * EDGE) / span, available / (span * depth + rise * up));
            originY = TOP + 14 + (available + rise * up * scale) / 2;
        }

        double x(double dx, double dz) {
            return width / 2.0 + (dx * cos - dz * sin) * scale;
        }

        double base(double dx, double dz) {
            return originY + (dx * sin + dz * cos) * depth * scale;
        }

        double y(double base, Sample p) {
            return base - (p.y - floor) * up * scale;
        }
    }

    private void drawTrack(Sample cursor) {
        View view = new View();
        Ui.panel(EDGE - 2, timeline(), width - 2 * EDGE + 4, 34);
        BufferBuilder lines = Ui.beginLines(1);
        for (int i = -5; i <= 5; i++) {
            double d = i * radius / 5;
            int color = i == 0 ? Ui.FRAME : Ui.FRAME_DARK;
            Ui.line(lines, view.x(d, -radius), view.base(d, -radius), view.x(d, radius), view.base(d, radius), color);
            Ui.line(lines, view.x(-radius, d), view.base(-radius, d), view.x(radius, d), view.base(radius, d), color);
        }
        Ui.endLines();

        lines = Ui.beginLines(2);
        double prevX = 0, prevY = 0, prevBase = 0;
        for (int i = 0; i < track.size(); i++) {
            Sample p = track.get(i);
            double x = view.x(p.x - centerX, p.z - centerZ);
            double base = view.base(p.x - centerX, p.z - centerZ);
            double y = view.y(base, p);
            if (i > 0) {
                boolean flown = track.tickAt(i) <= tick;
                Ui.line(lines, prevX, prevBase, x, base, Ui.FRAME_DARK);
                Ui.line(lines, prevX, prevY, x, y, flown ? Ui.OK : Ui.FAINT);
                Ui.line(lines, timeX(track.tickAt(i - 1)), graphY(track.get(i - 1)),
                        timeX(track.tickAt(i)), graphY(p), flown ? Ui.FRIENDLY : Ui.FAINT);
            }
            prevX = x;
            prevY = y;
            prevBase = base;
        }

        int x = (int) Math.round(view.x(cursor.x - centerX, cursor.z - centerZ));
        double base = view.base(cursor.x - centerX, cursor.z - centerZ);
        int y = (int) Math.round(view.y(base, cursor));
        Ui.line(lines, x, base, x, y, Ui.WARN);
        Ui.endLines();
        Ui.brackets(x, y, 5, 5, 3, Ui.SELECT);
        Ui.block(x - 1, y - 1, x + 2, y + 2, Ui.TEXT);
        Ui.vline((int) timeX(tick), timeline(), timeline() + 34, Ui.WARN);
    }

    private void togglePlay() {
        if (tick == track.duration()) {
            tick = 0;
        }
        playing = !playing;
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button == play) {
            togglePlay();
        } else if (button == speed) {
            rate = rate == 8 ? 1 : rate * 2;
            speed.displayString = rate + "x";
        } else {
            mc.displayGuiScreen(null);
        }
    }

    private void seek(double target) {
        playing = false;
        tick = Math.max(0, Math.min(track.duration(), target));
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_SPACE) {
            togglePlay();
        } else if (keyCode == Keyboard.KEY_LEFT || keyCode == Keyboard.KEY_RIGHT) {
            seek(tick + (keyCode == Keyboard.KEY_LEFT ? -20 : 20));
        } else {
            super.keyTyped(typedChar, keyCode);
        }
    }

    @Override
    protected void mouseClicked(int x, int y, int button) throws IOException {
        super.mouseClicked(x, y, button);
        if (button == 0) {
            scrubbing = y >= timeline() && y < timeline() + 34;
            rotating = y >= TOP && y < timeline() - 11;
            dragX = x;
            dragY = y;
            mouseClickMove(x, y, button, 0);
        }
    }

    @Override
    protected void mouseClickMove(int x, int y, int button, long elapsed) {
        if (button == 0 && scrubbing) {
            seek((double) (x - EDGE) * track.duration() / (width - 2 * EDGE));
        } else if (button == 0 && rotating) {
            yaw += (x - dragX) * 0.015;
            tilt = Math.max(0.08, Math.min(Math.PI / 2, tilt + (y - dragY) * 0.015));
            dragX = x;
            dragY = y;
        }
    }
}
