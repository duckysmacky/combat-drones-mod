package io.github.duckysmacky.combatdrones.client.gui.map;

/** World-to-screen pan/zoom viewport shared by the mission planner, missile tablet and drone radar maps. */
public final class MapViewport {
    private static final double ZOOM_IN = 1.25;
    private static final double ZOOM_OUT = 0.8;

    public double centerX;
    public double centerZ;
    private double scale;
    private final double minScale;
    private final double maxScale;

    public MapViewport(double centerX, double centerZ, double initialScale, double minScale, double maxScale) {
        this.centerX = centerX;
        this.centerZ = centerZ;
        this.minScale = minScale;
        this.maxScale = maxScale;
        this.scale = clamp(initialScale);
    }

    public void centerOn(double worldX, double worldZ) {
        centerX = worldX;
        centerZ = worldZ;
    }

    public double getScale() {
        return scale;
    }

    public void setScale(double scale) {
        this.scale = clamp(scale);
    }

    public double visibleBlocks(double baseSize) {
        return baseSize / scale;
    }

    public void zoom(int wheel) {
        if (wheel != 0) {
            scale = clamp(scale * (wheel > 0 ? ZOOM_IN : ZOOM_OUT));
        }
    }

    public void pan(int deltaX, int deltaY) {
        pan(deltaX, deltaY, scale);
    }

    public void pan(int deltaX, int deltaY, double pixelsPerBlock) {
        centerX -= deltaX / pixelsPerBlock;
        centerZ -= deltaY / pixelsPerBlock;
    }

    public double toScreenX(double worldX, double midX) {
        return toScreenX(worldX, midX, scale);
    }

    public double toScreenY(double worldZ, double midY) {
        return toScreenY(worldZ, midY, scale);
    }

    public double toScreenX(double worldX, double midX, double pixelsPerBlock) {
        return midX + (worldX - centerX) * pixelsPerBlock;
    }

    public double toScreenY(double worldZ, double midY, double pixelsPerBlock) {
        return midY + (worldZ - centerZ) * pixelsPerBlock;
    }

    public int screenX(double worldX, double midX) {
        return (int) Math.round(toScreenX(worldX, midX, scale));
    }

    public int screenY(double worldZ, double midY) {
        return (int) Math.round(toScreenY(worldZ, midY, scale));
    }

    public int screenX(double worldX, double midX, double pixelsPerBlock) {
        return (int) Math.round(toScreenX(worldX, midX, pixelsPerBlock));
    }

    public int screenY(double worldZ, double midY, double pixelsPerBlock) {
        return (int) Math.round(toScreenY(worldZ, midY, pixelsPerBlock));
    }

    public double toWorldX(int screenX, double midX) {
        return centerX + (screenX - midX) / scale;
    }

    public double toWorldZ(int screenY, double midY) {
        return centerZ + (screenY - midY) / scale;
    }

    private double clamp(double value) {
        return Math.max(minScale, Math.min(maxScale, value));
    }
}
