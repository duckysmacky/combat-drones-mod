package io.github.duckysmacky.combatdrones.common.item;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ItemPilotDetectorTest {
    @Test
    void deathDropsOnlyThatPilotsBodies() {
        UUID dead = UUID.randomUUID();
        UUID alive = UUID.randomUUID();
        Map<Integer, UUID> bodies = new HashMap<>();
        bodies.put(1, dead);
        bodies.put(2, alive);

        assertEquals(Collections.singletonList(1), ItemPilotDetector.forget(bodies, dead));
        assertEquals(Collections.singleton(2), bodies.keySet());
        assertEquals(Collections.emptyList(), ItemPilotDetector.forget(bodies, dead));
    }
}
