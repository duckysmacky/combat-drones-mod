package io.github.duckysmacky.combatdrones.client.gui.map;

import io.github.duckysmacky.combatdrones.client.gui.hud.Ui;
import io.github.duckysmacky.combatdrones.client.render.model.GeoModels;
import io.github.duckysmacky.combatdrones.common.network.toclient.RadarScanPacket.Affiliation;
import io.github.duckysmacky.combatdrones.common.physics.Route;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.player.EnumPlayerModelParts;

import javax.annotation.Nullable;

/** Markers shared by the mission planner, missile tablet and drone radar maps, centred on a screen point. */
public final class MapIcons {
    /** Runways never draw at fewer pixels per block, so light and heavy stay recognisable zoomed out. */
    private static final double MIN_RUNWAY_SCALE = 3;
    private static final int TARMAC = 0xE023272E;

    /** Seen from above, the launching end at the bottom. */
    private static final String[] RAMP = {
            "#########",
            "#########",
            "#########",
            ".##...##.",
            ".##...##.",
            ".#######.",
            ".##...##.",
            ".##...##.",
            ".##...##.",
            ".##...##.",
            ".#######.",
            ".##...##.",
            ".##...##.",
            ".##...##.",
            ".##...##.",
            ".#######.",
            ".##...##.",
            ".##...##.",
            "..#...#..",
            "...#.#...",
            "....#....",
    };
    private static final String[] MISSILE_PAD = {
            "...#######...",
            "..#.......#..",
            ".#..#####..#.",
            "#..#.....#..#",
            "#.#.......#.#",
            "#.#..###..#.#",
            "#.#..###..#.#",
            "#.#..###..#.#",
            "#.#.......#.#",
            "#..#.....#..#",
            ".#..#####..#.",
            "..#.......#..",
            "...#######...",
    };
    private static final String[] LAUNCHER = {
            "...#####...",
            "...#...#...",
            "...#####...",
            "....###....",
            "###########",
            "#.........#",
            "#.#.#.#.#.#",
            "#.#.#.#.#.#",
            "#.#.#.#.#.#",
            "#.#.#.#.#.#",
            "#.#.#.#.#.#",
            "#.........#",
            "###########",
    };

    private MapIcons() {
    }

    /** Whose vehicle it is. */
    public static int color(Affiliation affiliation) {
        switch (affiliation) {
            case OWN: return Ui.OK;
            case TEAM: return Ui.FRIENDLY;
            default: return Ui.DANGER;
        }
    }

    /** The player's face and hat layer; the game hands out a default skin until theirs has loaded. */
    public static void playerHead(AbstractClientPlayer player, int x, int y) {
        Ui.rect(x - 5, y - 5, x + 5, y + 5, Ui.SHADE);
        Minecraft.getMinecraft().getTextureManager().bindTexture(player.getLocationSkin());
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.enableBlend();
        Gui.drawScaledCustomSizeModalRect(x - 4, y - 4, 8, 8, 8, 8, 8, 8, 64, 64);
        if (player.isWearing(EnumPlayerModelParts.HAT)) {
            Gui.drawScaledCustomSizeModalRect(x - 4, y - 4, 40, 8, 8, 8, 8, 8, 64, 64);
        }
    }

    /** A vehicle from above, {@code size} pixels long, in brackets of its owner's colour. */
    public static void vehicle(@Nullable String model, int x, int y, float heading, int size, Affiliation affiliation) {
        int half = size / 2 + 2;
        Ui.brackets(x, y, half, half, 4, color(affiliation));
        if (model != null) {
            GeoModels.renderTopDown(model, x, y, heading, size);
        }
    }

    public static void ramp(int x, int y, float heading) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0);
        GlStateManager.rotate(heading, 0, 0, 1);
        pixels(RAMP, 0, 0);
        GlStateManager.popMatrix();
    }

    public static void missilePad(int x, int y) {
        pixels(MISSILE_PAD, x, y);
    }

    public static void launcher(int x, int y) {
        pixels(LAUNCHER, x, y);
    }

    private static void pixels(String[] art, int x, int y) {
        int left = x - art[0].length() / 2;
        int top = y - art.length / 2;
        // Every backing first, so none covers a neighbouring pixel
        for (int pass = 0; pass < 2; pass++) {
            for (int row = 0; row < art.length; row++) {
                for (int column = 0; column < art[row].length(); column++) {
                    if (art[row].charAt(column) != '#') {
                        continue;
                    }
                    if (pass == 0) {
                        Ui.rect(left + column - 1, top + row - 1, left + column + 2, top + row + 2, Ui.SHADE);
                    } else {
                        Ui.rect(left + column, top + row, left + column + 1, top + row + 1, Ui.TEXT);
                    }
                }
            }
        }
    }

    /** {left, top, right, bottom} of a runway on screen. Runways lie along X or Z, so the strip is never tilted. */
    public static int[] runwayRect(Route.Runway strip, MapViewport viewport, double midX, double midY) {
        double scale = Math.max(viewport.getScale(), MIN_RUNWAY_SCALE);
        boolean alongX = Math.abs(strip.dirX()) > 0.5;
        double width = (alongX ? strip.length : strip.width) * scale;
        double height = (alongX ? strip.width : strip.length) * scale;
        int left = (int) Math.round(viewport.toScreenX(strip.pointX(strip.length / 2, 0), midX) - width / 2);
        int top = (int) Math.round(viewport.toScreenY(strip.pointZ(strip.length / 2, 0), midY) - height / 2);
        return new int[] {left, top, left + (int) Math.round(width), top + (int) Math.round(height)};
    }

    /** The bar across the end of {@code rect} that planes take off from and land over. */
    static int[] thresholdRect(Route.Runway strip, int[] rect) {
        int[] bar = rect.clone();
        boolean alongX = Math.abs(strip.dirX()) > 0.5;
        int near = alongX ? 0 : 1;
        if ((alongX ? strip.dirX() : strip.dirZ()) > 0) {
            bar[near + 2] = bar[near] + 2;
        } else {
            bar[near] = bar[near + 2] - 2;
        }
        return bar;
    }

    /** Tarmac edged in {@code color}: a free strip has its centreline, a picked one a second edge. */
    public static void runway(Route.Runway strip, int[] rect, int color, boolean free, boolean picked) {
        int left = rect[0];
        int top = rect[1];
        int right = rect[2];
        int bottom = rect[3];
        Ui.rect(left, top, right, bottom, TARMAC);
        if (free && Math.abs(strip.dirX()) > 0.5) {
            for (int x = left + 4; x < right - 2; x += 5) {
                Ui.rect(x, (top + bottom) / 2, Math.min(x + 3, right - 2), (top + bottom) / 2 + 1, color);
            }
        } else if (free) {
            for (int y = top + 4; y < bottom - 2; y += 5) {
                Ui.rect((left + right) / 2, y, (left + right) / 2 + 1, Math.min(y + 3, bottom - 2), color);
            }
        }
        Ui.outline(left, top, right - left, bottom - top, color);
        int[] bar = thresholdRect(strip, rect);
        Ui.rect(bar[0], bar[1], bar[2], bar[3], color);
        if (picked) {
            Ui.outline(left - 2, top - 2, right - left + 4, bottom - top + 4, color);
        }
    }
}
