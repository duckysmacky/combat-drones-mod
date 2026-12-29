package io.github.duckysmacky.combatdrones.server.system;


import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityHandFlownDrone;
import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.config.DroneSettings;
import io.github.duckysmacky.combatdrones.common.config.ModConfig;
import io.github.duckysmacky.combatdrones.common.network.toclient.FiberPacket;
import io.github.duckysmacky.combatdrones.common.network.ModNetwork;
import io.github.duckysmacky.combatdrones.common.physics.FiberLine;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.world.ExplosionEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Every fiber lying in the world. An attached one belongs to a drone and can be cut, by hitting it or by a blast, unless
 * its {@code fiberSpares} protect whoever did it. Once cut, or once its drone is gone, it stays for {@code fiberLingerSeconds},
 * leading back to where the pilot let go of it. Players are only sent the nodes near them, out to a bit past its
 * {@code fiberViewRange}.
 * shortcut: loose fibers aren't saved; they're gone after a restart.
 */
@Mod.EventBusSubscriber(modid = CombatDrones.MOD_ID)
public final class FiberServer {
    /** Blocks past the view range within which nodes are sent, so they're there before they come into view. */
    private static final double SYNC_MARGIN = 32;
    private static final int SYNC_INTERVAL_TICKS = 5;
    private static final double CUT_REACH = 4.5;
    /** How close to the crosshair the fiber has to be to get hit. */
    private static final double CUT_RADIUS = 0.35;
    /** A blast's rays reach further than it does real harm. */
    private static final double BLAST_REACH_SHARE = 0.5;

    /** What a player near a fiber has been sent. */
    private static final class Viewer {
        final Set<Integer> nodes = new HashSet<>();
        FiberPacket.Header header;
    }

    private static final class Fiber {
        final int id = nextId++;
        final EntityHandFlownDrone drone;
        final World world;
        final FiberLine line;
        final Map<EntityPlayerMP, Viewer> viewers = new HashMap<>();
        boolean attached = true;
        /** The node taken out by the cut, or {@link FiberPacket#NO_NODE}. */
        int cutNode = FiberPacket.NO_NODE;
        long expiresAt;

        Fiber(EntityHandFlownDrone drone, FiberLine line) {
            this.drone = drone;
            this.world = drone.world;
            this.line = line;
        }

        FiberPacket.Header header() {
            return new FiberPacket.Header(attached ? drone.getEntityId() : FiberPacket.NO_ENTITY,
                    attached ? drone.getFiberAnchorId() : FiberPacket.NO_ENTITY, line.firstId(), line.lastId(),
                    (float) (drone.getVehicleType() != null ? drone.getVehicleType().getFiberViewRange() : 64.0));
        }

        /** Whether the fiber's {@code fiberSpares} protect it from this player. */
        boolean spares(@Nullable EntityLivingBase culprit) {
            String spares = drone.getVehicleType() != null ? drone.getVehicleType().getFiberSpares() : "team";
            return culprit instanceof EntityPlayer && Emp.spared(culprit.getUniqueID(), drone.getOwner(), spares);
        }

        @Nullable
        double[] plug() {
            Vec3d plug = attached ? drone.getFiberPlug() : null;
            return plug == null ? null : new double[]{plug.x, plug.y, plug.z};
        }
    }

    private static final List<Fiber> FIBERS = new ArrayList<>();
    private static int nextId;

    private FiberServer() {
    }

    /** Puts a drone's fiber into the world, if it isn't yet. */
    public static void track(EntityHandFlownDrone drone, FiberLine line) {
        if (find(drone) == null) {
            FIBERS.add(new Fiber(drone, line));
        }
    }

    /** The spool ran out: the fiber tears off at the drone. */
    public static void tearOff(EntityHandFlownDrone drone) {
        Fiber fiber = find(drone);
        if (fiber != null) {
            cut(fiber, fiber.line.lastId());
        }
    }

    /** The drone was picked up, and its fiber with it. */
    public static void reelIn(EntityHandFlownDrone drone) {
        Fiber fiber = find(drone);
        if (fiber != null) {
            broadcast(fiber, FiberPacket.gone(fiber.id));
            FIBERS.remove(fiber);
        }
    }

    @Nullable
    private static Fiber find(EntityHandFlownDrone drone) {
        for (Fiber fiber : FIBERS) {
            if (fiber.attached && fiber.drone == drone) {
                return fiber;
            }
        }
        return null;
    }

    private static void cut(Fiber fiber, int node) {
        FiberLine.Node at = fiber.line.node(node);
        double y = at.heightAt(fiber.world.getTotalWorldTime());
        fiber.world.playSound(null, at.x, y, at.z, SoundEvents.BLOCK_GLASS_BREAK, SoundCategory.PLAYERS, 0.6F, 1.9F);
        ((WorldServer) fiber.world).spawnParticle(EnumParticleTypes.CRIT, at.x, y, at.z, 12, 0.2, 0.2, 0.2, 0.1);

        fiber.cutNode = node;
        fiber.drone.onFiberCut();
        loosen(fiber);
    }

    private static void loosen(Fiber fiber) {
        fiber.attached = false;
        double lingerSeconds = fiber.drone.getVehicleType() != null ? fiber.drone.getVehicleType().getFiberLingerSeconds() : 60.0;
        fiber.expiresAt = fiber.world.getTotalWorldTime() + Math.round(lingerSeconds * 20);
        broadcast(fiber, FiberPacket.loose(fiber.id, fiber.header(), fiber.cutNode));
    }

    private static void broadcast(Fiber fiber, FiberPacket packet) {
        for (EntityPlayerMP player : fiber.viewers.keySet()) {
            ModNetwork.CHANNEL.sendTo(packet, player);
        }
    }

    @SubscribeEvent
    public static void onWorldTick(TickEvent.WorldTickEvent event) {
        World world = event.world;
        if (event.phase != TickEvent.Phase.END || world.isRemote || FIBERS.isEmpty()) {
            return;
        }
        long now = world.getTotalWorldTime();
        for (Iterator<Fiber> iterator = FIBERS.iterator(); iterator.hasNext(); ) {
            Fiber fiber = iterator.next();
            if (fiber.world != world) {
                continue;
            }
            if (fiber.attached && fiber.drone.isDead) {
                loosen(fiber);
            }
            // An unloaded drone saved its fiber and brings it back
            boolean unloaded = fiber.attached && !fiber.drone.isAddedToWorld();
            if (unloaded || (!fiber.attached && now >= fiber.expiresAt)) {
                broadcast(fiber, FiberPacket.gone(fiber.id));
                iterator.remove();
                continue;
            }
            if (fiber.attached) {
                cutBySwing(fiber, now);
            }
            if (now % SYNC_INTERVAL_TICKS == 0) {
                sync(fiber, now);
            }
        }
    }

    /** Swinging at the fiber, with anything, cuts it. */
    private static void cutBySwing(Fiber fiber, long now) {
        for (EntityPlayer player : fiber.world.playerEntities) {
            if (!player.isSwingInProgress || player.isSpectator() || RemoteSessions.homeOf(player) != null
                    || fiber.spares(player)) {
                continue;
            }
            Vec3d eyes = player.getPositionEyes(1.0F);
            Vec3d reach = eyes.add(player.getLookVec().scale(CUT_REACH));
            RayTraceResult wall = fiber.world.rayTraceBlocks(eyes, reach, false, true, false);
            int node = touching(fiber, eyes, wall == null ? reach : wall.hitVec, CUT_RADIUS, now);
            if (node != FiberPacket.NO_NODE) {
                cut(fiber, node);
                player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.fiber_cut_by_you"), true);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        World world = event.getWorld();
        if (world.isRemote || FIBERS.isEmpty()) {
            return;
        }
        Vec3d center = event.getExplosion().getPosition();
        double reachSq = 0;
        for (BlockPos pos : event.getAffectedBlocks()) {
            reachSq = Math.max(reachSq, pos.distanceSqToCenter(center.x, center.y, center.z));
        }
        double radius = Math.sqrt(reachSq) * BLAST_REACH_SHARE;
        EntityLivingBase culprit = event.getExplosion().getExplosivePlacedBy();
        for (Fiber fiber : new ArrayList<>(FIBERS)) {
            if (fiber.attached && fiber.world == world && !fiber.spares(culprit)) {
                int node = touching(fiber, center, center, radius, world.getTotalWorldTime());
                if (node != FiberPacket.NO_NODE) {
                    cut(fiber, node);
                }
            }
        }
    }

    private static int touching(Fiber fiber, Vec3d from, Vec3d to, double radius, long now) {
        EntityHandFlownDrone drone = fiber.drone;
        return fiber.line.touching(new double[]{from.x, from.y, from.z}, new double[]{to.x, to.y, to.z}, radius,
                new double[]{drone.posX, drone.posY, drone.posZ}, fiber.plug(), now);
    }

    /** Sends each player in range the nodes they haven't got yet, and the fiber's ends whenever those changed. */
    private static void sync(Fiber fiber, long now) {
        fiber.viewers.keySet().retainAll(fiber.world.playerEntities);
        FiberPacket.Header header = fiber.header();
        List<FiberLine.Node> nodes = fiber.line.getNodes();
        double range = header.viewRange + SYNC_MARGIN;
        for (EntityPlayer player : fiber.world.playerEntities) {
            Viewer viewer = fiber.viewers.get(player);
            Map<Integer, FiberLine.Node> fresh = new HashMap<>();
            for (int index = 0; index < nodes.size(); index++) {
                int id = fiber.line.firstId() + index;
                FiberLine.Node node = nodes.get(index);
                if (id != fiber.cutNode && (viewer == null || !viewer.nodes.contains(id))
                        && player.getDistanceSq(node.x, node.heightAt(now), node.z) <= range * range) {
                    fresh.put(id, node);
                }
            }
            if (viewer == null && fresh.isEmpty()) {
                continue;
            }
            if (viewer == null) {
                viewer = new Viewer();
                fiber.viewers.put((EntityPlayerMP) player, viewer);
            }
            if (fresh.isEmpty() && header.equals(viewer.header)) {
                continue;
            }
            viewer.nodes.addAll(fresh.keySet());
            viewer.header = header;
            ModNetwork.CHANNEL.sendTo(FiberPacket.nodes(fiber.id, header, fresh, now), (EntityPlayerMP) player);
        }
    }

    @SubscribeEvent
    public static void onWorldUnload(WorldEvent.Unload event) {
        FIBERS.removeIf(fiber -> fiber.world == event.getWorld());
    }
}
