package io.github.duckysmacky.combatdrones.common.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AmmoLoadingTest {
    @Test
    void regularReloadTakesOneItem() {
        assertEquals(1, AmmoLoading.itemsToLoad(100, 30, 20, false));
        assertEquals(0, AmmoLoading.itemsToLoad(100, 30, 0, false));
    }

    @Test
    void bulkReloadUsesOnlyEnoughItemsToFillAndStopsWhenTheStackRunsOut() {
        assertEquals(4, AmmoLoading.itemsToLoad(100, 30, 20, true));
        assertEquals(2, AmmoLoading.itemsToLoad(100, 30, 2, true));
        assertEquals(1, AmmoLoading.itemsToLoad(5, 30, 20, true));
        assertEquals(0, AmmoLoading.itemsToLoad(0, 30, 20, true));
    }
}
