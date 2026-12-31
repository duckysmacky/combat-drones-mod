package io.github.duckysmacky.combatdrones.common.world;

import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityBomb;
import net.minecraft.entity.Entity;
import net.minecraft.init.Bootstrap;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;

class ChunkAnchorTest {
    @Test
    void anEntityThatDiedInItsOwnTickTakesNoNewTicket() {
        Bootstrap.register();
        Entity entity = new EntityBomb(null);
        entity.isDead = true;

        ChunkAnchor anchor = new ChunkAnchor(entity);
        anchor.hold(0, 0); // asking Forge for a ticket would throw here: no world, no mod container
        assertFalse(anchor.hasTicket());
    }
}
