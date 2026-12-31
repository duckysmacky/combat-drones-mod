package io.github.duckysmacky.combatdrones.common.rules;

/** Spots an entity whose tick counter has stopped advancing, and says when to report it so the log isn't flooded. */
public final class StallWatch {
    private final int reportAfter;
    private final int repeatEvery;
    private int lastTicks = -1;
    private int stalledChecks;

    /** Both in checks: how many without progress before the first report, and between that and each further one. */
    public StallWatch(int reportAfter, int repeatEvery) {
        this.reportAfter = reportAfter;
        this.repeatEvery = repeatEvery;
    }

    /** One check, with the entity's current tick count. Returns true when a report is due. */
    public boolean check(int ticksExisted) {
        if (ticksExisted != lastTicks) {
            lastTicks = ticksExisted;
            stalledChecks = 0;
            return false;
        }

        int overdue = ++stalledChecks - reportAfter;
        return overdue >= 0 && overdue % repeatEvery == 0;
    }
}
