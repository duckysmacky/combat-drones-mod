package io.github.duckysmacky.combatdrones.common.rules;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Pure-Java seeker logic for aircraft-mounted homing missiles ({@code AIR_MISSILE}): checks whether a candidate
 * target lies inside the forward seeker cone and range, picks the closest angular match, and tracks lock-on progress
 * with a short grace window when the target momentarily slips out of the cone.
 */
public final class AirSeeker {
    /** One lockable target evaluated by {@link #pickBest}. */
    public static final class Candidate {
        public final int entityId;
        public final double angleDegrees;
        public final double distanceSq;

        public Candidate(int entityId, double angleDegrees, double distanceSq) {
            this.entityId = entityId;
            this.angleDegrees = angleDegrees;
            this.distanceSq = distanceSq;
        }
    }

    /**
     * Degrees between the aircraft's nose vector {@code (lookX, lookY, lookZ)} and the displacement
     * {@code (dx, dy, dz)} to a candidate target, or {@code -1} if outside {@code maxRange} or {@code coneDegrees}.
     */
    public static double angleInCone(double lookX, double lookY, double lookZ, double dx, double dy, double dz,
                                     double maxRange, double coneDegrees) {
        if (maxRange <= 0 || coneDegrees <= 0) {
            return -1;
        }
        double distSq = dx * dx + dy * dy + dz * dz;
        if (distSq <= 1.0E-9 || distSq > maxRange * maxRange) {
            return -1;
        }
        double angle = LockOnAttempt.angleBetween(lookX, lookY, lookZ, dx, dy, dz);
        return angle <= coneDegrees ? angle : -1;
    }

    /**
     * Picks the best target inside the seeker cone: smallest angle off the nose wins; near-ties break by closer
     * range. Returns null when {@code candidates} is empty.
     */
    @Nullable
    public static Candidate pickBest(List<Candidate> candidates) {
        Candidate best = null;
        for (Candidate candidate : candidates) {
            if (best == null || candidate.angleDegrees < best.angleDegrees - 0.25
                    || (Math.abs(candidate.angleDegrees - best.angleDegrees) <= 0.25 && candidate.distanceSq < best.distanceSq)) {
                best = candidate;
            }
        }
        return best;
    }

    /**
     * Stateful seeker for one aircraft: acquires a lock over {@code holdTicks}, holds it once locked while the target
     * stays in the cone (with {@code graceTicks} slack), and exposes {@link #getTargetId()} / {@link #getProgress()}.
     */
    public static final class Tracker {
        private final int graceTicks;
        @Nullable
        private LockOnAttempt seeking;
        private int lockedId = -1;
        private int lostTicks;

        public Tracker(int graceTicks) {
            this.graceTicks = Math.max(0, graceTicks);
        }

        public int getTargetId() {
            if (lockedId >= 0) {
                return lockedId;
            }
            return seeking != null && seeking.isRunning() ? seeking.getTarget() : -1;
        }

        public int getLockedId() {
            return lockedId;
        }

        public boolean isLocked() {
            return lockedId >= 0;
        }

        /** 0 = no target, (0, 1) = acquiring, 1 = locked. */
        public float getProgress() {
            if (lockedId >= 0) {
                return 1.0F;
            }
            if (seeking != null && seeking.isRunning()) {
                return Math.max(0.01F, (float) seeking.getProgress());
            }
            return 0.0F;
        }

        /** Drops any lock or acquisition immediately (weapon switched, out of ammo, flares, or pilot left). */
        public void reset() {
            seeking = null;
            lockedId = -1;
            lostTicks = 0;
        }

        /**
         * Advances the seeker by one tick.
         *
         * @param currentValid true when {@link #getTargetId()} is still alive, lockable, in cone, and in line of sight
         * @param nextCandidate best candidate entity ID to start seeking if idle, or {@code -1} if none
         * @param holdTicks ticks required to complete a lock
         */
        public void tick(boolean currentValid, int nextCandidate, int holdTicks) {
            if (lockedId >= 0) {
                if (currentValid) {
                    lostTicks = 0;
                } else if (++lostTicks > graceTicks) {
                    lockedId = -1;
                    lostTicks = 0;
                }
                return;
            }
            if (seeking != null && seeking.isRunning()) {
                int id = seeking.getTarget();
                LockOnAttempt.Result result = seeking.tick(currentValid, true);
                if (result == LockOnAttempt.Result.LOCKED) {
                    lockedId = id;
                    lostTicks = 0;
                    seeking = null;
                } else if (result == LockOnAttempt.Result.FAILED) {
                    seeking = null;
                }
                return;
            }
            if (nextCandidate >= 0) {
                if (holdTicks <= 1) {
                    lockedId = nextCandidate;
                    lostTicks = 0;
                } else {
                    seeking = new LockOnAttempt(holdTicks, graceTicks);
                    seeking.start(nextCandidate);
                }
            }
        }
    }
}
