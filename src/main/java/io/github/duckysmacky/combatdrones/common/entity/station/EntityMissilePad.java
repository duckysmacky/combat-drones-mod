package io.github.duckysmacky.combatdrones.common.entity.station;

import io.github.duckysmacky.combatdrones.common.config.StationsConfig;

import io.github.duckysmacky.combatdrones.common.entity.base.LaunchStationEntity;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityCruiseMissile;
import io.github.duckysmacky.combatdrones.common.util.Feedback;
import net.minecraft.init.SoundEvents;
import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.registry.ModItems;
import io.github.duckysmacky.combatdrones.common.registry.ModSounds;
import io.github.duckysmacky.combatdrones.common.item.ItemVehicle;
import io.github.duckysmacky.combatdrones.common.item.ItemFuel;
import io.github.duckysmacky.combatdrones.common.item.ItemMissileTablet;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.data.FuelType;
import io.github.duckysmacky.combatdrones.common.data.VehicleTypes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.ItemHandlerHelper;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Missile Launch Pad: a flat steel stand holding one Cruise Missile upright. Owned by whoever placed it; only they
 * can load, fuel, link a Missile Control Tablet to it or take the missile back. The missile only becomes an
 * {@link EntityCruiseMissile} when the tablet launches it. Its entity UUID is what tablets link to and what the
 * {@link MissileStore} keys the missile in the air by. Destroying the pad drops only the missile it holds.
 */
public class EntityMissilePad extends LaunchStationEntity {
    /** Height of the pad's deck, where the missile stands (blocks above the entity origin). */
    public static final double DECK_HEIGHT = 0.375;

    public EntityMissilePad(World world) {
        super(world);
        setSize(1.8F, 0.4F);
    }

    public EntityMissilePad(World world, double x, double y, double z, float yaw, UUID owner) {
        this(world);
        setPositionAndRotation(x, y, z, yaw, 0);
        this.owner = owner;
    }

    @Nullable
    public VehicleType getMissileType() {
        return getHeldType();
    }

    /** Nothing solid above the deck, all the way up: the missile needs a clear column to climb. */
    public boolean hasOpenSky() {
        return world.canSeeSky(new BlockPos(posX, posY + DECK_HEIGHT, posZ).up());
    }

    @Override
    public boolean processInitialInteract(EntityPlayer player, EnumHand hand) {
        if (isDead) {
            return false;
        }
        ItemStack stack = player.getHeldItem(hand);
        Item item = stack.getItem();
        boolean handled = item instanceof ItemVehicle || item instanceof ItemFuel || item == ModItems.missileTablet
                || (stack.isEmpty() && player.isSneaking());
        if (!handled) {
            return false;
        }
        if (world.isRemote) {
            player.swingArm(hand);
            return true;
        }
        if (!isOwnedBy(player)) {
            refuse(player, "message.combat_drones.pad.not_owner");
        } else if (item instanceof ItemVehicle) {
            load(player, stack);
        } else if (item instanceof ItemFuel) {
            refuel(player, stack);
        } else if (item == ModItems.missileTablet) {
            ItemMissileTablet.link(stack, this);
            Feedback.done(this, ModSounds.DRONE_LINK, 0.8F);
            status(player, "message.combat_drones.pad.linked");
        } else if (isLoaded()) {
            takeContents().forEach(taken -> ItemHandlerHelper.giveItemToPlayer(player, taken));
            Feedback.done(this, ModSounds.UNIT_REMOVE, 0.7F);
        } else {
            pickUp(player, new ItemStack(ModItems.missilePad), 0.6F);
        }
        return true;
    }

    private void load(EntityPlayer player, ItemStack stack) {
        VehicleType type = ((ItemVehicle) stack.getItem()).getVehicleType();
        if (type == null || type.getCategory() != VehicleType.Category.MISSILE) {
            refuse(player, "message.combat_drones.pad.not_missile");
            return;
        }
        if (isLoaded()) {
            refuse(player, "message.combat_drones.pad.occupied");
            return;
        }
        setHeldTypeId(type.getId());
        setFuel(Math.min(ItemVehicle.getFuel(stack), type.getBatteryOrFuelCapacity()));
        if (!player.capabilities.isCreativeMode) {
            stack.shrink(1);
        }
        Feedback.done(this, ModSounds.PAD_LOAD, 1.0F);
        status(player, "message.combat_drones.pad.loaded");
    }

    /** One item of the unit's own fuel fills the tank completely. */
    private void refuel(EntityPlayer player, ItemStack stack) {
        VehicleType type = getMissileType();
        if (type == null) {
            refuse(player, "message.combat_drones.pad.empty");
            return;
        }
        FuelType needed = FuelType.forUnit(type);
        if (((ItemFuel) stack.getItem()).getFuelType() != needed) {
            refuse(player, "message.combat_drones.ramp.wrong_fuel",
                    new TextComponentTranslation("item." + CombatDrones.MOD_ID + "." + needed.itemName() + ".name"));
            return;
        }
        if (getFuelFraction() >= 1) {
            refuse(player, "message.combat_drones.ramp.full");
            return;
        }
        setFuel(type.getBatteryOrFuelCapacity());
        if (!player.capabilities.isCreativeMode) {
            stack.shrink(1);
        }
        Feedback.done(this, SoundEvents.ITEM_BUCKET_EMPTY, 0.75F);
        status(player, "message.combat_drones.ramp.refuelled");
    }

    /** Takes the missile off as its item (fuel kept on the item), emptying the pad. */
    @Override
    protected List<ItemStack> takeContents() {
        VehicleType type = getMissileType();
        if (type == null) {
            return Collections.emptyList();
        }
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(CombatDrones.MOD_ID, type.getId()));
        ItemStack stack = item == null ? ItemStack.EMPTY : ItemVehicle.withFuel(new ItemStack(item), fuel);
        clearMissile();
        return Collections.singletonList(stack);
    }

    /** Server: lights the missile up on the deck. The caller has checked owner, fuel, sky and the missile store. */
    public EntityCruiseMissile launch() {
        VehicleType type = getMissileType();
        EntityCruiseMissile missile = new EntityCruiseMissile(world, type, owner, getUniqueID(), fuel, posX, posY + DECK_HEIGHT, posZ, rotationYaw);
        world.spawnEntity(missile);
        clearMissile();
        return missile;
    }

    private void clearMissile() {
        clearHeldUnit();
    }

    @Override
    public double maxHealth() {
        return StationsConfig.missilePadHealth;
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound compound) {
        super.writeEntityToNBT(compound);
        compound.setString("Missile", getHeldTypeId());
        compound.setDouble("Fuel", fuel);
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound compound) {
        super.readEntityFromNBT(compound);
        setHeldTypeId(compound.getString("Missile"));
        owner = compound.hasUniqueId("Owner") ? compound.getUniqueId("Owner") : null;
        setFuel(compound.getDouble("Fuel"));
    }
}
