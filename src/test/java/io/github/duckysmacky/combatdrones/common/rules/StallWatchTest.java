package io.github.duckysmacky.combatdrones.common.rules;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StallWatchTest {
    @Test
    void aTickingEntityIsNeverReported() {
        StallWatch watch = new StallWatch(2, 3);
        for (int tick = 0; tick < 50; tick++) {
            assertFalse(watch.check(tick));
        }
    }

    @Test
    void aStalledOneIsReportedAfterTheDelayThenOnlyNowAndThen() {
        StallWatch watch = new StallWatch(2, 3);
        assertFalse(watch.check(7)); // first sight
        assertFalse(watch.check(7));
        assertTrue(watch.check(7));
        assertFalse(watch.check(7));
        assertFalse(watch.check(7));
        assertTrue(watch.check(7));
    }

    @Test
    void movingOnStartsOver() {
        StallWatch watch = new StallWatch(2, 3);
        watch.check(7);
        watch.check(7);
        assertFalse(watch.check(8));
        assertFalse(watch.check(8));
        assertTrue(watch.check(8));
    }
}
