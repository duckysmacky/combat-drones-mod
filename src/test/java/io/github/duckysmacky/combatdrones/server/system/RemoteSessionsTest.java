package io.github.duckysmacky.combatdrones.server.system;

import net.minecraft.util.DamageSource;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RemoteSessionsTest {
    private final UUID player = UUID.randomUUID();

    @AfterEach
    void clearHits() {
        RemoteSessions.clearRetracks();
    }

    @Test
    void findsACallerAnywhereOnTheStack() {
        Runnable deeper = () -> assertTrue(RemoteSessions.isCalledFrom(String.class, RemoteSessionsTest.class));
        deeper.run();

        assertFalse(RemoteSessions.isCalledFrom(String.class));
    }

    @Test
    void blocksRiderDamageEvenWhenItBypassesArmourOrCreativeMode() {
        DamageSource blast = new DamageSource("custom").setExplosion().setDamageBypassesArmor()
                .setDamageIsAbsolute().setDamageAllowedInCreativeMode();

        assertTrue(RemoteSessions.blocksDamage(player, true, null, blast, 20));
        assertTrue(RemoteSessions.blocksDamage(player, true, null, DamageSource.MAGIC, 6));
        assertTrue(RemoteSessions.blocksDamage(player, true, null, DamageSource.OUT_OF_WORLD, 4));
    }

    @Test
    void allowsKillAndOnlyTheHitForwardedByThisBody() {
        assertFalse(RemoteSessions.blocksDamage(player, true, null, DamageSource.OUT_OF_WORLD, Float.MAX_VALUE));
        assertFalse(RemoteSessions.blocksDamage(player, true, DamageSource.OUT_OF_WORLD, DamageSource.OUT_OF_WORLD, 4));

        DamageSource bodyHit = new DamageSource("blast").setExplosion();
        assertFalse(RemoteSessions.blocksDamage(player, true, bodyHit, bodyHit, 12));
        assertTrue(RemoteSessions.blocksDamage(player, true, bodyHit, new DamageSource("blast").setExplosion(), 12));
    }

    @Test
    void blocksOnlyTheSameHitForTheSamePlayerUntilTheNextTick() {
        DamageSource bullet = new DamageSource("bullet");
        DamageSource blast = new DamageSource("blast").setExplosion();
        RemoteSessions.rememberVehicleHit(player, bullet);
        RemoteSessions.rememberVehicleHit(player, blast);

        assertTrue(RemoteSessions.blocksDamage(player, false, null, bullet, 100));
        assertTrue(RemoteSessions.blocksDamage(player, false, null, blast, 20));
        assertFalse(RemoteSessions.blocksDamage(player, false, null, new DamageSource("bullet"), 100));
        assertFalse(RemoteSessions.blocksDamage(UUID.randomUUID(), false, null, bullet, 100));
        assertFalse(RemoteSessions.blocksDamage(player, true, bullet, bullet, 10));
        assertFalse(RemoteSessions.blocksDamage(player, false, null, DamageSource.OUT_OF_WORLD, Float.MAX_VALUE));

        RemoteSessions.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.START));
        assertFalse(RemoteSessions.blocksDamage(player, false, null, bullet, 100));
        assertFalse(RemoteSessions.blocksDamage(player, false, null, blast, 20));
    }

    @Test
    void sharedVanillaSourcesCanHurtThePlayerAtHomeImmediately() {
        for (DamageSource shared : new DamageSource[]{DamageSource.MAGIC, DamageSource.GENERIC, DamageSource.ON_FIRE, DamageSource.OUT_OF_WORLD}) {
            RemoteSessions.rememberVehicleHit(player, shared);
            assertFalse(RemoteSessions.blocksDamage(player, false, null, shared, 4));
            assertTrue(RemoteSessions.blocksDamage(player, true, null, shared, 4));
        }
    }
}
