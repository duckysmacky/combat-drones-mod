package io.github.duckysmacky.combatdrones.client.render.entity;


import io.github.duckysmacky.combatdrones.client.render.model.GeoModels;
import io.github.duckysmacky.combatdrones.common.entity.station.EntitySamLauncher;
import io.github.duckysmacky.combatdrones.common.util.Feedback;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;

import javax.annotation.Nullable;

/**
 * SAM Launcher ({@code geo/sam_launcher}): the turret follows its target and the pod elevates, the radar spins unless
 * an EMP has it, one nose shows per loaded missile. Green lamp: missiles ready; red lamp blinks while it tracks and
 * stays lit once locked.
 */
public class RenderSamLauncher extends Render<EntitySamLauncher> {
    private static final String MODEL = "sam_launcher";
    private static final float RADAR_DEGREES_PER_TICK = 9;
    private static final int POD_TUBES = 4;

    public RenderSamLauncher(RenderManager renderManager) {
        super(renderManager);
        shadowSize = 0.9F;
    }

    @Override
    public void doRender(EntitySamLauncher sam, double x, double y, double z, float entityYaw, float partialTicks) {
        float time = sam.ticksExisted + partialTicks;
        boolean emped = sam.isEmpDisabled();
        int state = sam.getState();
        float turretYaw = sam.prevShownYaw + MathHelper.wrapDegrees(sam.shownYaw - sam.prevShownYaw) * partialTicks;
        float elevation = sam.prevShownElevation + (sam.shownElevation - sam.prevShownElevation) * partialTicks;

        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        float settle = Feedback.settle(sam, sam.handledAt, partialTicks);
        GlStateManager.scale(1 + settle * 0.02F, 1 - settle * 0.05F, 1 + settle * 0.02F);
        GlStateManager.rotate(-sam.rotationYaw, 0, 1, 0);

        GeoModels.reset(MODEL);
        GeoModels.rotate(MODEL, "turret", 0, MathHelper.wrapDegrees(sam.rotationYaw - turretYaw), 0);
        GeoModels.rotate(MODEL, "pod", -elevation, 0, 0);
        GeoModels.rotate(MODEL, "radar", 0, emped ? 0 : (time * RADAR_DEGREES_PER_TICK) % 360, 0);
        for (int tube = 0; tube < POD_TUBES; tube++) {
            GeoModels.show(MODEL, "missile_" + tube, tube < sam.getMissiles());
        }
        GeoModels.show(MODEL, "glow_ready", !emped && sam.getMissiles() > 0);
        GeoModels.show(MODEL, "glow_lock", state == EntitySamLauncher.LOCKED || (state == EntitySamLauncher.TRACKING && time % 6 < 3));
        GeoModels.render(MODEL, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();

        super.doRender(sam, x, y, z, entityYaw, partialTicks);
    }

    @Nullable
    @Override
    protected ResourceLocation getEntityTexture(EntitySamLauncher sam) {
        return null; // GeoModels binds the texture
    }
}
