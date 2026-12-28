package io.github.duckysmacky.combatdrones.common.physics;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FiberLineTest {
    private static final FiberLine.Ground FLAT = (x, y, z) -> 64;
    private static final int NONE = Integer.MIN_VALUE;

    private static FiberLine straight(double length) {
        FiberLine line = new FiberLine(0, 70, 0, 100, FLAT);
        line.extendTo(length, 70, 0, 1000, 100, FLAT);
        return line;
    }

    private static double[] at(double x, double y, double z) {
        return new double[]{x, y, z};
    }

    @Test
    void laysEvenNodesAndCountsTheLooseEnds() {
        FiberLine line = straight(31);
        assertEquals(11, line.getNodes().size());
        assertEquals(30, line.node(10).x, 1e-9);
        assertEquals(31, line.usedAt(at(31, 70, 0), null), 1e-9);
        assertEquals(33, line.usedAt(at(31, 70, 0), at(0, 70, 2)), 1e-9);
    }

    @Test
    void flyingBackUsesMoreFiber() {
        FiberLine line = straight(30);
        line.extendTo(0, 70, 0, 1000, 120, FLAT);
        assertEquals(60, line.usedAt(at(0, 70, 0), null), 1e-9);
    }

    @Test
    void stopsLayingWhenTheSpoolIsEmpty() {
        FiberLine line = new FiberLine(0, 70, 0, 0, FLAT);
        line.extendTo(100000, 70, 0, 30, 0, FLAT);
        line.extendFrom(-100000, 70, 0, 30, 0, FLAT);
        assertEquals(11, line.getNodes().size());
        assertTrue(line.usedAt(at(100000, 70, 0), null) > 30);
    }

    @Test
    void walkingPilotPaysOutFiberAndKeepsIds() {
        FiberLine line = straight(30);
        line.extendFrom(0, 70, -10, 1000, 120, FLAT);
        assertEquals(-3, line.firstId());
        assertEquals(10, line.lastId());
        assertEquals(30, line.node(10).x, 1e-9, "the drone's end keeps its ids");
        assertEquals(-9, line.first().z, 1e-9);
        assertEquals(40, line.usedAt(at(30, 70, 0), at(0, 70, -10)), 1e-9);

        line.dropFirst(0, 70, -10, 130, FLAT);
        assertEquals(-4, line.firstId());
        assertEquals(40, line.usedAt(at(30, 70, 0), null), 1e-9);
    }

    @Test
    void nodesSinkToTheGround() {
        FiberLine line = straight(30);
        FiberLine.Node node = line.node(5);
        assertEquals(70, node.heightAt(100), 1e-9);
        assertEquals(68.5, node.heightAt(110), 1e-9);
        assertEquals(64, node.heightAt(1000), 1e-9);
        assertEquals(64, line.first().heightAt(1000), 1e-9);
    }

    @Test
    void touchingFindsTheStretchWhereItLiesNow() {
        FiberLine line = straight(30);
        double[] drone = at(31, 70, 0);
        double[] above = at(16, 66, 0);
        double[] below = at(16, 63, 0);
        assertEquals(5, line.touching(above, below, 0.3, drone, null, 1000));
        assertEquals(NONE, line.touching(above, below, 0.3, drone, null, 100), "still up in the air");
        assertEquals(NONE, line.touching(at(16, 66, 1), at(16, 63, 1), 0.3, drone, null, 1000), "passes beside it");
        assertEquals(10, line.touching(at(31, 71, 0), at(31, 69, 0), 0.3, drone, null, 1000), "the stretch to the drone");
        assertEquals(0, line.touching(at(-2, 66, 0), at(-2, 63, 0), 0.3, drone, at(-4, 64, 0), 1000), "the stretch to the pilot");
        assertEquals(NONE, line.touching(at(-2, 66, 0), at(-2, 63, 0), 0.3, drone, null, 1000), "no pilot holding it");
    }

    @Test
    void segmentDistanceHandlesParallelAndZeroLengthSegments() {
        double[] a = at(0, 0, 0);
        double[] b = at(10, 0, 0);
        assertEquals(2, FiberLine.segmentDistance(a, b, at(0, 2, 0), at(10, 2, 0)), 1e-9);
        assertEquals(3, FiberLine.segmentDistance(a, b, at(13, 0, 0), at(20, 0, 0)), 1e-9);
        assertEquals(2, FiberLine.segmentDistance(a, a, at(0, 2, 0), at(0, 2, 0)), 1e-9);
        assertEquals(1, FiberLine.segmentDistance(a, b, at(5, 1, -5), at(5, 1, 5)), 1e-9);
    }

    @Test
    void savesAndLoads() {
        FiberLine line = straight(31);
        line.dropFirst(0, 70, -2, 100, FLAT);
        FiberLine copy = FiberLine.load(line.save());
        assertEquals(line.getNodes().size(), copy.getNodes().size());
        assertEquals(33, copy.usedAt(at(31, 70, 0), null), 1e-6);
        assertEquals(64, copy.node(5).heightAt(1000), 1e-6);
        assertNull(FiberLine.load(new int[0]));
    }
}
