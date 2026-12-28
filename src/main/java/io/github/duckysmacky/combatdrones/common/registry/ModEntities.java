package io.github.duckysmacky.combatdrones.common.registry;

import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityBomb;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityCargoCrate;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityEmpBlast;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityEmpOrb;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityFlare;
import io.github.duckysmacky.combatdrones.common.entity.projectile.EntityProjectile;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityEmpStation;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityLaunchRamp;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityMissilePad;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityRocketArtillery;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityRunway;
import io.github.duckysmacky.combatdrones.common.entity.station.EntitySamLauncher;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityCruiseMissile;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityHandFlownDrone;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityPilotBody;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityPlaneWreck;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.EntityEntryBuilder;

/** Registers every mod entity. */
@Mod.EventBusSubscriber(modid = CombatDrones.MOD_ID)
public final class ModEntities {
    private ModEntities() {
    }


    @SubscribeEvent
    public static void registerEntities(RegistryEvent.Register<EntityEntry> event) {
        // Update every tick: FPV pilots and spectators need smooth motion, not the default 3-tick cadence
        event.getRegistry().register(EntityEntryBuilder.create()
                .entity(EntityHandFlownDrone.class)
                .id(new ResourceLocation(CombatDrones.MOD_ID, "hand_flown_drone"), 0)
                .name(CombatDrones.MOD_ID + ".hand_flown_drone")
                .tracker(160, 1, false)
                .build());
        event.getRegistry().register(EntityEntryBuilder.create()
                .entity(EntityBomb.class)
                .id(new ResourceLocation(CombatDrones.MOD_ID, "bomb"), 1)
                .name(CombatDrones.MOD_ID + ".bomb")
                .tracker(160, 1, true)
                .build());
        event.getRegistry().register(EntityEntryBuilder.create()
                .entity(EntityAircraft.class)
                .id(new ResourceLocation(CombatDrones.MOD_ID, "aircraft"), 2)
                .name(CombatDrones.MOD_ID + ".aircraft")
                .tracker(160, 1, false)
                .build());
        // Static: the yaw it was placed with arrives in the spawn packet, nothing to stream afterwards
        event.getRegistry().register(EntityEntryBuilder.create()
                .entity(EntityLaunchRamp.class)
                .id(new ResourceLocation(CombatDrones.MOD_ID, "launch_ramp"), 3)
                .name(CombatDrones.MOD_ID + ".launch_ramp")
                .tracker(128, 20, false)
                .build());
        event.getRegistry().register(EntityEntryBuilder.create()
                .entity(EntityRunway.class)
                .id(new ResourceLocation(CombatDrones.MOD_ID, "runway"), 10)
                .name(CombatDrones.MOD_ID + ".runway")
                .tracker(192, 20, false)
                .build());
        // Stands still; equipment changes go out with the regular living-entity updates
        event.getRegistry().register(EntityEntryBuilder.create()
                .entity(EntityPilotBody.class)
                .id(new ResourceLocation(CombatDrones.MOD_ID, "pilot_body"), 4)
                .name(CombatDrones.MOD_ID + ".pilot_body")
                .tracker(128, 3, false)
                .build());
        event.getRegistry().register(EntityEntryBuilder.create()
                .entity(EntityProjectile.class)
                .id(new ResourceLocation(CombatDrones.MOD_ID, "projectile"), 5)
                .name(CombatDrones.MOD_ID + ".projectile")
                .tracker(160, 1, true)
                .build());
        event.getRegistry().register(EntityEntryBuilder.create()
                .entity(EntityMissilePad.class)
                .id(new ResourceLocation(CombatDrones.MOD_ID, "missile_pad"), 6)
                .name(CombatDrones.MOD_ID + ".missile_pad")
                .tracker(160, 20, false)
                .build());
        // Seen from far off while it climbs; every tick for the pilot's camera in the dive
        event.getRegistry().register(EntityEntryBuilder.create()
                .entity(EntityCruiseMissile.class)
                .id(new ResourceLocation(CombatDrones.MOD_ID, "cruise_missile"), 7)
                .name(CombatDrones.MOD_ID + ".cruise_missile")
                .tracker(256, 1, false)
                .build());
        // Static like the ramps; its charge and on/off state arrive as entity data
        event.getRegistry().register(EntityEntryBuilder.create()
                .entity(EntityEmpStation.class)
                .id(new ResourceLocation(CombatDrones.MOD_ID, "emp_station"), 8)
                .name(CombatDrones.MOD_ID + ".emp_station")
                .tracker(160, 20, false)
                .build());
        // Every tick: it rides along with its user during the build-up
        event.getRegistry().register(EntityEntryBuilder.create()
                .entity(EntityEmpBlast.class)
                .id(new ResourceLocation(CombatDrones.MOD_ID, "emp_blast"), 9)
                .name(CombatDrones.MOD_ID + ".emp_blast")
                .tracker(160, 1, false)
                .build());
        // Every tick, with its velocity: it is fast and drawn as a big field
        event.getRegistry().register(EntityEntryBuilder.create()
                .entity(EntityEmpOrb.class)
                .id(new ResourceLocation(CombatDrones.MOD_ID, "emp_orb"), 11)
                .name(CombatDrones.MOD_ID + ".emp_orb")
                .tracker(160, 1, true)
                .build());
        // Its aim and rocket count arrive as entity data
        event.getRegistry().register(EntityEntryBuilder.create()
                .entity(EntityRocketArtillery.class)
                .id(new ResourceLocation(CombatDrones.MOD_ID, "rocket_artillery"), 12)
                .name(CombatDrones.MOD_ID + ".rocket_artillery")
                .tracker(160, 5, false)
                .build());
        // Often enough for the turret to follow its target smoothly
        event.getRegistry().register(EntityEntryBuilder.create()
                .entity(EntitySamLauncher.class)
                .id(new ResourceLocation(CombatDrones.MOD_ID, "sam_launcher"), 13)
                .name(CombatDrones.MOD_ID + ".sam_launcher")
                .tracker(256, 2, false)
                .build());
        // Burning countermeasure flares: fast-moving bright decoys visible from far away
        event.getRegistry().register(EntityEntryBuilder.create()
                .entity(EntityFlare.class)
                .id(new ResourceLocation(CombatDrones.MOD_ID, "flare"), 14)
                .name(CombatDrones.MOD_ID + ".flare")
                .tracker(256, 1, true)
                .build());
        event.getRegistry().register(EntityEntryBuilder.create()
                .entity(EntityCargoCrate.class)
                .id(new ResourceLocation(CombatDrones.MOD_ID, "cargo_crate"), 15)
                .name(CombatDrones.MOD_ID + ".cargo_crate")
                .tracker(160, 2, false)
                .build());
        event.getRegistry().register(EntityEntryBuilder.create()
                .entity(EntityPlaneWreck.class)
                .id(new ResourceLocation(CombatDrones.MOD_ID, "plane_wreck"), 16)
                .name(CombatDrones.MOD_ID + ".plane_wreck")
                .tracker(256, 10, false)
                .build());
    }
}
