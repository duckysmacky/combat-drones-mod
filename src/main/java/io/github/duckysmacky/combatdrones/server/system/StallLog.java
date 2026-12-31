package io.github.duckysmacky.combatdrones.server.system;

import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.github.duckysmacky.combatdrones.common.rules.StallWatch;
import net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.Map;
import java.util.WeakHashMap;

/** Logs aircraft the server has stopped ticking (they hang in the air), with the chunk state that decides it. */
@Mod.EventBusSubscriber(modid = CombatDrones.MOD_ID)
public final class StallLog {
    private static final int INTERVAL_TICKS = 20;
    private static final int REPORT_AFTER_CHECKS = 3;
    private static final int REPEAT_CHECKS = 300;

    private static final Map<Entity, StallWatch> WATCHES = new WeakHashMap<>();

    private StallLog() {
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (event.phase != TickEvent.Phase.END || server == null || server.getTickCounter() % INTERVAL_TICKS != 0) {
            return;
        }

        for (WorldServer world : server.worlds) {
            for (Entity entity : world.loadedEntityList) {
                if (entity instanceof EntityAircraft && !entity.isDead
                        && WATCHES.computeIfAbsent(entity, key -> new StallWatch(REPORT_AFTER_CHECKS, REPEAT_CHECKS)).check(entity.ticksExisted)) {
                    report(world, (EntityAircraft) entity);
                }
            }
        }
    }

    private static void report(WorldServer world, EntityAircraft unit) {
        BlockPos pos = new BlockPos(unit);
        CombatDrones.logger.warn("Aircraft {} is not ticking on the server at {}: chunk ticket={}, chunk forced={}, chunk loaded={}, in chunk={}, "
                        + "tickets left={}, in a session={}",
                unit.getEntityId(), pos, unit.hasChunkTicket(), world.getPersistentChunks().containsKey(new ChunkPos(pos)), world.isBlockLoaded(pos),
                unit.addedToChunk, ForgeChunkManager.ticketCountAvailableFor(CombatDrones.instance, world), RemoteSessions.sessionPlayerOf(unit) != null);
    }
}
