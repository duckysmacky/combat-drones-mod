package io.github.duckysmacky.combatdrones.common.registry;

import io.github.duckysmacky.combatdrones.common.config.AmmunitionConfig;

import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityLaunchRamp;
import io.github.duckysmacky.combatdrones.common.item.ItemBattery;
import io.github.duckysmacky.combatdrones.common.item.ItemBomb;
import io.github.duckysmacky.combatdrones.common.item.ItemCargoCrate;
import io.github.duckysmacky.combatdrones.common.item.ItemVehicle;
import io.github.duckysmacky.combatdrones.common.item.ItemDroneRadar;
import io.github.duckysmacky.combatdrones.common.item.ItemEmpBlast;
import io.github.duckysmacky.combatdrones.common.item.ItemEmpGun;
import io.github.duckysmacky.combatdrones.common.item.ItemRepairTool;
import io.github.duckysmacky.combatdrones.common.item.ItemEmpStation;
import io.github.duckysmacky.combatdrones.common.item.ItemSamLauncher;
import io.github.duckysmacky.combatdrones.common.item.ItemFuel;
import io.github.duckysmacky.combatdrones.common.item.ItemGoggles;
import io.github.duckysmacky.combatdrones.common.item.ItemGrenade;
import io.github.duckysmacky.combatdrones.common.item.ItemLaunchRamp;
import io.github.duckysmacky.combatdrones.common.item.ItemMissilePad;
import io.github.duckysmacky.combatdrones.common.item.ItemRocketArtillery;
import io.github.duckysmacky.combatdrones.common.item.ItemMissionPlanner;
import io.github.duckysmacky.combatdrones.common.item.ItemPilotDetector;
import io.github.duckysmacky.combatdrones.common.item.ItemRemoteController;
import io.github.duckysmacky.combatdrones.common.item.ItemStinger;
import io.github.duckysmacky.combatdrones.common.item.ItemMissileTablet;
import io.github.duckysmacky.combatdrones.common.item.ItemWithTooltip;
import io.github.duckysmacky.combatdrones.common.data.AerialBombType;
import io.github.duckysmacky.combatdrones.common.data.BatteryPack;
import io.github.duckysmacky.combatdrones.common.data.DropBombType;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.data.VehicleTypes;
import io.github.duckysmacky.combatdrones.common.data.FuelType;
import io.github.duckysmacky.combatdrones.common.data.RocketType;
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
public final class ModItems {
    @SubscribeEvent
    public static void remapItems(RegistryEvent.MissingMappings<Item> event) {
        ResourceLocation oldId = new ResourceLocation(CombatDrones.MOD_ID, "fpv_remote");
        for (RegistryEvent.MissingMappings.Mapping<Item> mapping : event.getAllMappings()) {
            if (oldId.equals(mapping.key)) {
                mapping.remap(remoteController);
            }
        }
    }

    public static final CreativeTabs TAB = new CreativeTabs(CombatDrones.MOD_ID) {
        @Override
        public ItemStack createIcon() {
            return new ItemStack(remoteController);
        }

        /** Grouped by role (see {@link #tabRank}) instead of registry ID order, which existing worlds would keep. */
        @Override
        @SideOnly(Side.CLIENT)
        public void displayAllRelevantItems(NonNullList<ItemStack> items) {
            super.displayAllRelevantItems(items);
            items.sort(Comparator.comparingInt(ModItems::tabRank));
        }
    };

    /** Hand-flown, then ramp-launched drones in this order; types not listed go last in their group. */
    private static final List<String> DRONE_TAB_ORDER = Arrays.asList("racer_drone", "standard_drone", "recon_drone", "fiber_drone", "dji_drone",
            "loitering_light", "loitering_heavy", "striker", "spitfire", "viper", "gunship", "stealth_bomber", "cargo_plane", "recon_uav", "cruise_missile");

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
        if (item instanceof ItemVehicle) {
            VehicleType type = ((ItemVehicle) item).getVehicleType();
            int index = type == null ? -1 : DRONE_TAB_ORDER.indexOf(type.getId());
            boolean handFlown = type != null && type.getCategory() == VehicleType.Category.DRONE;
            return (handFlown ? 100 : 500) + (index < 0 ? 99 : index);
        }
        int[] bases = {0, 200, 400, 600, 650, 700};
        List<List<Item>> groups = Arrays.asList(
                Arrays.asList(remoteController, advancedRemoteController, fpvGoggles),
                Arrays.asList(lightBattery, standardBattery, heavyBattery, fragGrenade, bombLight, bombMedium, bombHeavy),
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
    public static Item remoteController;
    public static Item advancedRemoteController;
    public static Item fpvGoggles;
    public static Item missionPlanner;
    public static Item fragGrenade;
    public static Item bombLight;
    public static Item bombMedium;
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

    private ModItems() {
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        launchRamp = register(event, named(new ItemLaunchRamp(EntityLaunchRamp.Kind.MUNITION), EntityLaunchRamp.Kind.MUNITION.getName()));
        lightRunway = register(event, named(new ItemLaunchRamp(EntityLaunchRamp.Kind.LIGHT_RUNWAY), EntityLaunchRamp.Kind.LIGHT_RUNWAY.getName()));
        heavyRunway = register(event, named(new ItemLaunchRamp(EntityLaunchRamp.Kind.HEAVY_RUNWAY), EntityLaunchRamp.Kind.HEAVY_RUNWAY.getName()));
        remoteController = register(event, named(new ItemRemoteController(), "remote_controller"));
        advancedRemoteController = register(event, named(new ItemRemoteController(), "advanced_remote_controller"));
        fpvGoggles = register(event, named(new ItemGoggles(GOGGLES_MATERIAL), "fpv_goggles"));
        missionPlanner = register(event, named(new ItemMissionPlanner(), "mission_planner"));
        cargoCrate = register(event, named(new ItemCargoCrate(), "cargo_crate"));
        missilePad = register(event, named(new ItemMissilePad(), "missile_pad"));
        missileTablet = register(event, named(new ItemMissileTablet(), "missile_control_tablet"));
        rocketArtillery = register(event, named(new ItemRocketArtillery(), "rocket_artillery"));
        artilleryRocket = register(event, named(new ItemWithTooltip("tooltip.combat_drones.drone.blast",
                () -> AmmunitionConfig.artilleryBlastPower), "artillery_rocket").setMaxStackSize(12));
        lightBattery = register(event, named(new ItemBattery(BatteryPack.LIGHT), BatteryPack.LIGHT.itemName()));
        standardBattery = register(event, named(new ItemBattery(BatteryPack.STANDARD), BatteryPack.STANDARD.itemName()));
        heavyBattery = register(event, named(new ItemBattery(BatteryPack.HEAVY), BatteryPack.HEAVY.itemName()));
        for (FuelType fuel : FuelType.values()) {
            fuels.put(fuel, register(event, named(new ItemFuel(fuel), fuel.itemName())));
        }
        fragGrenade = register(event, named(new ItemGrenade(), "frag_grenade").setMaxStackSize(16));
        bombLight = register(event, named(new ItemBomb(DropBombType.LIGHT, 64), DropBombType.LIGHT.itemName()));
        bombMedium = register(event, named(new ItemBomb(DropBombType.MEDIUM, 32), DropBombType.MEDIUM.itemName()));
        bombHeavy = register(event, named(new ItemBomb(DropBombType.HEAVY, 16), DropBombType.HEAVY.itemName()));
        rocket = register(event, named(new ItemWithTooltip("tooltip.combat_drones.drone.blast",
                RocketType.LIGHT::getBlastPower), RocketType.LIGHT.itemName()));
        rocketHeavy = register(event, named(new ItemWithTooltip("tooltip.combat_drones.drone.blast",
                RocketType.HEAVY::getBlastPower), RocketType.HEAVY.itemName()).setMaxStackSize(16));
        rifleRounds = register(event, simpleItem("rifle_rounds"));
        airMissile = register(event, named(new ItemWithTooltip("tooltip.combat_drones.drone.blast",
                () -> AmmunitionConfig.airMissileBlastPower), "air_missile").setMaxStackSize(16));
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
        for (VehicleType type : VehicleTypes.all()) {
            register(event, named(new ItemVehicle(type.getId()), type.getId()));
        }
    }
    public static Item bombItem(DropBombType type) {
        switch (type) {
            case LIGHT:
                return bombLight;
            case HEAVY:
                return bombHeavy;
            default:
                return bombMedium;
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
