package io.github.duckysmacky.combatdrones.server.system;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Collection;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerStopTest {
    @Test
    void clearsStateThatWouldReachTheNextServer() throws ReflectiveOperationException {
        assertCleared(ReconIntel.class, ReconIntel::clear, "DOTS", "LOCK_ONS", "WARNED_UNTIL", "SHOWING");
        assertCleared(RemoteSessions.class, RemoteSessions::clearRetracks, "RETRACK_UNTIL", "RETRACK_NOW", "VEHICLE_HITS");
        assertCleared(PlannerServer.class, PlannerServer::clearPendingMarks, "PENDING_MARKS");
    }

    @SuppressWarnings("unchecked")
    private static void assertCleared(Class<?> owner, Runnable clear, String... names) throws ReflectiveOperationException {
        for (String name : names) {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            Object state = field.get(null);

            if (state instanceof Map) {
                ((Map<Object, Object>) state).put(new Object(), null);
                clear.run();
                assertTrue(((Map<?, ?>) state).isEmpty(), name);
            } else {
                ((Collection<Object>) state).add(new Object());
                clear.run();
                assertTrue(((Collection<?>) state).isEmpty(), name);
            }
        }
    }
}
