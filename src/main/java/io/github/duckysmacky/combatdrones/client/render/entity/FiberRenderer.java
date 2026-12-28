package io.github.duckysmacky.combatdrones.client.render.entity;

import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.network.toclient.FiberPacket;
import io.github.duckysmacky.combatdrones.common.physics.FiberLine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Draws the fibers lying around: a thin line, lit like the world around it and only visible within its view range, running on
 * to the drone and to whoever holds its other end. Glints run along it toward the pilot's end.
 */
@Mod.EventBusSubscriber(modid = CombatDrones.MOD_ID, value = Side.CLIENT)
public final class FiberRenderer {
    private static final float ALPHA = 0.55F;
    private static final float GLINT_ALPHA = 0.4F;
    /** Height of the held end over the holder's feet, as on the server. */
    private static final double PLUG_HEIGHT = 1;

    private static final class Fiber {
        FiberPacket.Header header;
        final TreeMap<Integer, FiberLine.Node> nodes = new TreeMap<>();
    }

    private static final Map<Integer, Fiber> FIBERS = new HashMap<>();

    private FiberRenderer() {
    }

    public static void accept(FiberPacket packet) {
        World world = Minecraft.getMinecraft().world;
        if (world == null || packet.isGone()) {
            FIBERS.remove(packet.getFiberId());
            return;
        }
        Fiber fiber = FIBERS.computeIfAbsent(packet.getFiberId(), id -> new Fiber());
        fiber.header = packet.getHeader();
        fiber.nodes.remove(packet.getCutNode());
        packet.getNodes().forEach((id, node) -> fiber.nodes.put(id,
                new FiberLine.Node(node.x, node.y, node.z, node.restY, node.laidAt + world.getTotalWorldTime())));
    }

    @SubscribeEvent
    public static void onWorldUnload(WorldEvent.Unload event) {
        if (event.getWorld().isRemote) {
            FIBERS.clear();
        }
    }

    @SubscribeEvent
    public static void onRenderWorldLast(RenderWorldLastEvent event) {
        World world = Minecraft.getMinecraft().world;
        if (FIBERS.isEmpty() || world == null) {
            return;
        }
        float partialTicks = event.getPartialTicks();
        double now = world.getTotalWorldTime() + partialTicks;
        RenderManager camera = Minecraft.getMinecraft().getRenderManager();

        GlStateManager.pushMatrix();
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        GlStateManager.glLineWidth(2.5F);
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        buffer.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        for (Fiber fiber : FIBERS.values()) {
            draw(buffer, world, camera, fiber, now, partialTicks);
        }
        Tessellator.getInstance().draw();
        GlStateManager.glLineWidth(1.0F);
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.disableBlend();
        GlStateManager.depthMask(true);
        GlStateManager.enableLighting();
        GlStateManager.enableTexture2D();
        GlStateManager.popMatrix();
    }

    private static void draw(BufferBuilder buffer, World world, RenderManager camera, Fiber fiber, double now, float partialTicks) {
        FiberPacket.Header header = fiber.header;
        Map.Entry<Integer, FiberLine.Node> previous = null;
        for (Map.Entry<Integer, FiberLine.Node> entry : fiber.nodes.entrySet()) {
            if (previous != null && entry.getKey() == previous.getKey() + 1) {
                line(buffer, world, camera, header.viewRange, pointOf(previous.getValue(), now), previous.getKey(), pointOf(entry.getValue(), now), now);
            }
            previous = entry;
        }
        FiberLine.Node last = fiber.nodes.get(header.lastNode);
        Vec3d drone = endOf(world, header.droneId, -1, partialTicks);
        if (last != null && drone != null) {
            line(buffer, world, camera, header.viewRange, pointOf(last, now), header.lastNode, drone, now);
        }
        FiberLine.Node first = fiber.nodes.get(header.firstNode);
        Vec3d holder = endOf(world, header.anchorId, PLUG_HEIGHT, partialTicks);
        if (first != null && holder != null) {
            line(buffer, world, camera, header.viewRange, pointOf(first, now), header.firstNode, holder, now);
        }
    }

    private static Vec3d pointOf(FiberLine.Node node, double now) {
        return new Vec3d(node.x, node.heightAt(now), node.z);
    }

    /** Where a fiber end on an entity is: {@code height} over its feet, or its middle when negative. */
    private static Vec3d endOf(World world, int entityId, double height, float partialTicks) {
        Entity entity = entityId == FiberPacket.NO_ENTITY ? null : world.getEntityByID(entityId);
        if (entity == null) {
            return null;
        }
        return new Vec3d(entity.lastTickPosX + (entity.posX - entity.lastTickPosX) * partialTicks,
                entity.lastTickPosY + (entity.posY - entity.lastTickPosY) * partialTicks + (height < 0 ? entity.height / 2 : height),
                entity.lastTickPosZ + (entity.posZ - entity.lastTickPosZ) * partialTicks);
    }

    private static void line(BufferBuilder buffer, World world, RenderManager camera, double range, Vec3d from, int fromId, Vec3d to, double now) {
        Vec3d eye = new Vec3d(camera.viewerPosX, camera.viewerPosY, camera.viewerPosZ);
        if (from.distanceTo(eye) < range || to.distanceTo(eye) < range) {
            vertex(buffer, world, range, from.subtract(eye), from, fromId, now);
            vertex(buffer, world, range, to.subtract(eye), to, fromId + 1, now);
        }
    }

    private static void vertex(BufferBuilder buffer, World world, double range, Vec3d offset, Vec3d point, int id, double now) {
        BlockPos pos = new BlockPos(point);
        float light = 0.25F + 0.75F / 15 * Math.max(world.getLightFor(EnumSkyBlock.BLOCK, pos),
                world.getLightFor(EnumSkyBlock.SKY, pos) * world.getSunBrightness(1.0F));
        float glint = (float) Math.pow(Math.max(0, Math.sin(id * 0.8 + now * 0.25)), 8);
        float nearness = (float) Math.max(0, 1 - offset.length() / range);
        buffer.pos(offset.x, offset.y, offset.z)
                .color(0.8F * light, 0.95F * light, light, (ALPHA + GLINT_ALPHA * glint) * nearness).endVertex();
    }
}
