package io.github.duckysmacky.combatdrones.common.network;


import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.data.VehicleTypes;
import io.github.duckysmacky.combatdrones.common.network.toclient.ClientConfigReloadPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.DetectorPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.DroneStatePacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.EffectPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.EngineSoundPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.FiberPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.GunFirePacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.IntelPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.LockProgressPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.LockWarningPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.MapTilePacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.PlannerOpenPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.RadarScanPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.RemoteSessionPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.StingerStatePacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.TabletStatusPacket;
import io.github.duckysmacky.combatdrones.common.network.toclient.TypeSyncPacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.AircraftEnginePacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.AircraftModePacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.ControlInputPacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.DesignatePacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.FlarePacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.GunnerInputPacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.LauncherInputPacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.MapTileRequestPacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.PlaneInputPacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.PlannerMarkPacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.PlannerRequestPacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.PlannerSubmitPacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.RadarRequestPacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.ReconLookPacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.RemoteRequestPacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.SwitchSlotPacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.TabletActionPacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.TogglePilotPacket;
import io.github.duckysmacky.combatdrones.common.network.toserver.TriggerPacket;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

import java.util.function.BiConsumer;

/**
 * The mod's packet channel. Client-bound handlers only schedule work and call into {@code client.network.ClientPacketHandlers},
 * so a dedicated server never has to load a client class while registering them.
 */
@Mod.EventBusSubscriber(modid = CombatDrones.MOD_ID)
public final class ModNetwork {
    public static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel(CombatDrones.MOD_ID);

    private ModNetwork() {
    }

    public static void register() {
        int id = 0;
        toClient(TypeSyncPacket.class, id++);
        toServer(TogglePilotPacket.class, id++, TogglePilotPacket::handle);
        toServer(ControlInputPacket.class, id++, ControlInputPacket::handle);
        toClient(DroneStatePacket.class, id++);
        toServer(TriggerPacket.class, id++, TriggerPacket::handle);
        toClient(PlannerOpenPacket.class, id++);
        toServer(PlannerRequestPacket.class, id++, PlannerRequestPacket::handle);
        toServer(PlannerSubmitPacket.class, id++, PlannerSubmitPacket::handle);
        toServer(RemoteRequestPacket.class, id++, RemoteRequestPacket::handle);
        toClient(RemoteSessionPacket.class, id++);
        toServer(PlaneInputPacket.class, id++, PlaneInputPacket::handle);
        toServer(DesignatePacket.class, id++, DesignatePacket::handle);
        toClient(GunFirePacket.class, id++);
        toServer(PlannerMarkPacket.class, id++, PlannerMarkPacket::handle);
        toClient(IntelPacket.class, id++);
        toServer(ReconLookPacket.class, id++, ReconLookPacket::handle);
        toClient(LockProgressPacket.class, id++);
        toServer(MapTileRequestPacket.class, id++, MapTileRequestPacket::handle);
        toClient(MapTilePacket.class, id++);
        toClient(EngineSoundPacket.class, id++);
        toClient(EffectPacket.class, id++);
        toClient(ClientConfigReloadPacket.class, id++);
        toServer(TabletActionPacket.class, id++, TabletActionPacket::handle);
        toClient(TabletStatusPacket.class, id++);
        toServer(GunnerInputPacket.class, id++, GunnerInputPacket::handle);
        toServer(AircraftModePacket.class, id++, AircraftModePacket::handle);
        toClient(LockWarningPacket.class, id++);
        toClient(DetectorPacket.class, id++);
        toServer(LauncherInputPacket.class, id++, LauncherInputPacket::handle);
        toClient(StingerStatePacket.class, id++);
        toClient(FiberPacket.class, id++);
        toServer(FlarePacket.class, id++, FlarePacket::handle);
        toServer(RadarRequestPacket.class, id++, RadarRequestPacket::handle);
        toClient(RadarScanPacket.class, id++);
        toServer(AircraftEnginePacket.class, id++, AircraftEnginePacket::handle);
        toServer(SwitchSlotPacket.class, id++, SwitchSlotPacket::handle);
    }

    private static <T extends IMessage> void toClient(Class<T> type, int id) {
        CHANNEL.registerMessage(new ClientHandler<>(), type, id, Side.CLIENT);
    }

    private static <T extends IMessage> void toServer(Class<T> type, int id, BiConsumer<T, EntityPlayerMP> action) {
        CHANNEL.registerMessage(new ServerHandler<>(action), type, id, Side.SERVER);
    }

    /** After a config reload: everyone gets the new stats right away. */
    public static void syncTypesToAll() {
        CHANNEL.sendToAll(new TypeSyncPacket(VehicleTypes.all()));
    }

    /** Clients predict flight locally, so they need the server's (possibly overridden) stats, not their own files. */
    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            CHANNEL.sendTo(new TypeSyncPacket(VehicleTypes.all()), (EntityPlayerMP) event.player);
        }
    }

    private static final class ClientHandler<T extends IMessage> implements IMessageHandler<T, IMessage> {
        @Override
        public IMessage onMessage(T message, MessageContext context) {
            FMLCommonHandler.instance().getWorldThread(context.netHandler)
                    .addScheduledTask(() -> CombatDrones.proxy.handleClientPacket(message));
            return null;
        }
    }

    private static final class ServerHandler<T extends IMessage> implements IMessageHandler<T, IMessage> {
        private final BiConsumer<T, EntityPlayerMP> action;

        private ServerHandler(BiConsumer<T, EntityPlayerMP> action) {
            this.action = action;
        }

        @Override
        public IMessage onMessage(T message, MessageContext context) {
            EntityPlayerMP player = context.getServerHandler().player;
            FMLCommonHandler.instance().getWorldThread(context.netHandler)
                    .addScheduledTask(() -> action.accept(message, player));
            return null;
        }
    }
}
