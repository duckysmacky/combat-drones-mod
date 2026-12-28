package io.github.duckysmacky.combatdrones.client;


import io.github.duckysmacky.combatdrones.client.fx.Effects;
import io.github.duckysmacky.combatdrones.client.gui.screen.GuiCargo;
import io.github.duckysmacky.combatdrones.client.input.DroneKeys;
import io.github.duckysmacky.combatdrones.client.render.entity.RenderAircraft;
import io.github.duckysmacky.combatdrones.client.render.entity.RenderCargoCrate;
import io.github.duckysmacky.combatdrones.client.render.entity.RenderEmpBlast;
import io.github.duckysmacky.combatdrones.client.render.entity.RenderEmpOrb;
import io.github.duckysmacky.combatdrones.client.render.entity.RenderEmpStation;
import io.github.duckysmacky.combatdrones.client.render.entity.RenderFlare;
import io.github.duckysmacky.combatdrones.client.render.entity.RenderHandFlownDrone;
import io.github.duckysmacky.combatdrones.client.render.entity.RenderLaunchRamp;
import io.github.duckysmacky.combatdrones.client.render.entity.RenderMissilePad;
import io.github.duckysmacky.combatdrones.client.render.entity.RenderPilotBody;
import io.github.duckysmacky.combatdrones.client.render.entity.RenderPlaneWreck;
import io.github.duckysmacky.combatdrones.client.render.entity.RenderProjectile;
import io.github.duckysmacky.combatdrones.client.render.entity.RenderRocketArtillery;
import io.github.duckysmacky.combatdrones.client.render.entity.RenderSamLauncher;
import io.github.duckysmacky.combatdrones.client.render.model.GeoModels;
import io.github.duckysmacky.combatdrones.client.sound.EmpHumSound;
import io.github.duckysmacky.combatdrones.client.sound.TorchSound;
import io.github.duckysmacky.combatdrones.common.Fx;
import io.github.duckysmacky.combatdrones.client.fx.FxParticle;
import io.github.duckysmacky.combatdrones.client.network.ClientPacketHandlers;
import net.minecraft.world.World;
import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.CommonProxy;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityBomb;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityCargoCrate;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityCruiseMissile;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityHandFlownDrone;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityLaunchRamp;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityEmpBlast;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityEmpOrb;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityEmpStation;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityFlare;
import io.github.duckysmacky.combatdrones.common.entity.station.EntitySamLauncher;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityMissilePad;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityPilotBody;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityProjectile;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityRocketArtillery;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityPlaneWreck;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityRunway;
import io.github.duckysmacky.combatdrones.common.inventory.CargoHolder;
import io.github.duckysmacky.combatdrones.common.inventory.ContainerCargo;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.client.registry.RenderingRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

import javax.annotation.Nullable;

@Mod.EventBusSubscriber(modid = CombatDrones.MOD_ID, value = Side.CLIENT)
public class ClientProxy extends CommonProxy {
    @Override
    public void preInit() {
        RenderingRegistry.registerEntityRenderingHandler(EntityHandFlownDrone.class, RenderHandFlownDrone::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityBomb.class, RenderProjectile::bomb);
        RenderingRegistry.registerEntityRenderingHandler(EntityAircraft.class, RenderAircraft::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityLaunchRamp.class, RenderLaunchRamp::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityRunway.class, RenderLaunchRamp::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityMissilePad.class, RenderMissilePad::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityEmpStation.class, RenderEmpStation::new);
        RenderingRegistry.registerEntityRenderingHandler(EntitySamLauncher.class, RenderSamLauncher::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityEmpBlast.class, RenderEmpBlast::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityEmpOrb.class, RenderEmpOrb::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityCruiseMissile.class, RenderAircraft::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityPilotBody.class, RenderPilotBody::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityProjectile.class, RenderProjectile::rocket);
        RenderingRegistry.registerEntityRenderingHandler(EntityRocketArtillery.class, RenderRocketArtillery::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityFlare.class, RenderFlare::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityCargoCrate.class, RenderCargoCrate::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityPlaneWreck.class, RenderPlaneWreck::new);
        GeoModels.init();
    }

    @Override
    public void fx(World world, Fx kind, double x, double y, double z, double velocityX, double velocityY, double velocityZ, float size) {
        if (world.isRemote) {
            FxParticle.spawn(world, kind, x, y, z, velocityX, velocityY, velocityZ, size);
        }
    }

    @Override
    public void empHum(Entity source) {
        EmpHumSound.ensure(source);
    }

    @Override
    public void torchBurning(EntityLivingBase holder) {
        TorchSound.ensure(holder);
        Effects.torch(holder);
    }

    @Override
    public void handleClientPacket(Object packet) {
        ClientPacketHandlers.handle(packet);
    }

    @Override
    public void init() {
        for (KeyBinding key : DroneKeys.ALL) {
            ClientRegistry.registerKeyBinding(key);
        }
    }

    @Nullable
    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        Entity holder = world.getEntityByID(x);
        return holder instanceof CargoHolder
                ? new GuiCargo(new ContainerCargo(player.inventory, CargoHolder.Access.values()[id], y), ((CargoHolder) holder).getCargoTitle()) : null;
    }

    /**
     * The client only ticks an entity with 32 blocks of loaded chunks all round it, so a unit flying near the edge of
     * the render distance stayed drawn but stopped moving (its client motion runs in onUpdate, and position packets
     * only feed that). Flying units always tick here; on the server their forced chunks already keep them going.
     */
    @SubscribeEvent
    public static void onCanUpdate(EntityEvent.CanUpdate event) {
        Entity entity = event.getEntity();
        if (entity.world.isRemote && (entity instanceof EntityAircraft || entity instanceof EntityHandFlownDrone)) {
            event.setCanUpdate(true);
        }
    }
}
