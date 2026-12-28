package io.github.duckysmacky.combatdrones.client.render.entity;


import io.github.duckysmacky.combatdrones.client.render.model.GeoModels;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityCargoCrate;
import io.github.duckysmacky.combatdrones.common.util.Feedback;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;

/** Cargo crate ({@code geo/cargo_crate}), under its canopy ({@code geo/cargo_parachute}) while it comes down. */
public class RenderCargoCrate extends Render<EntityCargoCrate> {
    private static final String MODEL = "cargo_crate";
    private static final String CANOPY = "cargo_parachute";
    /** Blocks from the crate's floor to the canopy it swings from. */
    private static final float CANOPY_HEIGHT = 4.6F;
    private static final float OPENING_TICKS = 12.0F;

    public RenderCargoCrate(RenderManager renderManager) {
        super(renderManager);
        shadowSize = 0.9F;
    }

    @Override
    public void doRender(EntityCargoCrate crate, double x, double y, double z, float entityYaw, float partialTicks) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        float settle = Feedback.settle(crate, crate.handledAt, partialTicks);
        GlStateManager.scale(1 + settle * 0.02F, 1 - settle * 0.05F, 1 + settle * 0.02F);
        GlStateManager.rotate(-crate.rotationYaw, 0, 1, 0);
        if (crate.isParachuting()) {
            float time = crate.ticksExisted + partialTicks;
            GlStateManager.translate(0, CANOPY_HEIGHT, 0);
            GlStateManager.rotate((float) Math.sin(time * 0.08) * 5, 0, 0, 1);
            GlStateManager.rotate((float) Math.cos(time * 0.06) * 4, 1, 0, 0);
            GlStateManager.translate(0, -CANOPY_HEIGHT, 0);

            float open = Math.min(1, 0.1F + time / OPENING_TICKS);
            GlStateManager.pushMatrix();
            GlStateManager.translate(0, EntityCargoCrate.SIZE, 0);
            GlStateManager.scale(open, 0.5F + open * 0.5F, open);
            GlStateManager.translate(0, -EntityCargoCrate.SIZE, 0);
            GeoModels.render(CANOPY, 1.0F, 1.0F, 1.0F);
            GlStateManager.popMatrix();
        }
        GeoModels.render(MODEL, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
        super.doRender(crate, x, y, z, entityYaw, partialTicks);
    }

    @Nullable
    @Override
    protected ResourceLocation getEntityTexture(EntityCargoCrate crate) {
        return null; // GeoModels binds the texture
    }
}
