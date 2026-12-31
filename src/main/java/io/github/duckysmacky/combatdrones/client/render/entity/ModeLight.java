package io.github.duckysmacky.combatdrones.client.render.entity;

/**
 * The lamps that tell onlookers a dual-mode aircraft is in its secondary mode. Positions are blocks from the model
 * centre in render space (+Z nose, -X starboard), i.e. geo.json pixels (-x, y, -z) / 16.
 */
enum ModeLight {
    /** Blue pulse around the recon camera ball. */
    SCAN(new int[] {30, 110, 255}, new int[] {190, 230, 255}, 0.45, 0.011, 24, 0.25,
            new double[] {0, -4.0 / 16, 10.0 / 16}),
    /** Steady red glint at the starboard cannon muzzle. */
    GUNNER(new int[] {255, 20, 10}, new int[] {255, 110, 80}, 0.45, 0.0105, 35, 0.75,
            new double[] {-17.0 / 16, -3.0 / 16, 23.75 / 16});

    final int[] halo;
    final int[] core;
    final double[][] points;
    private final double minRadius;
    private final double radiusPerBlock;
    private final int periodTicks;
    private final double dimmest;

    ModeLight(int[] halo, int[] core, double minRadius, double radiusPerBlock, int periodTicks, double dimmest,
              double[]... points) {
        this.halo = halo;
        this.core = core;
        this.minRadius = minRadius;
        this.radiusPerBlock = radiusPerBlock;
        this.periodTicks = periodTicks;
        this.dimmest = dimmest;
        this.points = points;
    }

    /** Brightness at {@code time} ticks, between the dimmest level and 1. */
    double pulse(double time) {
        return dimmest + (1 - dimmest) * (0.5 - 0.5 * Math.cos(2 * Math.PI * time / periodTicks));
    }

    /** Halo radius in blocks, growing with distance so it stays readable from the ground. */
    double radius(double distance) {
        return Math.max(minRadius, distance * radiusPerBlock);
    }
}
