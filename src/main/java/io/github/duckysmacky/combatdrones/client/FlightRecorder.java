package io.github.duckysmacky.combatdrones.client;

import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.entity.EntityHandFlownDrone;
import io.github.duckysmacky.combatdrones.entity.EntityRampUnit;
import io.github.duckysmacky.combatdrones.type.DroneType;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

@Mod.EventBusSubscriber(modid = CombatDrones.MOD_ID, value = Side.CLIENT)
public final class FlightRecorder {
    private static Entity recording;
    private static FlightTrack track;
    private static boolean hinted;

    private FlightRecorder() {
    }

    @SubscribeEvent
    public static void onUnload(WorldEvent.Unload event) {
        if (event.getWorld().isRemote) {
            recording = null;
            track = null;
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        boolean open = DroneKeys.BLACK_BOX.isPressed();
        if (mc.world == null || mc.player == null || mc.isGamePaused()) {
            return;
        }

        EntityRampUnit unit = RemoteController.getUnit();
        EntityHandFlownDrone drone = PilotController.getPilotedDrone();
        Entity camera = unit != null ? unit : drone;
        if (camera != null && camera.world == mc.world && !camera.isDead) {
            if (camera != recording) {
                DroneType type = unit != null ? unit.getDroneType() : drone.getDroneType();
                if (type == null) {
                    return;
                }
                recording = camera;
                track = new FlightTrack(type.getId());
            }
            track.record(camera.posX, camera.posY, camera.posZ);
            return;
        }

        if (recording != null) {
            recording = null;
            if (!hinted && track.duration() > 0 && DroneKeys.BLACK_BOX.getKeyCode() != 0) {
                mc.player.sendMessage(new TextComponentTranslation("message.combat_drones.black_box", Tooltips.keyName(DroneKeys.BLACK_BOX)));
                hinted = true;
            }
        }
        if (open && mc.currentScreen == null && !RemoteController.isActive() && mc.player.isEntityAlive()) {
            if (track != null && track.duration() > 0) {
                mc.displayGuiScreen(new GuiBlackBox(track));
            } else {
                mc.player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.no_flight"), true);
            }
        }
    }
}
