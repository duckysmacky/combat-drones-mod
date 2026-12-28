package io.github.duckysmacky.combatdrones.common.physics;

/**
 * How a free-falling bomb, or a crate under its parachute, travels after release: the same per-tick steps the entity
 * takes (gravity, move, drag), so the planner's landing estimate and the bombsight agree with what actually falls.
 */
public final class BombBallistics {
    /** Blocks/tick^2. */
    public static final double GRAVITY = 0.04;
    /** Share of velocity kept each tick. */
    public static final double DRAG = 0.98;
    /** A bomb goes off by itself after this many ticks. */
    public static final int FUSE_TICKS = 200;
    /** Under a parachute: share of the speed along the ground and of the sink rate kept each tick (sinks at 6 blocks/s). */
    public static final double CHUTE_DRAG_ALONG = 0.95;
    public static final double CHUTE_DRAG_DOWN = 0.87;

    /** Where it comes down: how far ahead of the release point, and after how many ticks. */
    public static final class Fall {
        public final double forward;
        public final int ticks;

        Fall(double forward, int ticks) {
            this.forward = forward;
            this.ticks = ticks;
        }
    }

    private BombBallistics() {
    }

    /**
     * A bomb released {@code height} blocks above the ground, moving {@code forwardSpeed} along the ground and
     * {@code verticalSpeed} upward (blocks/tick). A bomb still in the air when its fuse runs out stops there.
     */
    public static Fall fall(double forwardSpeed, double verticalSpeed, double height) {
        return fall(forwardSpeed, verticalSpeed, height, DRAG, DRAG, FUSE_TICKS);
    }

    /** A crate released the same way, its parachute open from the start. */
    public static Fall parachuteFall(double forwardSpeed, double verticalSpeed, double height) {
        return fall(forwardSpeed, verticalSpeed, height, CHUTE_DRAG_ALONG, CHUTE_DRAG_DOWN, Integer.MAX_VALUE);
    }

    private static Fall fall(double forwardSpeed, double verticalSpeed, double height, double dragAlong, double dragDown, int maxTicks) {
        double forward = 0;
        double fallen = 0;
        int ticks = 0;
        while (fallen < height && ticks < maxTicks) {
            verticalSpeed -= GRAVITY;
            fallen -= verticalSpeed;
            forward += forwardSpeed;
            forwardSpeed *= dragAlong;
            verticalSpeed *= dragDown;
            ticks++;
        }
        return new Fall(forward, ticks);
    }
}
