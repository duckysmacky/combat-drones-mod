package io.github.duckysmacky.combatdrones.common.network.toclient;

import io.github.duckysmacky.combatdrones.common.config.ItemsConfig;
import io.github.duckysmacky.combatdrones.common.network.toclient.RadarScanPacket.Affiliation;
import io.github.duckysmacky.combatdrones.common.network.toclient.RadarScanPacket.Contact;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RadarScanPacketTest {
    @Test
    void aScanKeepsItsOriginAndEachContactsPositionModelHeadingAndAffiliation() {
        RadarScanPacket scan = new RadarScanPacket(false, -1, 29999900.5, -250.25, ItemsConfig.radarSize, 40,
                Arrays.asList(new Contact(-1024, 1024, -90, "viper", Affiliation.OWN),
                        new Contact(42.5F, -31, 174.5F, "standard_drone", Affiliation.TEAM),
                        new Contact(0, -256, 0, "interceptor_missile", Affiliation.ENEMY)));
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
            assertEquals(scan.size, decoded.size);
            assertEquals(40, decoded.interval);
            assertEquals(scan.contacts.size(), decoded.contacts.size());
            for (int i = 0; i < scan.contacts.size(); i++) {
                Contact expected = scan.contacts.get(i);
                Contact actual = decoded.contacts.get(i);
                assertEquals(expected.x, actual.x);
                assertEquals(expected.z, actual.z);
                assertEquals(expected.heading, actual.heading);
                assertEquals(expected.model, actual.model);
                assertEquals(expected.affiliation, actual.affiliation);
            }
        } finally {
            buffer.release();
        }
    }
}
