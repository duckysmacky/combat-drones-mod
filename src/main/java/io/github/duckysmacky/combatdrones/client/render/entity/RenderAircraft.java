package io.github.duckysmacky.combatdrones.client.render.entity;


import io.github.duckysmacky.combatdrones.client.input.RemoteController;
import io.github.duckysmacky.combatdrones.client.render.model.GeoModels;
import io.github.duckysmacky.combatdrones.client.render.overlay.CameraHandler;
import io.github.duckysmacky.combatdrones.client.sound.AircraftEngineSound;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityCruiseMissile;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.github.duckysmacky.combatdrones.common.physics.CruiseMissileFlight;
import io.github.duckysmacky.combatdrones.common.data.Loadout;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;
import javax.vecmath.AxisAngle4d;

/** Fixed-wing unit drawn with its type's geo model, rotated by heading, pitch and synced bank. */
public class RenderAircraft extends Render<EntityAircraft> {
    /** Prop speed with the engine running, radians per tick (blurred). */
    private static final float PROP_SPEED = 2.6F;
    /** Control surfaces: degrees of deflection per degree-per-tick of roll or pitch rate, and the most they move. */
    private static final float SURFACE_GAIN = 9.0F;
    private static final float SURFACE_LIMIT = 22.0F;
    /** A gun barrel kicks back this many model pixels and returns over this many ticks. */
    private static final float RECOIL_PIXELS = 2.5F;
    private static final float RECOIL_TICKS = 8.0F;
    /** Per unit: when (entity ticks) each `recoil_*` bone last fired. */
    private static final Map<Entity, Map<String, Float>> RECOIL = new WeakHashMap<>();

    public RenderAircraft(RenderManager renderManager) {
        super(renderManager);
        shadowSize = 0.5F;
    }

    @Override
    public void doRender(EntityAircraft unit, double x, double y, double z, float entityYaw, float partialTicks) {
        VehicleType type = unit.getVehicleType();
        if (type == null) {
            return;
        }
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y + unit.height / 2, z);
        AxisAngle4d rotation = new AxisAngle4d();
        rotation.set(unit.renderOrientation(partialTicks));
        GlStateManager.rotate((float) Math.toDegrees(rotation.angle), (float) rotation.x, (float) rotation.y, (float) rotation.z);
        String model = GeoModels.nameFor(type);
        boolean running = AircraftEngineSound.isRunning(unit);
        GeoModels.spinProps(model, GeoModels.propAngle(unit, running ? PROP_SPEED : 0, partialTicks), GeoModels.propSpeed(unit));
        pose(unit, type, model, running, partialTicks);
        float tint = unit.hitFlashTicks > 0 ? 0.35F : 1.0F; // hit flash, like mobs turning red
        GeoModels.render(model, 1.0F, tint, tint);
        if (type.getControlScheme() == VehicleType.ControlScheme.GUNNER && unit.isGunneryMode()) {
            // Below the turret pivot (0, -8, -30) in model pixels, with GeoModels' Z flip.
            GlStateManager.translate(0, -11.0 / 16, 30.0 / 16);
            GlStateManager.rotate((float) -Math.toDegrees(rotation.angle), (float) rotation.x, (float) rotation.y, (float) rotation.z);
            double distance = Math.sqrt(x * x + y * y + z * z);
            glint(Math.max(0.35, distance * 0.008) * (1 + 0.12 * Math.sin((unit.ticksExisted + partialTicks) * 0.18)));
        }
        GlStateManager.popMatrix();
        super.doRender(unit, x, y, z, entityYaw, partialTicks);
    }

    private void glint(double radius) {
        boolean custom = CameraHandler.isCustomView();
        GlStateManager.rotate(-(custom ? CameraHandler.getViewYaw() : renderManager.playerViewY), 0, 1, 0);
        GlStateManager.rotate(custom ? CameraHandler.getViewPitch() : renderManager.playerViewX, 1, 0, 0);
        float block = OpenGlHelper.lastBrightnessX;
        float sky = OpenGlHelper.lastBrightnessY;
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
        GlStateManager.disableLighting();
        GlStateManager.disableTexture2D();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        flare(radius, radius, 0);
        flare(radius * 1.6, radius * 0.14, 30);
        flare(radius * 0.12, radius, 70);
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.disableBlend();
        GlStateManager.depthMask(true);
        GlStateManager.enableTexture2D();
        GlStateManager.enableLighting();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, block, sky);
    }

    private static void flare(double width, double height, int core) {
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_TRIANGLE_FAN, DefaultVertexFormats.POSITION_COLOR);
        buffer.pos(0, 0, 0).color(255, core, core, 255).endVertex();
        for (int i = 0; i <= 16; i++) {
            double angle = i * Math.PI / 8;
            buffer.pos(width * Math.cos(angle), height * Math.sin(angle), 0).color(255, 0, 0, 0).endVertex();
        }
        tessellator.draw();
    }

    /** A weapon on this unit just fired: its barrel bone ({@code recoil_gun}, {@code recoil_cannon}...) kicks back. */
    public static void kick(Entity unit, String bone) {
        RECOIL.computeIfAbsent(unit, key -> new HashMap<>()).put(bone, (float) unit.ticksExisted);
    }

    /**
     * Everything that moves besides the props, from state every client already has: lamps, boost flame, control
     * surfaces following roll and pitch rate, the sensor ball, rockets left in the pods, barrel recoil, and the
     * missile's nozzle glow and fins. Bones a model doesn't have are skipped.
     */
    private static void pose(EntityAircraft unit, VehicleType type, String model, boolean running, float partialTicks) {
        float time = unit.ticksExisted + partialTicks;
        GeoModels.lights(model, running, time);
        GeoModels.show(model, "glow_boost", unit.isBoosting());
        GeoModels.show(model, "glow_exhaust", running); // jet exhausts
        if (running) {
            GeoModels.animateFlame(model, "glow_exhaust", time, 0.12F, 2.0F);
        }
        if (unit.isBoosting()) {
            GeoModels.animateFlame(model, "glow_boost", time, 0.22F, 3.0F);
        }

        float roll = MathHelper.clamp(MathHelper.wrapDegrees(unit.getBank() - unit.prevBank) * SURFACE_GAIN, -SURFACE_LIMIT, SURFACE_LIMIT);
        float pitch = MathHelper.clamp((unit.rotationPitch - unit.prevRotationPitch) * SURFACE_GAIN, -SURFACE_LIMIT, SURFACE_LIMIT);
        GeoModels.rotate(model, "aileron_r", -roll, 0, 0); // rolling right: right aileron up, left down
        GeoModels.rotate(model, "aileron_l", roll, 0, 0);
        GeoModels.rotate(model, "elevator", pitch, 0, 0); // pitching up (negative): trailing edge up

        // Sensor ball: follows the camera for whoever is looking through it, sweeps slowly for everyone else
        boolean gunship = type.getControlScheme() == VehicleType.ControlScheme.GUNNER;
        if (unit == RemoteController.getUnit() && (gunship ? RemoteController.isGunner()
                : !RemoteController.isStickControl() && !RemoteController.isDualModeSwitching())) {
            float yaw = unit.prevRotationYaw + MathHelper.wrapDegrees(unit.rotationYaw - unit.prevRotationYaw) * partialTicks;
            GeoModels.rotate(model, "turret", MathHelper.clamp(RemoteController.getCameraPitch(), -10, 90),
                    -MathHelper.wrapDegrees(RemoteController.getCameraYaw() - yaw), 0);
        } else {
            GeoModels.rotate(model, "turret", 35, (float) Math.sin(time * 0.03) * 50, 0);
        }

        int tips = GeoModels.show(model, "ammo_", true);
        if (tips > 0) {
            Loadout loadout = unit.getLoadout();
            for (int station = 0; station < Loadout.STATIONS; station++) {
                VehicleType.WeaponType weapon = type.getWeapon(station);
                if (weapon == VehicleType.WeaponType.ROCKET_POD || weapon == VehicleType.WeaponType.AIR_MISSILE) {
                    int capacity = loadout.capacity(type, station);
                    int left = capacity <= 0 ? 0 : MathHelper.ceil(tips * loadout.getAmmo(station) / (float) capacity);
                    for (int tip = left; tip < tips; tip++) {
                        GeoModels.show(model, "ammo_" + tip, false);
                    }
                }
            }
        }

        Map<String, Float> fired = RECOIL.get(unit);
        if (fired != null) {
            for (Map.Entry<String, Float> shot : fired.entrySet()) {
                float age = (time - shot.getValue()) / RECOIL_TICKS;
                if (age >= 0 && age < 1) {
                    float back = RECOIL_PIXELS * (1 - age) * (1 - age);
                    // The chin gun points at the nose (-Z); the gunship's guns point out to starboard (+X)
                    boolean forward = shot.getKey().equals("recoil_gun");
                    GeoModels.offset(model, shot.getKey(), forward ? 0 : -back, 0, forward ? back : 0);
                }
            }
        }

        if (unit instanceof EntityCruiseMissile) {
            EntityCruiseMissile missile = (EntityCruiseMissile) unit;
            CruiseMissileFlight.Stage stage = missile.getStage();
            GeoModels.show(model, "glow_nozzle", unit.isBoosting() || stage == CruiseMissileFlight.Stage.IGNITION
                    || stage == CruiseMissileFlight.Stage.LIFTOFF || stage == CruiseMissileFlight.Stage.SLOW_CLIMB
                    || stage == CruiseMissileFlight.Stage.FAST_CLIMB);
            GeoModels.rotate(model, "fin_h", MathHelper.clamp(missile.getTiltForward(), -SURFACE_LIMIT, SURFACE_LIMIT), 0, 0);
            GeoModels.rotate(model, "fin_v", 0, MathHelper.clamp(missile.getTiltRight(), -SURFACE_LIMIT, SURFACE_LIMIT), 0);
        }
    }

    /** Draws a ramp unit's model unrotated at the GL origin (used on the launch rail). */
    static void renderStill(VehicleType type) {
        String model = GeoModels.nameFor(type);
        GeoModels.spinProps(model, 0, 0);
        GeoModels.render(model, 1.0F, 1.0F, 1.0F);
    }

    @Nullable
    @Override
    protected ResourceLocation getEntityTexture(EntityAircraft unit) {
        return null; // GeoModels binds the per-type texture
    }
}
