package io.github.duckysmacky.combatdrones.client.gui.map;

/** The part of the world shown on the radar screen, independent of the latest scan. */
public final class RadarViewport {
    public double centerX;
    public double centerZ;
    private double zoom = 1;

    public RadarViewport(double centerX, double centerZ) {
        this.centerX = centerX;
        this.centerZ = centerZ;
    }

    public double visibleBlocks(int scanSize) {
        return scanSize / zoom;
    }

    public void zoom(int wheel) {
        if (wheel != 0) {
            zoom = Math.max(0.25, Math.min(16, zoom * (wheel > 0 ? 1.25 : 0.8)));
        }
    }

    public void pan(int deltaX, int deltaY, double scale) {
        centerX -= deltaX / scale;
        centerZ -= deltaY / scale;
    }

    public int screenX(double worldX, double midX, double scale) {
        return (int) Math.round(midX + (worldX - centerX) * scale);
    }

    public int screenY(double worldZ, double midY, double scale) {
        return (int) Math.round(midY + (worldZ - centerZ) * scale);
    }
}
