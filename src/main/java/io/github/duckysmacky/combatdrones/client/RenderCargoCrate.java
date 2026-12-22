package io.github.duckysmacky.combatdrones.client;

import io.github.duckysmacky.combatdrones.entity.EntityCargoCrate;
import io.github.duckysmacky.combatdrones.entity.Feedback;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;

/** Cargo crate ({@code geo/cargo_crate}). */
public class RenderCargoCrate extends Render<EntityCargoCrate> {
    private static final String MODEL = "cargo_crate";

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
