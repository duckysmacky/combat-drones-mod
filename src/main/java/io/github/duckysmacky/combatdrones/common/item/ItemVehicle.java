package io.github.duckysmacky.combatdrones.common.item;

import net.minecraft.util.SoundCategory;
import io.github.duckysmacky.combatdrones.common.registry.ModSounds;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityHandFlownDrone;
import io.github.duckysmacky.combatdrones.common.data.AerialBombType;
import io.github.duckysmacky.combatdrones.common.data.DropBombType;
import io.github.duckysmacky.combatdrones.common.data.DroneEquipment;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.data.FuelType;
import io.github.duckysmacky.combatdrones.common.data.VehicleTypes;
import io.github.duckysmacky.combatdrones.common.data.Loadout;
import io.github.duckysmacky.combatdrones.common.data.RocketType;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;

/** Placeable drone item; one instance per drone type, registered under the type ID. */
public class ItemVehicle extends Item {
    private final String typeId;

    public ItemVehicle(String typeId) {
        this.typeId = typeId;
        setMaxStackSize(4);
    }

    private static final String TAG_FUEL = "Fuel";
    private static final String TAG_AMMO = "Ammo";
    private static final String TAG_AMMO_SECONDARY = "Ammo2";
    private static final String TAG_AMMO_TERTIARY = "Ammo3";
    private static final String TAG_FLARES = "Flares";
    private static final String TAG_ROCKET_KIND = "RocketKind";
    private static final String TAG_BOMB_KIND = "BombKind";
    private static final String TAG_HEALTH = "Health";

    /** Share of max HP the vehicle had when it was picked up or taken off (1 = undamaged). */
    public static float getHealth(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag != null && tag.hasKey(TAG_HEALTH) ? Math.max(0, Math.min(1, tag.getFloat(TAG_HEALTH))) : 1;
    }

    /** Undamaged vehicles carry no tag, so they still stack with fresh ones. */
    public static ItemStack withHealth(ItemStack stack, float fraction) {
        if (fraction < 1) {
            NBTTagCompound tag = stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound();
            tag.setFloat(TAG_HEALTH, fraction);
            stack.setTagCompound(tag);
        }
        return stack;
    }

    /** Fuel stored in a ramp-launched unit's item (kept when it's taken off a ramp or lands). */
    public static double getFuel(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag != null ? Math.max(0, tag.getDouble(TAG_FUEL)) : 0;
    }

    public static ItemStack withFuel(ItemStack stack, double fuel) {
        if (fuel > 0) {
            NBTTagCompound tag = stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound();
            tag.setDouble(TAG_FUEL, fuel);
            stack.setTagCompound(tag);
        }
        return stack;
    }

    /** Rockets and rounds loaded in an armed plane's item (kept when it's taken off a ramp or lands). */
    public static Loadout getLoadout(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag != null ? readLoadout(tag) : new Loadout();
    }

    public static ItemStack withLoadout(ItemStack stack, Loadout loadout) {
        if (loadout.vehicleId != null || !loadout.isEmpty()) {
            NBTTagCompound tag = stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound();
            writeLoadout(tag, loadout);
            stack.setTagCompound(tag);
        }
        return stack;
    }

    /** The loadout under the shared keys an item, a ramp and a flying unit all save it with. */
    public static Loadout readLoadout(NBTTagCompound tag) {
        Loadout loadout = new Loadout();
        loadout.vehicleId = tag.hasUniqueId("VehicleId") ? tag.getUniqueId("VehicleId") : null;
        loadout.setAmmo(0, tag.getInteger(TAG_AMMO));
        loadout.setAmmo(1, tag.getInteger(TAG_AMMO_SECONDARY));
        loadout.setAmmo(2, tag.getInteger(TAG_AMMO_TERTIARY));
        loadout.setAmmo(Loadout.FLARES, tag.getInteger(TAG_FLARES));
        // Missing reads as 0: light rockets
        loadout.setRocketKind(RocketType.byIndex(tag.getInteger(TAG_ROCKET_KIND)));
        loadout.setBombKind(AerialBombType.byIndex(tag.getInteger(TAG_BOMB_KIND)));
        return loadout;
    }

    public static void writeLoadout(NBTTagCompound tag, Loadout loadout) {
        if (loadout.vehicleId != null) {
            tag.setUniqueId("VehicleId", loadout.vehicleId);
        }
        tag.setInteger(TAG_AMMO, loadout.getAmmo(0));
        tag.setInteger(TAG_AMMO_SECONDARY, loadout.getAmmo(1));
        tag.setInteger(TAG_AMMO_TERTIARY, loadout.getAmmo(2));
        tag.setInteger(TAG_FLARES, loadout.getAmmo(Loadout.FLARES));
        tag.setInteger(TAG_ROCKET_KIND, loadout.getRocketKind().ordinal());
        tag.setInteger(TAG_BOMB_KIND, loadout.getBombKind().ordinal());
    }

    /** Translation key naming the ammo {@code station} takes, by weapon (and rocket size for a pod). */
    public static String ammoKey(VehicleType type, int station, Loadout loadout) {
        VehicleType.WeaponType weapon = type.getWeapon(station);
        String key = weapon.name().toLowerCase(Locale.ROOT);
        return weapon == VehicleType.WeaponType.ROCKET_POD ? key + "." + loadout.getRocketKind().key()
                : weapon == VehicleType.WeaponType.BOMB_BAY ? key + "." + loadout.getBombKind().key() : key;
    }

    /** Looked up on use rather than cached, so server-synced type stats are always the ones applied. */
    public VehicleType getVehicleType() {
        return VehicleTypes.get(typeId);
    }

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
        VehicleType type = getVehicleType();
        if (type == null || type.getCategory() != VehicleType.Category.DRONE) {
            return EnumActionResult.PASS;
        }
        if (!world.isRemote) {
            BlockPos spawnPos = pos.offset(facing);
            ItemStack stack = player.getHeldItem(hand);
            EntityHandFlownDrone drone = new EntityHandFlownDrone(world, type, spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5, player.rotationYaw);
            drone.restoreFromItem(stack);
            if (!world.spawnEntity(drone)) {
                return EnumActionResult.FAIL;
            }
            world.playSound(null, spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5, ModSounds.DRONE_PLACE, SoundCategory.PLAYERS, 1.0F, 1.0F);
            if (!player.capabilities.isCreativeMode) {
                stack.shrink(1);
            }
        }
        return EnumActionResult.SUCCESS;
    }
}
