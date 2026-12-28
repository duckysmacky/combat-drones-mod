package io.github.duckysmacky.combatdrones.client.render.entity;

import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityFlare;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;

/**
 * Burning countermeasure flare: drawn as a bright, flickering additive billboarded core + outer halo so flares pop
 * dramatically against both day and night skies from long range.
 */
public class RenderFlare extends Render<EntityFlare> {
    public RenderFlare(RenderManager renderManager) {
        super(renderManager);
        shadowSize = 0.0F;
    }

    @Override
    public void doRender(EntityFlare entity, double x, double y, double z, float entityYaw, float partialTicks) {
        float time = entity.ticksExisted + partialTicks;
        float pulse = 0.88F + 0.24F * (float) Math.sin(time * 2.3F);
        float core = 0.36F * pulse;
        float halo = 1.05F * pulse;
        float spike = 2.0F * pulse;

        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y + entity.height / 2, z);
        GlStateManager.rotate(-renderManager.playerViewY, 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate((renderManager.options.thirdPersonView == 2 ? -1 : 1) * renderManager.playerViewX, 1.0F, 0.0F, 0.0F);
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        GlStateManager.depthMask(false);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);

        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        // Soft warm-gold outer halo
        buffer.begin(GL11.GL_TRIANGLE_FAN, DefaultVertexFormats.POSITION_COLOR);
        buffer.pos(0, 0, 0).color(1.0F, 0.92F, 0.65F, 0.9F).endVertex();
        int segments = 14;
        for (int step = 0; step <= segments; step++) {
            double angle = Math.PI * 2 * step / segments;
            buffer.pos(Math.cos(angle) * halo, Math.sin(angle) * halo, 0).color(1.0F, 0.48F, 0.1F, 0.0F).endVertex();
        }
        tessellator.draw();

        // 4 shimmering magnesium star-flare spikes
        buffer.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
        float halfW = 0.14F * pulse;
        for (int arm = 0; arm < 4; arm++) {
            double angle = arm * Math.PI / 2.0 + Math.sin(time * 0.7F) * 0.12;
            double cx = Math.cos(angle);
            double sy = Math.sin(angle);
            double px = -sy * halfW;
            double py = cx * halfW;
            buffer.pos(px, py, 0).color(1.0F, 0.96F, 0.82F, 0.85F).endVertex();
            buffer.pos(-px, -py, 0).color(1.0F, 0.96F, 0.82F, 0.85F).endVertex();
            buffer.pos(cx * spike, sy * spike, 0).color(1.0F, 0.72F, 0.25F, 0.0F).endVertex();
        }
        tessellator.draw();

        // Blazing white-hot inner core
        buffer.begin(GL11.GL_TRIANGLE_FAN, DefaultVertexFormats.POSITION_COLOR);
        buffer.pos(0, 0, 0).color(1.0F, 1.0F, 0.98F, 1.0F).endVertex();
        for (int step = 0; step <= segments; step++) {
            double angle = Math.PI * 2 * step / segments;
            buffer.pos(Math.cos(angle) * core, Math.sin(angle) * core, 0).color(1.0F, 0.96F, 0.8F, 0.0F).endVertex();
        }
        tessellator.draw();

        GlStateManager.depthMask(true);
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        GlStateManager.disableBlend();
        GlStateManager.enableCull();
        GlStateManager.enableLighting();
        GlStateManager.enableTexture2D();
        GlStateManager.popMatrix();
        super.doRender(entity, x, y, z, entityYaw, partialTicks);
    }

    @Nullable
    @Override
    protected ResourceLocation getEntityTexture(EntityFlare entity) {
        return null;
    }
}
