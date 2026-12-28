package io.github.duckysmacky.combatdrones.common.network.toserver;

import io.github.duckysmacky.combatdrones.common.physics.Route;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlannerSubmitPacketTest {
    @Test
    void aRemoteSessionAllowsIndependentLaunchButBlocksApplyAndLaunchAndFly() {
        Route route = Route.empty(Route.TerminalAction.LOITER);

        assertTrue(PlannerSubmitPacket.forRamp(1, route, true, false).allowedDuringSession(true));
        assertFalse(PlannerSubmitPacket.forRamp(1, route, true, true).allowedDuringSession(false));
        assertFalse(PlannerSubmitPacket.forRamp(1, route, false, false).allowedDuringSession(false));
        assertFalse(PlannerSubmitPacket.forUnit(1, route).allowedDuringSession(false));
    }

    @Test
    void recallIsAllowedWhileViewingButBlockedDuringManualControl() {
        PlannerSubmitPacket recall = PlannerSubmitPacket.forRecall(1);
        assertTrue(recall.allowedDuringSession(false));
        assertFalse(recall.allowedDuringSession(true));
    }
}
