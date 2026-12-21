package io.github.duckysmacky.combatdrones.client;

/** The part of the world shown on the radar screen, independent of the latest scan. */
final class RadarViewport {
    double centerX;
    double centerZ;
    private double zoom = 1;

    RadarViewport(double centerX, double centerZ) {
        this.centerX = centerX;
        this.centerZ = centerZ;
    }

    double visibleBlocks(int scanSize) {
        return scanSize / zoom;
    }

    void zoom(int wheel) {
        if (wheel != 0) {
            zoom = Math.max(0.25, Math.min(16, zoom * (wheel > 0 ? 1.25 : 0.8)));
        }
    }

    void pan(int deltaX, int deltaY, double scale) {
        centerX -= deltaX / scale;
        centerZ -= deltaY / scale;
    }

    int screenX(double worldX, double midX, double scale) {
        return (int) Math.round(midX + (worldX - centerX) * scale);
    }

    int screenY(double worldZ, double midY, double scale) {
        return (int) Math.round(midY + (worldZ - centerZ) * scale);
    }
}
