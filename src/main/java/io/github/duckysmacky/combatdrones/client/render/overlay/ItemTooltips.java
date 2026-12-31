package io.github.duckysmacky.combatdrones.client.render.overlay;

import io.github.duckysmacky.combatdrones.common.config.ItemsConfig;
import io.github.duckysmacky.combatdrones.common.config.StationsConfig;
import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.data.BatteryPack;
import io.github.duckysmacky.combatdrones.common.data.CargoCrate;
import io.github.duckysmacky.combatdrones.common.data.DropBombType;
import io.github.duckysmacky.combatdrones.common.data.DroneEquipment;
import io.github.duckysmacky.combatdrones.common.data.FuelType;
import io.github.duckysmacky.combatdrones.common.data.Loadout;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.data.VehicleTypes;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityEmpStation;
import io.github.duckysmacky.combatdrones.common.entity.station.EntityLaunchRamp;
import io.github.duckysmacky.combatdrones.common.item.ItemBattery;
import io.github.duckysmacky.combatdrones.common.item.ItemBomb;
import io.github.duckysmacky.combatdrones.common.item.ItemCargoCrate;
import io.github.duckysmacky.combatdrones.common.item.ItemCharged;
import io.github.duckysmacky.combatdrones.common.item.ItemEmpStation;
import io.github.duckysmacky.combatdrones.common.item.ItemGoggles;
import io.github.duckysmacky.combatdrones.common.item.ItemGrenade;
import io.github.duckysmacky.combatdrones.common.item.ItemLaunchRamp;
import io.github.duckysmacky.combatdrones.common.item.ItemLauncher;
import io.github.duckysmacky.combatdrones.common.item.ItemMissileTablet;
import io.github.duckysmacky.combatdrones.common.item.ItemPilotDetector;
import io.github.duckysmacky.combatdrones.common.item.ItemRemoteController;
import io.github.duckysmacky.combatdrones.common.item.ItemRepairTool;
import io.github.duckysmacky.combatdrones.common.item.ItemRocketArtillery;
import io.github.duckysmacky.combatdrones.common.item.ItemSamLauncher;
import io.github.duckysmacky.combatdrones.common.item.ItemVehicle;
import io.github.duckysmacky.combatdrones.common.item.ItemWithTooltip;
import io.github.duckysmacky.combatdrones.common.rules.Recharge;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.stream.Collectors;

/** Client-side item tooltips, keeping all {@code client.*} tooltip code out of {@code common.item}. */
@Mod.EventBusSubscriber(modid = CombatDrones.MOD_ID, value = Side.CLIENT)
public final class ItemTooltips {
    private static final int LISTED_CRATE_ITEMS = 5;

    private ItemTooltips() {
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        Item item = stack.getItem();
        if (item.getRegistryName() == null || !CombatDrones.MOD_ID.equals(item.getRegistryName().getNamespace())) {
            return;
        }
        World world = event.getEntityPlayer() == null ? null : event.getEntityPlayer().world;
        List<String> tooltip = event.getToolTip();
        if (item instanceof ItemVehicle) {
            vehicle(stack, (ItemVehicle) item, tooltip);
        } else if (item instanceof ItemBattery) {
            battery(stack, (ItemBattery) item, tooltip);
        } else if (item instanceof ItemBomb) {
            bomb((ItemBomb) item, tooltip);
        } else if (item instanceof ItemCargoCrate) {
            cargoCrate(stack, item, tooltip);
        } else if (item instanceof ItemEmpStation) {
            empStation(stack, item, tooltip);
        } else if (item instanceof ItemGoggles) {
            Tooltips.addSummary(item.getTranslationKey(), tooltip);
            Tooltips.addDetails(item.getTranslationKey(), tooltip);
        } else if (item instanceof ItemLaunchRamp) {
            launchRamp(stack, (ItemLaunchRamp) item, tooltip);
        } else if (item instanceof ItemLauncher) {
            launcher(stack, (ItemLauncher) item, tooltip);
        } else if (item instanceof ItemMissileTablet) {
            missileTablet(stack, item, tooltip);
        } else if (item instanceof ItemRemoteController) {
            remote(stack, item, tooltip);
        } else if (item instanceof ItemRepairTool) {
            repairTool(item, tooltip);
        } else if (item instanceof ItemRocketArtillery) {
            rocketArtillery(stack, item, tooltip);
        } else if (item instanceof ItemSamLauncher) {
            samLauncher(stack, item, tooltip);
        } else if (item instanceof ItemCharged) {
            charged(stack, (ItemCharged) item, world, tooltip);
        } else if (item instanceof ItemWithTooltip) {
            withTooltip(stack, (ItemWithTooltip) item, tooltip);
        }
    }

    private static void battery(ItemStack stack, ItemBattery item, List<String> tooltip) {
        BatteryPack pack = item.getPack();
        Tooltips.addSummary(item.getTranslationKey(), tooltip);
        Tooltips.addPercent(tooltip, "tooltip.combat_drones.battery.charge", ItemBattery.getCharge(stack));
        if (Tooltips.showDetails(tooltip)) {
            Tooltips.addStat(tooltip, "tooltip.combat_drones.battery.capacity", Tooltips.percent(Math.round(pack.getCapacityMultiplier() * 100)));
            Tooltips.addStat(tooltip, "tooltip.combat_drones.battery.performance", Tooltips.percent(Math.round(pack.getPerformanceMultiplier() * 100)));
        }
    }

    private static void bomb(ItemBomb item, List<String> tooltip) {
        DropBombType type = item.getBombType();
        Tooltips.addSummary(item.getTranslationKey(), tooltip);
        if (!Tooltips.showDetails(tooltip)) {
            return;
        }
        Tooltips.addStat(tooltip, "tooltip.combat_drones.drone.blast", Tooltips.formatNumber(type.getBlastPower()));
        Tooltips.addStat(tooltip, "tooltip.combat_drones.bay_space", type.getBayUnits());
        Tooltips.addStat(tooltip, "tooltip.combat_drones.bomb.speed_change", Tooltips.percent(-Math.round(type.getWeight() * 100)));
        Tooltips.addDetails("tooltip.combat_drones.bomb", tooltip);
    }

    private static void cargoCrate(ItemStack stack, Item item, List<String> tooltip) {
        Tooltips.addSummary(item.getTranslationKey(), tooltip);
        Tooltips.addDamage(ItemVehicle.getHealth(stack), tooltip);
        CargoCrate crate = CargoCrate.fromStack(stack);
        Tooltips.addState(tooltip, "tooltip.combat_drones.cargo_crate.slots",
                I18n.format("tooltip.combat_drones.value.count", crate.getUsedSlots(), CargoCrate.SLOTS), crate.getUsedSlots() > 0);
        int listed = 0;
        for (ItemStack entry : crate.getItems()) {
            if (!entry.isEmpty() && listed < LISTED_CRATE_ITEMS) {
                tooltip.add(TextFormatting.GRAY + I18n.format("tooltip.combat_drones.cargo_crate.item", entry.getDisplayName(), entry.getCount()));
                listed++;
            }
        }
        if (crate.getUsedSlots() > listed) {
            tooltip.add(TextFormatting.DARK_GRAY + I18n.format("container.shulkerBox.more", crate.getUsedSlots() - listed));
        }
        Tooltips.addDetails(item.getTranslationKey(), tooltip);
    }

    private static void charged(ItemStack stack, ItemCharged item, @Nullable World world, List<String> tooltip) {
        Tooltips.addSummary(item.getTranslationKey(), tooltip);
        NBTTagCompound tag = stack.getTagCompound();
        int maxCharges = item.getMaxCharges();
        int reloadTicks = item.getReloadTicks();
        if (world != null && tag != null && tag.hasKey(ItemCharged.TAG_CHARGES)) {
            long now = world.getTotalWorldTime();
            int stored = tag.getInteger(ItemCharged.TAG_CHARGES);
            long since = tag.getLong(ItemCharged.TAG_SINCE);
            int ready = Recharge.available(stored, since, now, maxCharges, reloadTicks);
            long wait = Recharge.ticksToNext(stored, since, now, maxCharges, reloadTicks);
            Tooltips.addCount(tooltip, "tooltip.combat_drones.gadget.charges", ready, maxCharges);
            if (wait > 0) {
                Tooltips.addState(tooltip, "tooltip.combat_drones.gadget.next",
                        I18n.format("tooltip.combat_drones.value.seconds", (wait + 19) / 20), true);
            }
        } else {
            Tooltips.addCount(tooltip, "tooltip.combat_drones.gadget.charges", maxCharges, maxCharges);
        }
        if (item instanceof ItemPilotDetector) {
            if (Tooltips.showDetails(tooltip)) {
                Tooltips.addStat(tooltip, "tooltip.combat_drones.detector.range",
                        I18n.format("tooltip.combat_drones.value.blocks", Tooltips.formatNumber(ItemsConfig.detectorRange)));
                expandedWithTooltip(item, tooltip);
            }
        } else {
            expandedWithTooltip(item, tooltip);
        }
    }

    private static void empStation(ItemStack stack, Item item, List<String> tooltip) {
        Tooltips.addSummary(item.getTranslationKey(), tooltip);
        Tooltips.addHealth(ItemVehicle.getHealth(stack), tooltip);
        Tooltips.addPercent(tooltip, "tooltip.combat_drones.emp_station.charge", ItemEmpStation.getCharge(stack) / EntityEmpStation.MAX_CHARGE);
        Tooltips.addDetails(item.getTranslationKey(), tooltip);
    }

    private static void launchRamp(ItemStack stack, ItemLaunchRamp item, List<String> tooltip) {
        EntityLaunchRamp.Kind kind = item.getKind();
        Tooltips.addSummary(item.getTranslationKey(), tooltip);
        Tooltips.addHealth(ItemVehicle.getHealth(stack), tooltip);
        if (!Tooltips.showDetails(tooltip)) {
            return;
        }
        double health = kind.isRunway() ? StationsConfig.runwayHealth : StationsConfig.launchRampHealth;
        Tooltips.addStat(tooltip, "tooltip.combat_drones.drone.health", Tooltips.formatNumber(health));
        Tooltips.addStat(tooltip, "tooltip.combat_drones.ramp.size", I18n.format("tooltip.combat_drones.value.footprint", kind.getWidthBlocks(), kind.getLengthBlocks()));
        String supported = VehicleTypes.all().stream()
                .filter(type -> type.getCategory().isRampLaunched() && kind.accepts(type))
                .map(type -> I18n.format("item.combat_drones." + type.getId() + ".name"))
                .collect(Collectors.joining(", "));
        Tooltips.addStat(tooltip, "tooltip.combat_drones.ramp.supports", supported);
    }

    private static void launcher(ItemStack stack, ItemLauncher item, List<String> tooltip) {
        Tooltips.addSummary(item.getTranslationKey(), tooltip);
        boolean loaded = ItemLauncher.isLoaded(stack);
        Tooltips.addState(tooltip, "tooltip.combat_drones.launcher.ammo",
                I18n.format(loaded ? "tooltip.combat_drones.launcher.loaded" : "tooltip.combat_drones.value.empty"), loaded);
        Tooltips.addDetails(item.getTranslationKey(), tooltip);
    }

    private static void missileTablet(ItemStack stack, Item item, List<String> tooltip) {
        Tooltips.addSummary(item.getTranslationKey(), tooltip);
        NBTTagCompound tag = stack.getTagCompound();
        if (ItemMissileTablet.getLinkedPad(stack) != null && tag != null) {
            Tooltips.addState(tooltip, "tooltip.combat_drones.link",
                    I18n.format("item.combat_drones.missile_control_tablet.linked",
                            tag.getInteger(ItemMissileTablet.TAG_X), tag.getInteger(ItemMissileTablet.TAG_Y), tag.getInteger(ItemMissileTablet.TAG_Z)), true);
        } else {
            Tooltips.addState(tooltip, "tooltip.combat_drones.link", I18n.format("tooltip.combat_drones.value.none"), false);
        }
        Tooltips.addDetails(item.getTranslationKey(), tooltip);
    }

    private static void remote(ItemStack stack, Item item, List<String> tooltip) {
        Tooltips.addSummary(item.getTranslationKey(), tooltip);
        if (ItemRemoteController.advanced(stack)) {
            for (int slot = 1; slot <= ItemRemoteController.SLOTS; slot++) {
                NBTTagCompound link = ItemRemoteController.slotTag(stack, slot);
                if (link != null) {
                    String label = (slot == ItemRemoteController.selected(stack) ? "> " : "") + slot;
                    Tooltips.addStat(tooltip, "tooltip.combat_drones.remote.slot", I18n.format(link.getString(ItemRemoteController.TAG_NAME)), label);
                }
            }
            Tooltips.addDetails(item.getTranslationKey(), tooltip);
            return;
        }
        NBTTagCompound tag = stack.getTagCompound();
        boolean linked = ItemRemoteController.getLink(stack) != null && tag != null;
        Tooltips.addState(tooltip, "tooltip.combat_drones.link",
                linked ? I18n.format(tag.getString(ItemRemoteController.TAG_NAME)) : I18n.format("tooltip.combat_drones.value.none"), linked);
        Tooltips.addDetails(item.getTranslationKey(), tooltip);
    }

    private static void repairTool(Item item, List<String> tooltip) {
        Tooltips.addSummary(item.getTranslationKey(), tooltip);
        if (Tooltips.showDetails(tooltip)) {
            Tooltips.addStat(tooltip, "tooltip.combat_drones.repair.overheat",
                    I18n.format("tooltip.combat_drones.value.seconds", Math.round(ItemsConfig.repairHeatSeconds)));
            Tooltips.addStat(tooltip, "tooltip.combat_drones.repair.durability",
                    I18n.format("tooltip.combat_drones.value.seconds", Math.round(ItemsConfig.repairDurabilitySeconds)));
        }
    }

    private static void rocketArtillery(ItemStack stack, Item item, List<String> tooltip) {
        Tooltips.addSummary(item.getTranslationKey(), tooltip);
        Tooltips.addHealth(ItemVehicle.getHealth(stack), tooltip);
        Tooltips.addCount(tooltip, "tooltip.combat_drones.rocket_artillery.rockets", ItemRocketArtillery.getRockets(stack), StationsConfig.artilleryTubes);
        Tooltips.addDetails(item.getTranslationKey(), tooltip);
    }

    private static void samLauncher(ItemStack stack, Item item, List<String> tooltip) {
        Tooltips.addSummary(item.getTranslationKey(), tooltip);
        Tooltips.addHealth(ItemVehicle.getHealth(stack), tooltip);
        Tooltips.addCount(tooltip, "tooltip.combat_drones.sam_launcher.missiles", ItemSamLauncher.getMissiles(stack), StationsConfig.samCapacity);
        Tooltips.addDetails(item.getTranslationKey(), tooltip);
    }

    private static void withTooltip(ItemStack stack, ItemWithTooltip item, List<String> tooltip) {
        Tooltips.addSummary(item.getTranslationKey(), tooltip);
        Tooltips.addDamage(ItemVehicle.getHealth(stack), tooltip);
        if (item instanceof ItemGrenade) {
            if (!Tooltips.showDetails(tooltip)) {
                return;
            }
            List<VehicleType> carriers = VehicleTypes.all().stream()
                    .filter(type -> type.getPayload() == VehicleType.PayloadKind.GRENADE && type.getPayloadCapacity() > 0)
                    .collect(Collectors.toList());
            if (!carriers.isEmpty()) {
                double firstBonus = carriers.get(0).getGrenadeBlastBonus();
                if (carriers.stream().allMatch(type -> type.getGrenadeBlastBonus() == firstBonus)) {
                    Tooltips.addStat(tooltip, "tooltip.combat_drones.grenade.blast", Tooltips.formatNumber(firstBonus));
                } else {
                    for (VehicleType type : carriers) {
                        Tooltips.addStat(tooltip, "tooltip.combat_drones.grenade.blast_for",
                                Tooltips.formatNumber(type.getGrenadeBlastBonus()),
                                I18n.format("item.combat_drones." + type.getId() + ".name"));
                    }
                }
            }
            expandedWithTooltip(item, tooltip);
        } else {
            expandedWithTooltip(item, tooltip);
        }
    }

    private static void expandedWithTooltip(ItemWithTooltip item, List<String> tooltip) {
        DoubleSupplier stat = item.getTooltipStat();
        if (stat != null) {
            if (!Tooltips.showDetails(tooltip)) {
                return;
            }
            Tooltips.addStat(tooltip, item.getTooltipStatKey(), Tooltips.formatNumber(stat.getAsDouble()));
        }
        Tooltips.addDetails(item.getTranslationKey(), tooltip);
    }

    private static void vehicle(ItemStack stack, ItemVehicle item, List<String> tooltip) {
        VehicleType type = item.getVehicleType();
        if (type == null) {
            return;
        }
        boolean handFlown = type.getCategory() == VehicleType.Category.DRONE;
        boolean missile = type.getCategory() == VehicleType.Category.MISSILE;
        tooltip.add(TextFormatting.GRAY + I18n.format(handFlown ? "tooltip.combat_drones.drone.hand_flown"
                : missile ? "tooltip.combat_drones.drone.vertical_strike" : "tooltip.combat_drones.drone.ramp_launched"));
        Tooltips.addHealth(ItemVehicle.getHealth(stack), tooltip);
        if (handFlown) {
            DroneEquipment equipment = DroneEquipment.read(stack.getSubCompound(DroneEquipment.ITEM_TAG), type);
            if (equipment.battery == null) {
                Tooltips.addState(tooltip, "tooltip.combat_drones.drone.battery_label", I18n.format("tooltip.combat_drones.value.none"), false);
            } else {
                Tooltips.addPercent(tooltip, "tooltip.combat_drones.drone.battery", equipment.chargeFraction(type),
                        I18n.format("tooltip.combat_drones.drone.battery." + equipment.battery.key()));
            }
            if (type.getPayloadCapacity() > 0 && type.getPayload() != null) {
                if (equipment.payloadCount == 0) {
                    Tooltips.addState(tooltip, "tooltip.combat_drones.drone.payload", I18n.format("tooltip.combat_drones.value.empty"), false);
                } else {
                    String payload = type.getPayload() == VehicleType.PayloadKind.GRENADE ? "frag_grenade" : equipment.bomb.itemName();
                    Tooltips.addState(tooltip, "tooltip.combat_drones.drone.payload",
                            I18n.format("tooltip.combat_drones.value.payload", equipment.payloadCount,
                                    I18n.format("item.combat_drones." + payload + ".name")), true);
                }
            }
        } else {
            double fuel = ItemVehicle.getFuel(stack);
            Tooltips.addPercent(tooltip, "tooltip.combat_drones.drone.fuel", fuel / type.getBatteryOrFuelCapacity(),
                    I18n.format("item.combat_drones." + FuelType.forUnit(type).itemName() + ".name"));
            Loadout loadout = ItemVehicle.getLoadout(stack).clampTo(type);
            for (int station = 0; station < Loadout.STATIONS; station++) {
                VehicleType.WeaponType weapon = type.getWeapon(station);
                if (weapon != VehicleType.WeaponType.NONE && weapon != VehicleType.WeaponType.CARGO_BAY) {
                    Tooltips.addCount(tooltip, "tooltip.combat_drones.drone.ammo." + ItemVehicle.ammoKey(type, station, loadout),
                            loadout.getAmmo(station), loadout.capacity(type, station));
                }
            }
        }
        if (!Tooltips.showDetails(tooltip)) {
            return;
        }
        Tooltips.addStat(tooltip, "tooltip.combat_drones.drone.speed", I18n.format("tooltip.combat_drones.value.speed", Math.round(type.getMaxSpeed() * 72)));
        Tooltips.addStat(tooltip, "tooltip.combat_drones.drone.health", Tooltips.formatNumber(type.getMaxHP()));
        if (type.getBlastPower() > 0) {
            Tooltips.addStat(tooltip, "tooltip.combat_drones.drone.blast", Tooltips.formatNumber(type.getBlastPower()));
        }
        if (type.getCrateCapacity() > 0) {
            Tooltips.addStat(tooltip, "tooltip.combat_drones.drone.cargo_bay", type.getCrateCapacity());
        }
        if (missile) {
            long seconds = Math.round(type.getBatteryOrFuelCapacity() / Math.max(1e-6, type.getDrainRatePerTick()) / 20);
            Tooltips.addStat(tooltip, "tooltip.combat_drones.drone.standby", I18n.format("tooltip.combat_drones.value.seconds", seconds));
        }
        if (handFlown) {
            Tooltips.addStat(tooltip, type.isFiberOptic() ? "tooltip.combat_drones.drone.fiber_length" : "tooltip.combat_drones.drone.range",
                    I18n.format("tooltip.combat_drones.value.blocks", Math.round(type.isFiberOptic() ? type.getFiberLength() : type.getSignalRange())));
            int capacity = type.getPayloadCapacity();
            if (capacity > 0 && type.getPayload() == VehicleType.PayloadKind.BOMB) {
                Tooltips.addStat(tooltip, "tooltip.combat_drones.drone.bomb_bay", I18n.format("tooltip.combat_drones.value.bomb_bay",
                        DropBombType.LIGHT.capacityIn(capacity), DropBombType.MEDIUM.capacityIn(capacity), DropBombType.HEAVY.capacityIn(capacity)));
            } else if (capacity > 0 && type.getPayload() == VehicleType.PayloadKind.GRENADE) {
                Tooltips.addStat(tooltip, "tooltip.combat_drones.drone.grenade_slots", capacity);
            }
        }
        Tooltips.addDetails(item.getTranslationKey(), tooltip);
        if (type.isImpactDetonates()) {
            tooltip.add(TextFormatting.GRAY + I18n.format("tooltip.combat_drones.drone.kamikaze"));
        }
        if (handFlown) {
            tooltip.add(TextFormatting.GRAY + I18n.format("tooltip.combat_drones.drone.fpv_required"));
        }
    }
}
