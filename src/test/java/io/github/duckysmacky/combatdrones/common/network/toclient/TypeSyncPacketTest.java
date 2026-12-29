package io.github.duckysmacky.combatdrones.common.network.toclient;

import io.github.duckysmacky.combatdrones.common.config.AmmunitionConfig;
import io.github.duckysmacky.combatdrones.common.config.ItemsConfig;
import io.github.duckysmacky.combatdrones.common.config.StationsConfig;
import io.github.duckysmacky.combatdrones.common.config.WeaponsConfig;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TypeSyncPacketTest {
    @Test
    void syncsConfiguredTooltipStats() {
        double previousRamp = StationsConfig.launchRampHealth;
        double previousRunway = StationsConfig.runwayHealth;
        double previousRange = ItemsConfig.detectorRange;
        double previousArtilleryBlast = AmmunitionConfig.artilleryBlastPower;
        double previousAirCone = WeaponsConfig.airMissileLockConeDegrees;
        double previousAirBlast = AmmunitionConfig.airMissileBlastPower;
        ByteBuf buffer = Unpooled.buffer();
        try {
            StationsConfig.launchRampHealth = 35.5;
            StationsConfig.runwayHealth = 82;
            ItemsConfig.detectorRange = 72;
            AmmunitionConfig.artilleryBlastPower = 7.5;
            WeaponsConfig.airMissileLockConeDegrees = 18.5;
            AmmunitionConfig.airMissileBlastPower = 3.25;
            new TypeSyncPacket(Collections.emptyList()).toBytes(buffer);

            StationsConfig.launchRampHealth = 20;
            StationsConfig.runwayHealth = 20;
            ItemsConfig.detectorRange = 32;
            AmmunitionConfig.artilleryBlastPower = 6;
            WeaponsConfig.airMissileLockConeDegrees = 14;
            AmmunitionConfig.airMissileBlastPower = 2.5;
            TypeSyncPacket received = new TypeSyncPacket();
            received.fromBytes(buffer);
            received.applyEquipment();

            assertEquals(35.5, StationsConfig.launchRampHealth);
            assertEquals(82, StationsConfig.runwayHealth);
            assertEquals(72, ItemsConfig.detectorRange);
            assertEquals(7.5, AmmunitionConfig.artilleryBlastPower);
            assertEquals(18.5, WeaponsConfig.airMissileLockConeDegrees);
            assertEquals(3.25, AmmunitionConfig.airMissileBlastPower);
        } finally {
            buffer.release();
            StationsConfig.launchRampHealth = previousRamp;
            StationsConfig.runwayHealth = previousRunway;
            ItemsConfig.detectorRange = previousRange;
            AmmunitionConfig.artilleryBlastPower = previousArtilleryBlast;
            WeaponsConfig.airMissileLockConeDegrees = previousAirCone;
            AmmunitionConfig.airMissileBlastPower = previousAirBlast;
        }
    }
}
