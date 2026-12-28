package io.github.duckysmacky.combatdrones.common.network.toclient;

import io.github.duckysmacky.combatdrones.common.config.ModConfig;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TypeSyncPacketTest {
    @Test
    void syncsConfiguredTooltipStats() {
        double previousRamp = ModConfig.launchRampHealth;
        double previousRunway = ModConfig.runwayHealth;
        double previousRange = ModConfig.detectorRange;
        double previousArtilleryBlast = ModConfig.artilleryBlastPower;
        double previousAirCone = ModConfig.airMissileLockConeDegrees;
        double previousAirBlast = ModConfig.airMissileBlastPower;
        double previousDropInterval = ModConfig.crateDropIntervalTicks;
        ByteBuf buffer = Unpooled.buffer();
        try {
            ModConfig.launchRampHealth = 35.5;
            ModConfig.runwayHealth = 82;
            ModConfig.detectorRange = 72;
            ModConfig.artilleryBlastPower = 7.5;
            ModConfig.airMissileLockConeDegrees = 18.5;
            ModConfig.airMissileBlastPower = 3.25;
            ModConfig.crateDropIntervalTicks = 35;
            new TypeSyncPacket(Collections.emptyList()).toBytes(buffer);

            ModConfig.launchRampHealth = 20;
            ModConfig.runwayHealth = 20;
            ModConfig.detectorRange = 32;
            ModConfig.artilleryBlastPower = 6;
            ModConfig.airMissileLockConeDegrees = 14;
            ModConfig.airMissileBlastPower = 2.5;
            ModConfig.crateDropIntervalTicks = 20;
            TypeSyncPacket received = new TypeSyncPacket();
            received.fromBytes(buffer);
            received.applyEquipment();

            assertEquals(35.5, ModConfig.launchRampHealth);
            assertEquals(82, ModConfig.runwayHealth);
            assertEquals(72, ModConfig.detectorRange);
            assertEquals(7.5, ModConfig.artilleryBlastPower);
            assertEquals(18.5, ModConfig.airMissileLockConeDegrees);
            assertEquals(3.25, ModConfig.airMissileBlastPower);
            assertEquals(35, ModConfig.crateDropIntervalTicks);
        } finally {
            buffer.release();
            ModConfig.launchRampHealth = previousRamp;
            ModConfig.runwayHealth = previousRunway;
            ModConfig.detectorRange = previousRange;
            ModConfig.artilleryBlastPower = previousArtilleryBlast;
            ModConfig.airMissileLockConeDegrees = previousAirCone;
            ModConfig.airMissileBlastPower = previousAirBlast;
            ModConfig.crateDropIntervalTicks = previousDropInterval;
        }
    }
}
