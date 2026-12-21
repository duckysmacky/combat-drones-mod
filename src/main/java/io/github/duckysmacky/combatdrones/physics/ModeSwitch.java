package io.github.duckysmacky.combatdrones.physics;

/**
 * Reusable timed two-mode state machine for dual-mode aircraft (e.g. Gunship Flight <-> Gunner, and future
 * Bomber / UAV mode switches). Pure Java with no Minecraft dependencies so it can be unit-tested directly.
 *
 * <p>Primary mode ({@code secondary == false}) is manual flight; secondary mode ({@code secondary == true}) is the
 * aircraft's mission mode. Switching flips the active mode at the halfway point so camera/shader swaps can happen
 * behind an opaque transition curtain, and remembers the primary airspeed to restore on return.
 */
public final class ModeSwitch {
    public enum Event {
        NONE,
        /** Halfway point reached: active mode has just flipped to the target mode. */
        MIDPOINT,
        /** Transition timer finished (midpoint was already applied earlier). */
        FINISHED,
        /** Zero-duration switch: mode flipped and transition finished immediately. */
        INSTANT
    }

    private boolean secondary;
    private boolean switching;
    private boolean targetSecondary;
    private boolean midpointApplied;
    private int ticksRemaining;
    private int totalTicks;
    private double savedPrimarySpeed = -1;

    public boolean isSecondary() {
        return secondary;
    }

    public boolean isSwitching() {
        return switching;
    }

    public boolean getTargetSecondary() {
        return targetSecondary;
    }

    public int getTicksRemaining() {
        return ticksRemaining;
    }

    public int getTotalTicks() {
        return totalTicks;
    }

    public double getSavedPrimarySpeed() {
        return savedPrimarySpeed;
    }

    public void setSavedPrimarySpeed(double speed) {
        this.savedPrimarySpeed = speed;
    }

    /** Sets the active mode immediately (used for launch defaults and NBT loading), clearing any active transition. */
    public void setMode(boolean secondary) {
        this.secondary = secondary;
        cancel();
    }

    /**
     * Begins switching to {@code target} over {@code durationTicks}. Saves {@code currentSpeed} when leaving primary
     * mode so it can be restored on return.
     */
    public Event start(boolean target, int durationTicks, double currentSpeed) {
        if (switching || target == secondary) {
            return Event.NONE;
        }
        targetSecondary = target;
        if (target && currentSpeed > 0) {
            savedPrimarySpeed = currentSpeed;
        }
        if (durationTicks <= 0) {
            secondary = target;
            switching = false;
            midpointApplied = true;
            ticksRemaining = 0;
            totalTicks = 0;
            return Event.INSTANT;
        }
        switching = true;
        midpointApplied = false;
        ticksRemaining = durationTicks;
        totalTicks = durationTicks;
        return Event.NONE;
    }

    /** Advances the active transition by one server tick. */
    public Event tick() {
        if (!switching) {
            return Event.NONE;
        }
        ticksRemaining--;
        if (!midpointApplied && ticksRemaining <= totalTicks / 2) {
            midpointApplied = true;
            secondary = targetSecondary;
            if (ticksRemaining <= 0) {
                switching = false;
                totalTicks = 0;
                return Event.INSTANT;
            }
            return Event.MIDPOINT;
        }
        if (ticksRemaining <= 0) {
            switching = false;
            totalTicks = 0;
            return Event.FINISHED;
        }
        return Event.NONE;
    }

    /** Cancels an active transition, keeping whichever mode is currently active. */
    public void cancel() {
        switching = false;
        midpointApplied = false;
        ticksRemaining = 0;
        totalTicks = 0;
    }

    /** Saved primary speed clamped to {@code maxSpeed}, or -1 if none was recorded. */
    public double restoreSpeed(double maxSpeed) {
        return savedPrimarySpeed > 0 ? Math.min(maxSpeed, savedPrimarySpeed) : -1;
    }

    /** 0..1 progress of a synced transition given its completion tick and total tick length. */
    public static float progress(int readyTick, int length, int worldTick, float partialTicks) {
        if (length <= 0) {
            return 0.0F;
        }
        float remaining = readyTick - (worldTick + partialTicks);
        float value = 1.0F - remaining / length;
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    /** Remaining seconds of a synced transition given its completion tick and total tick length. */
    public static float secondsLeft(int readyTick, int length, int worldTick, float partialTicks) {
        if (length <= 0) {
            return 0.0F;
        }
        float remaining = readyTick - (worldTick + partialTicks);
        return Math.max(0.0F, remaining / 20.0F);
    }
}
