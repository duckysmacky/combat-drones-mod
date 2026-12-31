package io.github.duckysmacky.combatdrones.client.network;


import io.github.duckysmacky.combatdrones.client.cache.ClientIntel;
import io.github.duckysmacky.combatdrones.client.cache.ClientMapTiles;
import io.github.duckysmacky.combatdrones.client.fx.Effects;
import io.github.duckysmacky.combatdrones.client.gui.screen.GuiDroneRadar;
import io.github.duckysmacky.combatdrones.client.gui.screen.GuiMissileTablet;
import io.github.duckysmacky.combatdrones.client.gui.screen.GuiMissionPlanner;
import io.github.duckysmacky.combatdrones.client.input.LauncherController;
import io.github.duckysmacky.combatdrones.client.input.RemoteController;
import io.github.duckysmacky.combatdrones.client.render.entity.FiberRenderer;
import io.github.duckysmacky.combatdrones.client.sound.DroneSounds;
import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.config.ModConfig;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityHandFlownDrone;
import io.github.duckysmacky.combatdrones.common.item.ItemDroneRadar;
import io.github.duckysmacky.combatdrones.common.network.toclient.DetectorPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.DroneStatePacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.EffectPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.EngineSoundPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.FiberPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.GunFirePacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.IntelPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.TabletStatusPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.LockProgressPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.LockWarningPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.MapTilePacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.PlannerOpenPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.RadarScanPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.RemoteSessionPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.StingerStatePacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.TypeSyncPacket;
import io.github.duckysmacky.combatdrones.common.data.VehicleTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;

/** Client-side bodies of client-bound packet handlers; only ever invoked on the client thread. */
public final class ClientPacketHandlers {
    private ClientPacketHandlers() {
    }

    public static void handle(Object packet) {
        if (packet instanceof TypeSyncPacket) {
            onTypeSync((TypeSyncPacket) packet);
        } else if (packet instanceof io.github.duckysmacky.combatdrones.common.network.toclient.ClientConfigReloadPacket) {
            onClientConfigReload();
        } else if (packet instanceof PlannerOpenPacket) {
            onPlannerOpen((PlannerOpenPacket) packet);
        } else if (packet instanceof RadarScanPacket) {
            onRadarScan((RadarScanPacket) packet);
        } else if (packet instanceof RemoteSessionPacket) {
            onRemoteSession((RemoteSessionPacket) packet);
        } else if (packet instanceof TabletStatusPacket) {
            onTabletStatus((TabletStatusPacket) packet);
        } else if (packet instanceof GunFirePacket) {
            onGunFire((GunFirePacket) packet);
        } else if (packet instanceof EffectPacket) {
            onEffect((EffectPacket) packet);
        } else if (packet instanceof IntelPacket) {
            onIntel((IntelPacket) packet);
        } else if (packet instanceof DetectorPacket) {
            onDetector((DetectorPacket) packet);
        } else if (packet instanceof EngineSoundPacket) {
            onEngineSounds((EngineSoundPacket) packet);
        } else if (packet instanceof MapTilePacket) {
            onMapTiles((MapTilePacket) packet);
        } else if (packet instanceof LockProgressPacket) {
            onLockProgress((LockProgressPacket) packet);
        } else if (packet instanceof LockWarningPacket) {
            onLockWarning((LockWarningPacket) packet);
        } else if (packet instanceof StingerStatePacket) {
            onStingerState((StingerStatePacket) packet);
        } else if (packet instanceof FiberPacket) {
            onFiber((FiberPacket) packet);
        } else if (packet instanceof DroneStatePacket) {
            onDroneState((DroneStatePacket) packet);
        }
    }

    public static void onTypeSync(TypeSyncPacket packet) {
        VehicleTypes.applyServerTypes(packet.getTypesJson());
        packet.applyEquipment();
    }

    public static void onClientConfigReload() {
        Minecraft minecraft = Minecraft.getMinecraft();
        String message;
        try {
            ModConfig.reloadClient();
            message = TextFormatting.GREEN + "[client] options of " + ModConfig.FILE_NAME + " reloaded";
        } catch (RuntimeException e) {
            CombatDrones.logger.error("Client config reload failed, keeping the previous values", e);
            message = TextFormatting.RED + "Couldn't reload " + ModConfig.FILE_NAME + ", keeping the previous values: " + e.getMessage();
        }
        if (minecraft.player != null) {
            minecraft.player.sendMessage(new TextComponentString(message));
        }
    }

    public static void onPlannerOpen(PlannerOpenPacket packet) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.currentScreen instanceof GuiMissionPlanner) {
            ((GuiMissionPlanner) minecraft.currentScreen).update(packet);
        } else if (!packet.refresh) {
            minecraft.displayGuiScreen(new GuiMissionPlanner(packet));
        }
    }

    public static void onRadarScan(RadarScanPacket packet) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.player == null || minecraft.player.dimension != packet.dimension || !ItemDroneRadar.isHeldBy(minecraft.player)) {
            return;
        }
        if (minecraft.currentScreen instanceof GuiDroneRadar) {
            ((GuiDroneRadar) minecraft.currentScreen).update(packet);
        } else if (packet.open && minecraft.currentScreen == null) {
            minecraft.displayGuiScreen(new GuiDroneRadar(packet));
        }
    }

    public static void onRemoteSession(RemoteSessionPacket packet) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (packet.getUnitId() >= 0 && minecraft.currentScreen instanceof GuiMissileTablet) {
            minecraft.displayGuiScreen(null); // the strike began: into the missile's camera
        }
        RemoteController.onSession(packet.getUnitId(), packet.isControl(), packet.isDrone(), packet.usesController(), packet.getSlot(),
                new Vec3d(packet.getHomeX(), packet.getHomeY(), packet.getHomeZ()));
    }

    public static void onTabletStatus(TabletStatusPacket packet) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.currentScreen instanceof GuiMissileTablet) {
            ((GuiMissileTablet) minecraft.currentScreen).update(packet);
        } else if (packet.open) {
            minecraft.displayGuiScreen(new GuiMissileTablet(packet));
        }
    }

    public static void onGunFire(GunFirePacket packet) {
        Effects.gunFire(packet);
    }

    public static void onEffect(EffectPacket packet) {
        Effects.onEffect(packet);
    }

    public static void onIntel(IntelPacket packet) {
        ClientIntel.set(packet.getEntries());
    }

    public static void onDetector(DetectorPacket packet) {
        ClientIntel.addDetections(packet.getFound(), packet.getTicks(), packet.isOwn());
    }

    public static void onEngineSounds(EngineSoundPacket packet) {
        DroneSounds.onFarEngines(packet);
    }

    public static void onMapTiles(MapTilePacket packet) {
        ClientMapTiles.accept(packet);
    }

    public static void onLockProgress(LockProgressPacket packet) {
        ClientIntel.setLockProgress(packet.getProgress());
    }

    public static void onLockWarning(LockWarningPacket packet) {
        ClientIntel.setWarning(packet.isLocked(), packet.getValue(), packet.getSource(), packet.getVehicleId(), packet.getVehicleType(),
                packet.getLauncherId());
    }

    public static void onStingerState(StingerStatePacket packet) {
        LauncherController.onState(packet.getTargetId(), packet.getProgress());
    }

    public static void onFiber(FiberPacket packet) {
        FiberRenderer.accept(packet);
    }

    public static void onDroneState(DroneStatePacket packet) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.world == null) {
            return;
        }
        Entity entity = minecraft.world.getEntityByID(packet.getDroneId());
        if (entity instanceof EntityHandFlownDrone && ((EntityHandFlownDrone) entity).isLocallyPiloted()) {
            ((EntityHandFlownDrone) entity).reconcile(packet.getSequence(), packet.getState(), packet.getBatteryFraction());
        }
    }
}
