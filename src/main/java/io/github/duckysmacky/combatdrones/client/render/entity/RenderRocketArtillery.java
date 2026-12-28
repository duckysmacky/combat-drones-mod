package io.github.duckysmacky.combatdrones.client.render.entity;


import io.github.duckysmacky.combatdrones.client.render.model.GeoModels;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityRocketArtillery;
import io.github.duckysmacky.combatdrones.common.util.Feedback;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * MLRS Launcher ({@code geo/rocket_artillery}): the turret swings round and the pod elevates toward the synced aim at
 * a fixed rate, so everyone sees it lay onto a target. One rocket nose shows per loaded tube; lamps: green loaded, red
 * empty, amber beacon flashing while it lays and fires.
 */
public class RenderRocketArtillery extends Render<EntityRocketArtillery> {
    private static final String MODEL = "rocket_artillery";
    /** Degrees per tick. */
    private static final float TRAVERSE_RATE = 6;
    private static final float ELEVATION_RATE = 3;
    /** Per launcher: {turret yaw relative to the chassis, pod elevation, time of the last frame}. */
    private static final Map<EntityRocketArtillery, float[]> POSE = new WeakHashMap<>();

    public RenderRocketArtillery(RenderManager renderManager) {
        super(renderManager);
        shadowSize = 1.4F;
    }

    @Override
    public void doRender(EntityRocketArtillery launcher, double x, double y, double z, float entityYaw, float partialTicks) {
        float time = launcher.ticksExisted + partialTicks;
        float targetYaw = MathHelper.wrapDegrees(launcher.getAimYaw() - launcher.rotationYaw);
        float[] pose = POSE.computeIfAbsent(launcher, key -> new float[] {targetYaw, launcher.getAimPitch(), time});
        float elapsed = Math.max(0, Math.min(20, time - pose[2]));
        pose[0] += MathHelper.clamp(MathHelper.wrapDegrees(targetYaw - pose[0]), -TRAVERSE_RATE * elapsed, TRAVERSE_RATE * elapsed);
        pose[1] += MathHelper.clamp(launcher.getAimPitch() - pose[1], -ELEVATION_RATE * elapsed, ELEVATION_RATE * elapsed);
        pose[2] = time;

        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        float settle = Feedback.settle(launcher, launcher.handledAt, partialTicks);
        GlStateManager.scale(1 + settle * 0.015F, 1 - settle * 0.04F, 1 + settle * 0.015F);
        GlStateManager.rotate(-launcher.rotationYaw, 0, 1, 0);

        GeoModels.reset(MODEL);
        GeoModels.rotate(MODEL, "turret", 0, -pose[0], 0);
        GeoModels.rotate(MODEL, "pod", -pose[1], 0, 0);
        int rockets = launcher.getRockets();
        for (int tube = 0; tube < EntityRocketArtillery.MODEL_TUBES; tube++) {
            GeoModels.show(MODEL, "rocket_" + tube, tube >= EntityRocketArtillery.MODEL_TUBES - rockets);
        }
        boolean busy = launcher.getPhase() != EntityRocketArtillery.Phase.IDLE;
        GeoModels.show(MODEL, "glow_ready", rockets > 0 && !busy);
        GeoModels.show(MODEL, "glow_empty", rockets <= 0);
        GeoModels.show(MODEL, "glow_firing", busy && time % 10 < 5);
        GeoModels.render(MODEL, 1.0F, 1.0F, 1.0F);

        GlStateManager.popMatrix();
        super.doRender(launcher, x, y, z, entityYaw, partialTicks);
    }

    @Nullable
    @Override
    protected ResourceLocation getEntityTexture(EntityRocketArtillery launcher) {
        return null; // GeoModels binds the texture
    }
}
