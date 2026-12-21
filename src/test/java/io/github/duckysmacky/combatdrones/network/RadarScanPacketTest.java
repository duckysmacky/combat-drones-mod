package io.github.duckysmacky.combatdrones.network;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.util.math.Vec2f;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RadarScanPacketTest {
    @Test
    void aFullWidthScanKeepsItsOriginAndSignedContactOffsets() {
        RadarScanPacket scan = new RadarScanPacket(false, -1, 29999900.5, -250.25, 256, 40,
                Arrays.asList(new Vec2f(-128, 128), new Vec2f(42.5F, -31)));
        RadarScanPacket decoded = new RadarScanPacket();
        ByteBuf buffer = Unpooled.buffer();
        try {
            scan.toBytes(buffer);
            decoded.fromBytes(buffer);
            assertFalse(buffer.isReadable());
            assertFalse(decoded.open);
            assertTrue(decoded.forOpen().open);
            assertEquals(-1, decoded.dimension);
            assertEquals(29999900.5, decoded.x);
            assertEquals(-250.25, decoded.z);
            assertEquals(256, decoded.size);
            assertEquals(40, decoded.interval);
            assertEquals(2, decoded.contacts.size());
            assertEquals(-128.0F, decoded.contacts.get(0).x);
            assertEquals(128.0F, decoded.contacts.get(0).y);
            assertEquals(42.5F, decoded.contacts.get(1).x);
            assertEquals(-31.0F, decoded.contacts.get(1).y);
        } finally {
            buffer.release();
        }
    }
}
