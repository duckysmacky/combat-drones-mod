package io.github.duckysmacky.combatdrones.server.system;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RemoteSessionsTest {
    @Test
    void findsACallerAnywhereOnTheStack() {
        Runnable deeper = () -> assertTrue(RemoteSessions.isCalledFrom(String.class, RemoteSessionsTest.class));
        deeper.run();

        assertFalse(RemoteSessions.isCalledFrom(String.class));
    }
}
