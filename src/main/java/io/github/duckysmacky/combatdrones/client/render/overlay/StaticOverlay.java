package io.github.duckysmacky.combatdrones.client.render.overlay;

import io.github.duckysmacky.combatdrones.common.config.ClientConfig;

import io.github.duckysmacky.combatdrones.client.gui.hud.HudOverlay;
import io.github.duckysmacky.combatdrones.client.input.PilotController;
import io.github.duckysmacky.combatdrones.client.input.RemoteController;
import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.client.gui.hud.Feed;
import io.github.duckysmacky.combatdrones.client.gui.hud.FeedShader;
import io.github.duckysmacky.combatdrones.client.gui.hud.Ui;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityCruiseMissile;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;
import java.util.Random;

/**
 * Analog camera noise: a low-res random grey texture stretched over the screen, re-rolled every other frame.
 * Faint on a good link; drones grow heavy near the edge of signal range, planes rise moderately with hull damage.
 * The Gunship's gunner seat gets an old CRT feed instead: light noise, scanlines, a slow rolling band and the odd
 * tear line. Every feed comes up through a short burst of snow. Drawn under the HUD so the OSD stays readable; the
 * colour grade itself is {@link FeedShader}'s.
 */
@Mod.EventBusSubscriber(modid = CombatDrones.MOD_ID, value = Side.CLIENT)
public final class StaticOverlay {
    private static final int NOISE_WIDTH = 128;
    private static final int NOISE_HEIGHT = 72;
    static final double BASE_ALPHA = 0.02;
    private static final double MAX_EXTRA_ALPHA = 0.9;
    static final double PLANE_MAX_DAMAGE_ALPHA = 0.18;
    /** Gunner CRT: noise strength, one dark scanline every this many real pixels, rolling band period and height. */
    private static final double CRT_NOISE_ALPHA = 0.03;
    private static final int SCANLINE_SPACING_PX = 3;
    private static final int SCANLINE_ALPHA = 60;
    private static final long ROLL_PERIOD_MS = 6000;
    private static final double ROLL_BAND_SHARE = 0.18;
    private static final float TEAR_CHANCE = 0.012F;
    /** Link-up: how strong the burst of snow is when a feed comes up, and how long it takes to clear. */
    private static final double LINK_UP_ALPHA = 0.85;
    private static final long LINK_UP_MILLIS = 450;
    /** Cruise missile holding over its target: how heavy the snow is, and over how many last ticks it clears. */
    private static final double SEEKER_SNOW = 0.8;
    private static final double SEEKER_CLEAR_TICKS = 12;

    private static final Random RANDOM = new Random();
    private static DynamicTexture noise;
    private static int frame;
    private static int tearFrames;
    private static double tearY;

    private StaticOverlay() {
    }

    @SubscribeEvent
    public static void onRenderPre(RenderGameOverlayEvent.Pre event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        // Any feed comes up through a burst of snow as the link locks on
        long linked = HudOverlay.sessionMillis();
        Feed feed = HudOverlay.currentFeed();
        double linkUp = feed == null || linked >= LINK_UP_MILLIS ? 0
                : LINK_UP_ALPHA * (1 - linked / (double) LINK_UP_MILLIS) * Math.min(1, ClientConfig.staticIntensity);
        if (feed == Feed.GUNNER) {
            drawGunnerCrt(event.getResolution());
        }
        double alpha = linkUp;
        EntityAircraft unit = RemoteController.getUnit();
        if (RemoteController.isDualModeSwitching()) {
            float progress = unit.getModeSwitchProgress(event.getPartialTicks());
            float duration = unit.getModeSwitchDurationSeconds();
            float holdHalf = duration > 0 ? Math.min(0.2F, 0.5F / duration) : 0.1F;
            // Keep the camera and shader swap hidden at the midpoint.
            float ramp = 0.5F - holdHalf;
            float t = progress < ramp ? progress / ramp : progress > 0.5F + holdHalf ? (1 - progress) / ramp : 1;
            float cover = t * t * (3 - 2 * t);
            int width = event.getResolution().getScaledWidth();
            int height = event.getResolution().getScaledHeight();
            int edge = Math.round(height * 0.46F * cover);
            Ui.rect(0, 0, width, height, Ui.alpha(Ui.SCREEN, cover));
            int bar = Ui.alpha(Ui.SHADE, cover);
            Ui.rect(0, 0, width, edge, bar);
            Ui.rect(0, height - edge, width, height, bar);
            int sweep = Math.round((height + 16) * progress);
            Ui.fade(0, sweep - 16, width, sweep, Ui.TEXT, 0, Math.round(60 * cover), true);
            alpha = Math.max(alpha, 0.12 * cover * Math.min(1, ClientConfig.staticIntensity));
        }
        if (unit instanceof EntityCruiseMissile && !((EntityCruiseMissile) unit).isDiving()) {
            // The seeker is still finding the ground: snow over the picture until just before the dive, so the
            // pilot doesn't sit watching a missile hang in the air
            alpha = Math.max(alpha, SEEKER_SNOW * Math.min(1, ((EntityCruiseMissile) unit).getHoldTicksLeft() / SEEKER_CLEAR_TICKS));
        }
        if (unit != null && unit.getVehicleType() != null
                && unit.getVehicleType().getCategory() == VehicleType.Category.PLANE
                && usesPlaneStatic(feed)) {
            alpha = Math.max(alpha, planeStaticAlpha(unit.getHealthFraction(), ClientConfig.staticIntensity));
        }
        if (PilotController.getPilotedDrone() != null) {
            // Linear in signal loss, which already grows exponentially past half range (75% range -> ~18%, 90% -> ~49%)
            alpha = Math.max(alpha, (BASE_ALPHA + (1 - PilotController.getSignalQuality()) * MAX_EXTRA_ALPHA) * ClientConfig.staticIntensity);
        }
        if (alpha <= 0.001) {
            return;
        }
        rollNoise();
        drawFullScreen(event.getResolution().getScaledWidth(), event.getResolution().getScaledHeight(), (float) Math.min(1, alpha));
    }

    static boolean usesPlaneStatic(@Nullable Feed feed) {
        return feed != null && feed != Feed.GUNNER && feed != Feed.BOMBSIGHT && feed != Feed.RECON;
    }

    static double planeStaticAlpha(float healthFraction, double staticIntensity) {
        if (staticIntensity <= 0) {
            return 0;
        }
        double damage = 1 - Math.max(0, Math.min(1, healthFraction));
        return Math.min(1, (BASE_ALPHA + damage * PLANE_MAX_DAMAGE_ALPHA) * staticIntensity);
    }

    private static void rollNoise() {
        if (noise == null) {
            noise = new DynamicTexture(NOISE_WIDTH, NOISE_HEIGHT);
        }
        if (frame++ % 2 == 0) {
            int[] pixels = noise.getTextureData();
            for (int index = 0; index < pixels.length; index++) {
                int grey = RANDOM.nextInt(256);
                pixels[index] = 0xFF000000 | grey << 16 | grey << 8 | grey;
            }
            noise.updateDynamicTexture();
        }
    }

    private static void drawGunnerCrt(ScaledResolution resolution) {
        double intensity = ClientConfig.staticIntensity;
        if (intensity <= 0) {
            return;
        }
        int width = resolution.getScaledWidth();
        int height = resolution.getScaledHeight();
        rollNoise();
        drawFullScreen(width, height, (float) Math.min(1, CRT_NOISE_ALPHA * intensity));

        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.disableAlpha();
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(7, DefaultVertexFormats.POSITION_COLOR);
        // Scanlines in real pixels, so they stay fine at any GUI scale
        double pixel = 1.0 / resolution.getScaleFactor();
        int lineAlpha = (int) Math.min(255, SCANLINE_ALPHA * intensity);
        // The feed shader draws its own scanlines; these are for clients without it
        for (double y = 0; y < height && !FeedShader.isActive(); y += SCANLINE_SPACING_PX * pixel) {
            quad(buffer, 0, y, width, y + pixel, 0, lineAlpha, lineAlpha);
        }
        // A faint bright band rolling down the picture
        double band = height * ROLL_BAND_SHARE;
        double top = (System.currentTimeMillis() % ROLL_PERIOD_MS) / (double) ROLL_PERIOD_MS * (height + band) - band;
        int bandAlpha = (int) Math.min(255, 14 * intensity);
        quad(buffer, 0, top, width, top + band / 2, 0xFFFFFF, 0, bandAlpha);
        quad(buffer, 0, top + band / 2, width, top + band, 0xFFFFFF, bandAlpha, 0);
        // Now and then a few frames of a torn, bright line
        if (tearFrames <= 0 && RANDOM.nextFloat() < TEAR_CHANCE) {
            tearFrames = 2 + RANDOM.nextInt(4);
            tearY = RANDOM.nextDouble() * height;
        }
        if (tearFrames > 0) {
            tearFrames--;
            int tearAlpha = (int) Math.min(255, 45 * intensity);
            double thickness = (1 + RANDOM.nextInt(3)) * pixel * 2;
            quad(buffer, 0, tearY, width, tearY + thickness, 0xFFFFFF, tearAlpha, tearAlpha);
            quad(buffer, 0, tearY + thickness, width, tearY + thickness * 3, 0, tearAlpha, tearAlpha);
        }
        tessellator.draw();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.enableAlpha();
        GlStateManager.disableBlend();
        GlStateManager.enableTexture2D();
    }

    /** A full-width strip of one colour, its alpha fading from the top edge's to the bottom edge's. */
    private static void quad(BufferBuilder buffer, double left, double top, double right, double bottom, int rgb, int topAlpha, int bottomAlpha) {
        int red = rgb >> 16 & 0xFF;
        int green = rgb >> 8 & 0xFF;
        int blue = rgb & 0xFF;
        buffer.pos(left, bottom, -90).color(red, green, blue, bottomAlpha).endVertex();
        buffer.pos(right, bottom, -90).color(red, green, blue, bottomAlpha).endVertex();
        buffer.pos(right, top, -90).color(red, green, blue, topAlpha).endVertex();
        buffer.pos(left, top, -90).color(red, green, blue, topAlpha).endVertex();
    }

    private static void drawFullScreen(int width, int height, float alpha) {
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.disableAlpha();
        GlStateManager.color(1.0F, 1.0F, 1.0F, alpha);
        GlStateManager.bindTexture(noise.getGlTextureId());
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(7, DefaultVertexFormats.POSITION_TEX);
        buffer.pos(0, height, -90).tex(0, 1).endVertex();
        buffer.pos(width, height, -90).tex(1, 1).endVertex();
        buffer.pos(width, 0, -90).tex(1, 0).endVertex();
        buffer.pos(0, 0, -90).tex(0, 0).endVertex();
        tessellator.draw();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableAlpha();
        GlStateManager.disableBlend();
    }
}
