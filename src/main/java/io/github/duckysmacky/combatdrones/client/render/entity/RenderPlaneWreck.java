package io.github.duckysmacky.combatdrones.client.render.entity;


import io.github.duckysmacky.combatdrones.client.render.model.GeoModels;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityPlaneWreck;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;

/**
 * A downed plane: its own model burnt black, nose dug into the ground, with the props still, lamps out and a
 * broken port wing.
 */
public class RenderPlaneWreck extends Render<EntityPlaneWreck> {
    private static final float CHAR = 0.32F;
    private static final float NOSE_DOWN = 58.0F;
    /** Blocks from the ground to the middle of the airframe: less than its nose reaches down. */
    private static final float CENTRE_HEIGHT = 1.1F;

    public RenderPlaneWreck(RenderManager renderManager) {
        super(renderManager);
        shadowSize = 1.5F;
    }

    @Override
    public void doRender(EntityPlaneWreck wreck, double x, double y, double z, float entityYaw, float partialTicks) {
        VehicleType type = wreck.getVehicleType();
        if (type == null) {
            return;
        }
        String model = GeoModels.nameFor(type);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y + CENTRE_HEIGHT, z);
        GlStateManager.rotate(-wreck.rotationYaw, 0, 1, 0);
        GlStateManager.rotate(NOSE_DOWN, 1, 0, 0);
        GlStateManager.rotate(-9, 0, 0, 1);

        GeoModels.spinProps(model, 0.4F, 0);
        GeoModels.rotate(model, "wing_port", 0, 12, -28);
        GeoModels.rotate(model, "elevator", 18, 0, 0);
        GeoModels.render(model, wreck.hitFlashTicks > 0 ? 0.8F : CHAR, CHAR * 0.92F, CHAR * 0.88F); // hit flash: red
        GlStateManager.popMatrix();
        super.doRender(wreck, x, y, z, entityYaw, partialTicks);
    }

    @Nullable
    @Override
    protected ResourceLocation getEntityTexture(EntityPlaneWreck wreck) {
        return null; // GeoModels binds the per-type texture
    }
}
