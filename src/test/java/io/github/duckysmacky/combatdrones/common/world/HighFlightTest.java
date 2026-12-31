package io.github.duckysmacky.combatdrones.common.world;

import com.google.common.collect.ImmutableSetMultimap;
import net.minecraft.entity.Entity;
import net.minecraft.entity.MoverType;
import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.common.ForgeChunkManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Vanilla's own entity tick, for a unit crossing into chunks that are forced but that nobody has loaded. */
class HighFlightTest {
    private static final int TICKS = 100;

    @BeforeAll
    static void registerBlocks() {
        Bootstrap.register();
    }

    @Test
    void belowTheBuildHeightMovingLoadsTheChunk() {
        assertEquals(TICKS, ticksFlown(200, false));
    }

    @Test
    void aboveItAUnitFreezesInTheFirstUnloadedChunk() {
        assertEquals(16, ticksFlown(300, false));
    }

    @Test
    void theAnchorKeepsItFlying() {
        assertEquals(TICKS, ticksFlown(300, true));
    }

    private static int ticksFlown(double y, boolean anchored) {
        TestWorld world = new TestWorld();
        Flyer flyer = new Flyer(world, anchored);
        flyer.setPosition(0.5, y, 0.5);
        world.getChunk(0, 0).addEntity(flyer);

        for (int tick = 0; tick < TICKS; tick++) {
            world.updateEntity(flyer);
        }
        return flyer.ticksExisted;
    }

    private static final class Flyer extends Entity {
        private final ChunkAnchor anchor = new ChunkAnchor(this);
        private final boolean anchored;

        Flyer(World world, boolean anchored) {
            super(world);
            this.anchored = anchored;
        }

        @Override
        public void onUpdate() {
            super.onUpdate();
            move(MoverType.SELF, 1, 0, 0);
            if (anchored) {
                anchor.loadOwnChunk();
            }
        }

        @Override
        protected void entityInit() {
        }

        @Override
        protected void readEntityFromNBT(NBTTagCompound compound) {
        }

        @Override
        protected void writeEntityToNBT(NBTTagCompound compound) {
        }
    }

    /** Every chunk on the way is forced; one is loaded only once something asks for it, as on a server. */
    private static final class TestWorld extends World {
        private final Map<ChunkPos, Chunk> loaded = new HashMap<>();

        TestWorld() {
            super(null, new WorldInfo(new WorldSettings(0, GameType.SURVIVAL, false, false, WorldType.FLAT), "test"),
                    new WorldProviderSurface(), new Profiler(), false);
            provider.setWorld(this);
        }

        @Override
        protected IChunkProvider createChunkProvider() {
            return null;
        }

        @Override
        protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
            return loaded.containsKey(new ChunkPos(x, z));
        }

        @Override
        public Chunk getChunk(int x, int z) {
            return loaded.computeIfAbsent(new ChunkPos(x, z), pos -> new Chunk(this, x, z));
        }

        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public ImmutableSetMultimap<ChunkPos, ForgeChunkManager.Ticket> getPersistentChunks() {
            ImmutableSetMultimap.Builder forced = ImmutableSetMultimap.builder();
            for (int x = 0; x <= TICKS >> 4; x++) {
                forced.put(new ChunkPos(x, 0), "ticket");
            }
            return forced.build();
        }
    }
}
