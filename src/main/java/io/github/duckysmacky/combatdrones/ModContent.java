package io.github.duckysmacky.combatdrones;

import io.github.duckysmacky.combatdrones.config.ModConfig;
import io.github.duckysmacky.combatdrones.entity.EntityBomb;
import io.github.duckysmacky.combatdrones.entity.EntityCargoCrate;
import io.github.duckysmacky.combatdrones.entity.EntityCruiseMissile;
import io.github.duckysmacky.combatdrones.entity.EntityEmpBlast;
import io.github.duckysmacky.combatdrones.entity.EntityEmpOrb;
import io.github.duckysmacky.combatdrones.entity.EntityEmpStation;
import io.github.duckysmacky.combatdrones.entity.EntityFlare;
import io.github.duckysmacky.combatdrones.entity.EntitySamLauncher;
import io.github.duckysmacky.combatdrones.entity.EntityHandFlownDrone;
import io.github.duckysmacky.combatdrones.entity.EntityLaunchRamp;
import io.github.duckysmacky.combatdrones.entity.EntityMissilePad;
import io.github.duckysmacky.combatdrones.entity.EntityPilotBody;
import io.github.duckysmacky.combatdrones.entity.EntityPlaneWreck;
import io.github.duckysmacky.combatdrones.entity.EntityRampUnit;
import io.github.duckysmacky.combatdrones.entity.EntityRunway;
import io.github.duckysmacky.combatdrones.entity.EntityRocket;
import io.github.duckysmacky.combatdrones.entity.EntityRocketArtillery;
import io.github.duckysmacky.combatdrones.item.ItemBattery;
import io.github.duckysmacky.combatdrones.item.ItemBomb;
import io.github.duckysmacky.combatdrones.item.ItemCargoCrate;
import io.github.duckysmacky.combatdrones.item.ItemDrone;
import io.github.duckysmacky.combatdrones.item.ItemDroneRadar;
import io.github.duckysmacky.combatdrones.item.ItemEmpBlast;
import io.github.duckysmacky.combatdrones.item.ItemEmpGun;
import io.github.duckysmacky.combatdrones.item.ItemRepairTool;
import io.github.duckysmacky.combatdrones.item.ItemEmpStation;
import io.github.duckysmacky.combatdrones.item.ItemSamLauncher;
import io.github.duckysmacky.combatdrones.item.ItemFuel;
import io.github.duckysmacky.combatdrones.item.ItemGoggles;
import io.github.duckysmacky.combatdrones.item.ItemGrenade;
import io.github.duckysmacky.combatdrones.item.ItemLaunchRamp;
import io.github.duckysmacky.combatdrones.item.ItemMissilePad;
import io.github.duckysmacky.combatdrones.item.ItemRocketArtillery;
import io.github.duckysmacky.combatdrones.item.ItemMissionPlanner;
import io.github.duckysmacky.combatdrones.item.ItemPilotDetector;
import io.github.duckysmacky.combatdrones.item.ItemRemote;
import io.github.duckysmacky.combatdrones.item.ItemStinger;
import io.github.duckysmacky.combatdrones.item.ItemMissileTablet;
import io.github.duckysmacky.combatdrones.item.ItemWithTooltip;
import io.github.duckysmacky.combatdrones.type.AerialBombType;
import io.github.duckysmacky.combatdrones.type.BatteryPack;
import io.github.duckysmacky.combatdrones.type.BombType;
import io.github.duckysmacky.combatdrones.type.DroneType;
import io.github.duckysmacky.combatdrones.type.DroneTypes;
import io.github.duckysmacky.combatdrones.type.FuelType;
import io.github.duckysmacky.combatdrones.type.RocketType;
import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.EnumHelper;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.EntityEntryBuilder;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Registers every item and block. Placeholder plain items until each one gets behaviour. */
@Mod.EventBusSubscriber(modid = CombatDrones.MOD_ID)
public final class ModContent {
    public static final CreativeTabs TAB = new CreativeTabs(CombatDrones.MOD_ID) {
        @Override
        public ItemStack createIcon() {
            return new ItemStack(fpvRemote);
        }

        /** Grouped by role (see {@link #tabRank}) instead of registry ID order, which existing worlds would keep. */
        @Override
        @SideOnly(Side.CLIENT)
        public void displayAllRelevantItems(NonNullList<ItemStack> items) {
            super.displayAllRelevantItems(items);
            items.sort(Comparator.comparingInt(ModContent::tabRank));
        }
    };

    /** Hand-flown, then ramp-launched drones in this order; types not listed go last in their group. */
    private static final List<String> DRONE_TAB_ORDER = Arrays.asList("racer_drone", "standard_drone", "recon_drone", "fiber_drone", "dji_drone",
            "loitering_light", "loitering_heavy", "rocket_plane", "bullet_plane", "fighter_jet", "gunship", "stealth_bomber", "cargo_plane", "recon_uav", "cruise_missile");

    /**
     * Creative tab position: FPV gear (0+), hand-flown drones (100+), batteries and payloads (200+), ramp gear (400+),
     * ramp units (500+), the SAM Launcher (600+), vehicle ammo (650+), anti-drone gear (700+), anything else (800).
     */
    @SafeVarargs
    private static List<Item> concat(Collection<Item>... parts) {
        List<Item> all = new ArrayList<>();
        for (Collection<Item> part : parts) {
            all.addAll(part);
        }
        return all;
    }

    private static int tabRank(ItemStack stack) {
        Item item = stack.getItem();
        if (item instanceof ItemDrone) {
            DroneType type = ((ItemDrone) item).getDroneType();
            int index = type == null ? -1 : DRONE_TAB_ORDER.indexOf(type.getId());
            boolean handFlown = type != null && type.getCategory() == DroneType.Category.HAND_FLOWN;
            return (handFlown ? 100 : 500) + (index < 0 ? 99 : index);
        }
        int[] bases = {0, 200, 400, 600, 650, 700};
        List<List<Item>> groups = Arrays.asList(
                Arrays.asList(fpvRemote, fpvGoggles),
                Arrays.asList(lightBattery, standardBattery, heavyBattery, fragGrenade, bombLight, bomb, bombHeavy),
                concat(Arrays.asList(launchRamp, lightRunway, heavyRunway, missionPlanner), fuels.values(), Arrays.asList(cargoCrate, missilePad, missileTablet, rocketArtillery)),
                Arrays.asList(samLauncher),
                Arrays.asList(rocket, rocketHeavy, rifleRounds, airMissile, flareCartridge, cannonShell, howitzerShell,
                        aerialBombSmall, aerialBombMedium, aerialBombLarge, artilleryRocket, interceptorMissile),
                Arrays.asList(pilotDetector, empStation, empBlast, stinger, stingerMissile, empGun, empCell, repairTool, droneRadar));
        for (int group = 0; group < groups.size(); group++) {
            int index = groups.get(group).indexOf(item);
            if (index >= 0) {
                return bases[group] + index;
            }
        }
        return 800;
    }

    /** FPV Goggles do not wear out. */
    private static final ItemArmor.ArmorMaterial GOGGLES_MATERIAL = EnumHelper.addArmorMaterial(
            CombatDrones.MOD_ID + ":goggles", CombatDrones.MOD_ID + ":goggles", 0, new int[] {0, 0, 0, 2}, 0, SoundEvents.ITEM_ARMOR_EQUIP_LEATHER, 0.0F);

    /** Every registered item, in creative-tab order. The client registers one model per entry. */
    public static final List<Item> ITEMS = new ArrayList<>();

    public static Item launchRamp;
    public static Item lightRunway;
    public static Item heavyRunway;
    public static Item cargoCrate;
    public static Item missilePad;
    public static Item missileTablet;
    public static Item rocketArtillery;
    public static Item artilleryRocket;

    public static Item lightBattery;
    public static Item standardBattery;
    public static Item heavyBattery;
    public static final Map<FuelType, Item> fuels = new EnumMap<>(FuelType.class);
    public static Item fpvRemote;
    public static Item fpvGoggles;
    public static Item missionPlanner;
    public static Item fragGrenade;
    public static Item bombLight;
    public static Item bomb;
    public static Item bombHeavy;
    public static Item rocket;
    public static Item rocketHeavy;
    public static Item rifleRounds;
    public static Item airMissile;
    public static Item flareCartridge;
    public static Item cannonShell;
    public static Item howitzerShell;
    public static Item aerialBombSmall;
    public static Item aerialBombMedium;
    public static Item aerialBombLarge;
    public static Item pilotDetector;
    public static Item droneRadar;
    public static Item empStation;
    public static Item empBlast;
    public static Item stinger;
    public static Item stingerMissile;
    public static Item empGun;
    public static Item repairTool;
    public static Item empCell;
    public static Item samLauncher;
    public static Item interceptorMissile;

    private ModContent() {
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        launchRamp = register(event, named(new ItemLaunchRamp(EntityLaunchRamp.Kind.MUNITION), EntityLaunchRamp.Kind.MUNITION.getName()));
        lightRunway = register(event, named(new ItemLaunchRamp(EntityLaunchRamp.Kind.LIGHT_RUNWAY), EntityLaunchRamp.Kind.LIGHT_RUNWAY.getName()));
        heavyRunway = register(event, named(new ItemLaunchRamp(EntityLaunchRamp.Kind.HEAVY_RUNWAY), EntityLaunchRamp.Kind.HEAVY_RUNWAY.getName()));
        fpvRemote = register(event, named(new ItemRemote(), "fpv_remote"));
        fpvGoggles = register(event, named(new ItemGoggles(GOGGLES_MATERIAL), "fpv_goggles"));
        missionPlanner = register(event, named(new ItemMissionPlanner(), "mission_planner"));
        cargoCrate = register(event, named(new ItemCargoCrate(), "cargo_crate"));
        missilePad = register(event, named(new ItemMissilePad(), "missile_pad"));
        missileTablet = register(event, named(new ItemMissileTablet(), "missile_control_tablet"));
        rocketArtillery = register(event, named(new ItemRocketArtillery(), "rocket_artillery"));
        artilleryRocket = register(event, named(new ItemWithTooltip("tooltip.combat_drones.drone.blast",
                () -> ModConfig.artilleryBlastPower), "artillery_rocket").setMaxStackSize(12));
        lightBattery = register(event, named(new ItemBattery(BatteryPack.LIGHT), BatteryPack.LIGHT.itemName()));
        standardBattery = register(event, named(new ItemBattery(BatteryPack.STANDARD), BatteryPack.STANDARD.itemName()));
        heavyBattery = register(event, named(new ItemBattery(BatteryPack.HEAVY), BatteryPack.HEAVY.itemName()));
        for (FuelType fuel : FuelType.values()) {
            fuels.put(fuel, register(event, named(new ItemFuel(fuel), fuel.itemName())));
        }
        fragGrenade = register(event, named(new ItemGrenade(), "frag_grenade").setMaxStackSize(16));
        bombLight = register(event, named(new ItemBomb(BombType.LIGHT, 64), BombType.LIGHT.itemName()));
        bomb = register(event, named(new ItemBomb(BombType.MEDIUM, 32), BombType.MEDIUM.itemName()));
        bombHeavy = register(event, named(new ItemBomb(BombType.HEAVY, 16), BombType.HEAVY.itemName()));
        rocket = register(event, named(new ItemWithTooltip("tooltip.combat_drones.drone.blast",
                RocketType.LIGHT::getBlastPower), RocketType.LIGHT.itemName()));
        rocketHeavy = register(event, named(new ItemWithTooltip("tooltip.combat_drones.drone.blast",
                RocketType.HEAVY::getBlastPower), RocketType.HEAVY.itemName()).setMaxStackSize(16));
        rifleRounds = register(event, simpleItem("rifle_rounds"));
        airMissile = register(event, named(new ItemWithTooltip("tooltip.combat_drones.drone.blast",
                () -> ModConfig.airMissileBlastPower), "air_missile").setMaxStackSize(16));
        flareCartridge = register(event, simpleItem("flare_cartridge").setMaxStackSize(16));
        cannonShell = register(event, simpleItem("cannon_shell"));
        howitzerShell = register(event, simpleItem("howitzer_shell").setMaxStackSize(16));
        aerialBombSmall = register(event, simpleItem(AerialBombType.SMALL.itemName()));
        aerialBombMedium = register(event, simpleItem(AerialBombType.MEDIUM.itemName()).setMaxStackSize(32));
        aerialBombLarge = register(event, simpleItem(AerialBombType.LARGE.itemName()).setMaxStackSize(16));
        pilotDetector = register(event, named(new ItemPilotDetector(), "pilot_detector"));
        droneRadar = register(event, named(new ItemDroneRadar(), "drone_radar"));
        empStation = register(event, named(new ItemEmpStation(), "emp_station"));
        empBlast = register(event, named(new ItemEmpBlast(), "emp_blast"));
        stinger = register(event, named(new ItemStinger(), "stinger"));
        stingerMissile = register(event, simpleItem("stinger_missile"));
        empGun = register(event, named(new ItemEmpGun(), "emp_gun"));
        repairTool = register(event, named(new ItemRepairTool(), "repair_tool"));
        empCell = register(event, simpleItem("emp_cell"));
        samLauncher = register(event, named(new ItemSamLauncher(), "sam_launcher"));
        interceptorMissile = register(event, simpleItem("interceptor_missile").setMaxStackSize(16));
        // One placeable item per data-defined type; the registry name is the type ID
        for (DroneType type : DroneTypes.all()) {
            register(event, named(new ItemDrone(type.getId()), type.getId()));
        }
    }

    /**
     * Retired blocks just disappear from old worlds: the Launch Ramp (now an entity) and the never functional Rearm
     * Station.
     */
    @SubscribeEvent
    public static void dropRetiredBlocks(RegistryEvent.MissingMappings<Block> event) {
        for (RegistryEvent.MissingMappings.Mapping<Block> mapping : event.getAllMappings()) {
            if (mapping.key.equals(new ResourceLocation(CombatDrones.MOD_ID, "launch_ramp"))
                    || mapping.key.equals(new ResourceLocation(CombatDrones.MOD_ID, "rearm_station"))) {
                mapping.ignore();
            }
        }
    }

    /**
     * Renamed items carry over: the Missile Control Tablet was briefly the Strike Laptop (link and all), the Striker
     * and Spitfire were the Strike and Attack Planes and before that the two Gunship Planes (fuel and ammo kept), the
     * FPV drones were the three racers.
     * Retired items (the Rearm Station, the Plane Ramp, the universal Fuel Can) just disappear.
     */
    private static final List<String> RETIRED_ITEMS = Arrays.asList("rearm_station", "plane_ramp", "fuel_can");

    @SubscribeEvent
    public static void remapRenamedItems(RegistryEvent.MissingMappings<Item> event) {
        for (RegistryEvent.MissingMappings.Mapping<Item> mapping : event.getAllMappings()) {
            if (RETIRED_ITEMS.contains(mapping.key.getPath()) && mapping.key.getNamespace().equals(CombatDrones.MOD_ID)) {
                mapping.ignore();
                continue;
            }
            if (mapping.key.equals(new ResourceLocation(CombatDrones.MOD_ID, "strike_laptop"))) {
                mapping.remap(missileTablet);
                continue;
            }
            String renamed = DroneTypes.migrateId(mapping.key.getPath());
            if (mapping.key.getNamespace().equals(CombatDrones.MOD_ID) && !renamed.equals(mapping.key.getPath())) {
                Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(CombatDrones.MOD_ID, renamed));
                if (item != null) {
                    mapping.remap(item);
                }
            }
        }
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
                .entity(EntityRampUnit.class)
                .id(new ResourceLocation(CombatDrones.MOD_ID, "ramp_unit"), 2)
                .name(CombatDrones.MOD_ID + ".ramp_unit")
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
                .entity(EntityRocket.class)
                .id(new ResourceLocation(CombatDrones.MOD_ID, "rocket"), 5)
                .name(CombatDrones.MOD_ID + ".rocket")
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

    public static Item bombItem(BombType type) {
        switch (type) {
            case LIGHT:
                return bombLight;
            case HEAVY:
                return bombHeavy;
            default:
                return bomb;
        }
    }

    public static Item rampItem(EntityLaunchRamp.Kind kind) {
        return kind == EntityLaunchRamp.Kind.LIGHT_RUNWAY ? lightRunway : kind == EntityLaunchRamp.Kind.HEAVY_RUNWAY ? heavyRunway : launchRamp;
    }

    public static Item rocketItem(RocketType kind) {
        return kind == RocketType.HEAVY ? rocketHeavy : rocket;
    }

    public static Item aerialBombItem(AerialBombType kind) {
        return kind == AerialBombType.LARGE ? aerialBombLarge : kind == AerialBombType.MEDIUM ? aerialBombMedium : aerialBombSmall;
    }

    public static Item batteryItem(BatteryPack pack) {
        switch (pack) {
            case STANDARD:
                return standardBattery;
            case HEAVY:
                return heavyBattery;
            default:
                return lightBattery;
        }
    }

    private static Item simpleItem(String name) {
        return named(new ItemWithTooltip(), name);
    }

    private static Item named(Item item, String name) {
        return item.setRegistryName(CombatDrones.MOD_ID, name).setTranslationKey(CombatDrones.MOD_ID + "." + name).setCreativeTab(TAB);
    }

    private static Item register(RegistryEvent.Register<Item> event, Item item) {
        event.getRegistry().register(item);
        ITEMS.add(item);
        return item;
    }
}
