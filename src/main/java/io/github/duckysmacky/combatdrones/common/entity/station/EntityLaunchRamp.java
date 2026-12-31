package io.github.duckysmacky.combatdrones.common.entity.station;

import io.github.duckysmacky.combatdrones.common.config.AmmunitionConfig;
import io.github.duckysmacky.combatdrones.common.config.GeneralConfig;
import io.github.duckysmacky.combatdrones.common.config.StationsConfig;

import io.github.duckysmacky.combatdrones.common.entity.base.EmpTarget;
import io.github.duckysmacky.combatdrones.common.entity.base.LaunchStationEntity;
import io.github.duckysmacky.combatdrones.common.entity.vehicle.EntityAircraft;
import io.github.duckysmacky.combatdrones.common.util.AmmoLoading;
import io.github.duckysmacky.combatdrones.common.util.Feedback;
import io.github.duckysmacky.combatdrones.common.world.ChunkAnchor;
import io.github.duckysmacky.combatdrones.server.system.Emp;
import net.minecraft.init.SoundEvents;
import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.registry.ModItems;
import io.github.duckysmacky.combatdrones.common.registry.ModSounds;
import io.github.duckysmacky.combatdrones.common.inventory.CargoHolder;
import io.github.duckysmacky.combatdrones.common.inventory.ContainerCargo;
import io.github.duckysmacky.combatdrones.common.item.ItemVehicle;
import io.github.duckysmacky.combatdrones.common.item.ItemRemoteController;
import io.github.duckysmacky.combatdrones.common.item.ItemFuel;
import io.github.duckysmacky.combatdrones.common.network.toclient.EffectPacket;
import io.github.duckysmacky.combatdrones.server.system.PlannerServer;
import io.github.duckysmacky.combatdrones.server.system.RemoteSessions;
import io.github.duckysmacky.combatdrones.common.network.RouteCodec;
import io.github.duckysmacky.combatdrones.common.physics.Route;
import io.github.duckysmacky.combatdrones.common.data.CargoCrate;
import io.github.duckysmacky.combatdrones.common.data.VehicleType;
import io.github.duckysmacky.combatdrones.common.data.FuelType;
import io.github.duckysmacky.combatdrones.common.data.VehicleTypes;
import io.github.duckysmacky.combatdrones.common.data.Loadout;
import io.github.duckysmacky.combatdrones.common.data.AerialBombType;
import io.github.duckysmacky.combatdrones.common.data.RocketType;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.ItemHandlerHelper;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Launch Ramp: a rail placed facing exactly where its placer looks, so loitering munitions can be aimed at any
 * heading. Planes and the recon UAV use runways instead ({@link EntityRunway}), which share all of this.
 * Holds at most one ramp-launched unit (type, owner, fuel) plus the route planned for it; the unit only becomes an
 * {@link EntityAircraft} when it launches. Destroying the ramp drops only the unit it holds.
 * Once its owner links it with a Mission Planner, the unit shows in their planner from anywhere and the ramp keeps
 * its own chunk loaded until the unit leaves, so it can be launched remotely.
 */
public class EntityLaunchRamp extends LaunchStationEntity implements ChunkAnchor.Holder, CargoHolder, EmpTarget {
    /** Which ramp it is. The rail geometry scales with the length (the 4-block original is scale 1). */
    public enum Kind {
        MUNITION("launch_ramp", 3, 1, 1.6F, 1.7F),
        LIGHT_RUNWAY("light_runway", 6, 2, 2.0F, 1.0F),
        HEAVY_RUNWAY("heavy_runway", 10, 3, 3.0F, 1.0F);

        private final String name;
        private final int lengthBlocks;
        private final int widthBlocks;
        /** Runways: their width across the strip (their hitbox is a rectangle, see EntityRunway). */
        private final float hitboxWidth;
        /** Tall enough to take in the unit sitting on it, so clicking the unit reaches its ramp or runway. */
        private final float hitboxHeight;

        Kind(String name, int lengthBlocks, int widthBlocks, float hitboxWidth, float hitboxHeight) {
            this.name = name;
            this.lengthBlocks = lengthBlocks;
            this.widthBlocks = widthBlocks;
            this.hitboxWidth = hitboxWidth;
            this.hitboxHeight = hitboxHeight;
        }

        public boolean isRunway() {
            return this != MUNITION;
        }

        public int getLengthBlocks() {
            return lengthBlocks;
        }

        public int getWidthBlocks() {
            return widthBlocks;
        }

        public float getHitboxHeight() {
            return hitboxHeight;
        }

        /** Item registry name, also its geo model. */
        public String getName() {
            return name;
        }

        /** Rail length relative to the 4-block design all the rail measurements were made on. */
        public float railScale() {
            return lengthBlocks / 4.0F;
        }

        /** Munitions go on the Munition Ramp; everything else (planes, recon UAV) on a runway, the big planes a heavy one. */
        public static Kind forUnit(VehicleType type) {
            return type.getCategory() == VehicleType.Category.MUNITION ? MUNITION : type.isHeavyRunway() ? HEAVY_RUNWAY : LIGHT_RUNWAY;
        }

        /** Takes this unit: its own kind, and the Heavy Runway also takes what fits the light one. */
        public boolean accepts(VehicleType type) {
            Kind needed = forUnit(type);
            return needed == this || (this == HEAVY_RUNWAY && needed == LIGHT_RUNWAY);
        }

        static Kind byIndex(int index) {
            Kind[] kinds = values();
            return index >= 0 && index < kinds.length ? kinds[index] : MUNITION;
        }
    }

    /** How far along the rail (blocks, from the ramp's centre) a launching unit appears, on the 4-block design. */
    private static final double RAIL_END = 2.0;
    /** Launch height above the ramp's base: the rail's front end plus clearance, on the 4-block design (scaled part). */
    private static final double LAUNCH_HEIGHT = 1.0;
    private static final double LAUNCH_CLEARANCE = 0.3;

    private static final DataParameter<Integer> KIND = EntityDataManager.createKey(EntityLaunchRamp.class, DataSerializers.VARINT);
    /** The loaded unit's share of max HP; synced so clients know when the Repair Tool is working on it. */
    private static final DataParameter<Float> UNIT_HEALTH = EntityDataManager.createKey(EntityLaunchRamp.class, DataSerializers.FLOAT);
    /** Knocked out by an EMP field: nothing launches from it until it wears off. */
    private static final DataParameter<Boolean> EMP_DISABLED = EntityDataManager.createKey(EntityLaunchRamp.class, DataSerializers.BOOLEAN);

    private EntityAircraft parked;
    private Loadout loadout = new Loadout();
    private Route route = Route.empty(Route.TerminalAction.LOITER);
    /** Station link to the owner's Mission Planner, independent of the installed vehicle. */
    protected boolean linked;
    private final ChunkAnchor anchor = new ChunkAnchor(this);
    /** Ticks left EMP-disabled. */
    private int empTicks;

    public EntityLaunchRamp(World world) {
        super(world);
        setSize(Kind.MUNITION.hitboxWidth, Kind.MUNITION.hitboxHeight);
    }

    public EntityLaunchRamp(World world, Kind kind, double x, double y, double z, float yaw) {
        this(world);
        dataManager.set(KIND, kind.ordinal());
        setPositionAndRotation(x, y, z, yaw, 0);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(KIND, 0);
        dataManager.register(UNIT_HEALTH, 1.0F);
        dataManager.register(EMP_DISABLED, false);
    }

    public Kind getKind() {
        return Kind.byIndex(dataManager.get(KIND));
    }

    /** Takes the kind's hitbox once the kind is known (spawn data on clients, NBT on load); re-centred like setSize needs. */
    @Override
    public void notifyDataManagerChange(DataParameter<?> key) {
        super.notifyDataManagerChange(key);
        if (KIND.equals(key)) {
            setSize(getKind().hitboxWidth, getKind().hitboxHeight);
            setPosition(posX, posY, posZ);
        }
    }

    @Override
    public void onUpdate() {
        // Static: no gravity or motion; only vanilla bookkeeping (prev positions etc.)
        super.onUpdate();
        if (world.isRemote) {
            if (isEmpDisabled() && rand.nextInt(3) == 0) {
                Emp.crackle(this);
            }
            return;
        }
        if (empTicks > 0 && --empTicks == 0) {
            dataManager.set(EMP_DISABLED, false);
        }
        if (ticksExisted % 20 == 0) {
            if (isLinked()) {
                anchor.hold(posX, posZ);
            } else {
                anchor.release();
            }
        }
    }

    /** Server: after a restart Forge hands back the ticket this ramp held (see CombatDrones' loading callback). */
    @Override
    public void adoptChunkTicket(ForgeChunkManager.Ticket ticket) {
        anchor.adopt(ticket);
    }

    @Override
    public void setDead() {
        super.setDead();
        if (!world.isRemote) {
            anchor.release();
        }
    }

    @Nullable
    public VehicleType getUnitType() {
        return getHeldType();
    }

    /** Linked to its owner's Mission Planner: from placement on, whether or not a unit is aboard. */
    public boolean isLinked() {
        return linked;
    }

    /** Server, on placement: it belongs to {@code player} and is linked to their Mission Planner straight away. */
    public void placedBy(EntityPlayer player) {
        owner = player.getUniqueID();
        linked = true;
    }

    /** Server: links the ramp to {@code player}'s Mission Planner. Returns false (with a message) if they can't. */
    public boolean link(EntityPlayer player) {
        if (!isOwnedBy(player)) {
            refuse(player, "message.combat_drones.ramp.not_owner");
            return false;
        }
        if (!linked) {
            linked = true;
            anchor.hold(posX, posZ);
            world.playSound(null, posX, posY, posZ, ModSounds.DRONE_LINK, SoundCategory.BLOCKS, 1.0F, 1.0F);
            status(player, getKind().isRunway() ? "message.combat_drones.runway.linked" : "message.combat_drones.ramp.linked");
        }
        return true;
    }

    public Loadout getLoadout() {
        return loadout;
    }

    public Route getRoute() {
        return route;
    }

    public void setRoute(Route route) {
        this.route = route;
    }

    @Override
    public boolean processInitialInteract(EntityPlayer player, EnumHand hand) {
        if (isDead) {
            return false;
        }
        ItemStack stack = player.getHeldItem(hand);
        if (hand == EnumHand.MAIN_HAND && stack.isEmpty() && ItemRemoteController.advanced(player.getHeldItemOffhand())) {
            return false; // Let the offhand link or unlink before empty-hand pickup or cargo access.
        }
        boolean opensCargo = hand == EnumHand.MAIN_HAND && getCrateCapacity() > 0 && stack.getItem() != ModItems.repairTool;
        if (world.isRemote) {
            boolean handled = opensCargo || stack.getItem() instanceof ItemVehicle || stack.getItem() instanceof ItemFuel || ammoWeapon(stack) != null
                    || stack.getItem() instanceof ItemRemoteController || stack.getItem() == ModItems.missionPlanner || (stack.isEmpty() && player.isSneaking());
            if (handled) {
                player.swingArm(hand);
            }
            return handled;
        }
        if (stack.getItem() instanceof ItemVehicle) {
            install(player, stack);
        } else if (stack.getItem() instanceof ItemFuel) {
            refuel(player, stack);
        } else if (ammoWeapon(stack) != null) {
            loadAmmo(player, stack);
        } else if (stack.getItem() instanceof ItemRemoteController) {
            if (!isOwnedBy(player)) {
                refuse(player, "message.combat_drones.ramp.not_owner");
            } else if (!isLoaded()) {
                refuse(player, "message.combat_drones.ramp.empty");
            } else {
                String name = "item.combat_drones." + getHeldTypeId() + ".name";
                ItemRemoteController.interact(player, stack, this, loadout.ensureVehicleId(), name, true);
            }
        } else if (stack.getItem() == ModItems.missionPlanner) {
            PlannerServer.linkAndOpen(player, this);
        } else if (stack.isEmpty() && player.isSneaking()) {
            if (!isOwnedBy(player)) {
                refuse(player, "message.combat_drones.ramp.not_owner");
            } else if (isLoaded()) {
                takeContents().forEach(item -> ItemHandlerHelper.giveItemToPlayer(player, item));
                Feedback.done(this, ModSounds.UNIT_REMOVE, 1.0F);
            } else {
                pickUp(player, new ItemStack(ModItems.rampItem(getKind())), 0.75F);
            }
        } else if (opensCargo) {
            Feedback.done(this, SoundEvents.BLOCK_CHEST_OPEN, 0.9F);
            ContainerCargo.open(player, this);
        } else {
            return false;
        }
        return true;
    }

    private void install(EntityPlayer player, ItemStack stack) {
        VehicleType type = ((ItemVehicle) stack.getItem()).getVehicleType();
        if (type == null || !type.getCategory().isRampLaunched()) {
            refuse(player, "message.combat_drones.ramp.not_ramp_unit");
            return;
        }
        if (!getKind().accepts(type)) {
            Kind needed = Kind.forUnit(type);
            refuse(player, needed == Kind.MUNITION ? "message.combat_drones.ramp.needs_munition_ramp"
                    : needed == Kind.HEAVY_RUNWAY ? "message.combat_drones.ramp.needs_heavy_runway" : "message.combat_drones.ramp.needs_runway");
            return;
        }
        if (isLoaded()) {
            refuse(player, "message.combat_drones.ramp.occupied");
            return;
        }
        if (owner != null && !isOwnedBy(player)) { // it belongs to whoever placed it
            refuse(player, "message.combat_drones.ramp.not_owner");
            return;
        }
        setHeldTypeId(type.getId());
        owner = player.getUniqueID(); // claims an ownerless one (placed before ramps were owned)
        linked = true;
        setFuel(Math.min(ItemVehicle.getFuel(stack), type.getBatteryOrFuelCapacity()));
        setUnitHealth(ItemVehicle.getHealth(stack));
        Loadout installed = ItemVehicle.getLoadout(stack).clampTo(type);
        // Creative mode keeps the item, so installing another copy must not duplicate a live link.
        if (installed.vehicleId != null && RemoteSessions.findLinked(world, installed.vehicleId) != null) {
            installed.vehicleId = null;
        }
        loadout = installed;
        route = Route.empty(Route.TerminalAction.LOITER);
        if (!player.capabilities.isCreativeMode) {
            stack.shrink(1);
        }
        Feedback.done(this, ModSounds.UNIT_INSTALL, 1.0F);
        status(player, "message.combat_drones.ramp.installed");
    }

    /** One item of the unit's own fuel fills the tank completely. */
    private void refuel(EntityPlayer player, ItemStack stack) {
        VehicleType type = getUnitType();
        if (type == null) {
            refuse(player, "message.combat_drones.ramp.empty");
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
        Feedback.done(this, SoundEvents.ITEM_BUCKET_EMPTY, 0.9F);
        status(player, "message.combat_drones.ramp.refuelled");
    }

    /** The weapon {@code stack} is ammo for, or null if it isn't plane ammo. */
    @Nullable
    private static VehicleType.WeaponType ammoWeapon(ItemStack stack) {
        if (rocketKindOf(stack) != null) {
            return VehicleType.WeaponType.ROCKET_POD;
        }
        if (bombKindOf(stack) != null) {
            return VehicleType.WeaponType.BOMB_BAY;
        }
        if (stack.getItem() == ModItems.cannonShell) {
            return VehicleType.WeaponType.CANNON;
        }
        if (stack.getItem() == ModItems.howitzerShell) {
            return VehicleType.WeaponType.HOWITZER;
        }
        if (stack.getItem() == ModItems.airMissile) {
            return VehicleType.WeaponType.AIR_MISSILE;
        }
        if (stack.getItem() == ModItems.flareCartridge) {
            return VehicleType.WeaponType.FLARE_POD;
        }
        if (stack.getItem() == ModItems.cargoCrate) {
            return VehicleType.WeaponType.CARGO_BAY;
        }
        return stack.getItem() == ModItems.rifleRounds ? VehicleType.WeaponType.GUN_MOUNT : null;
    }

    @Nullable
    private static RocketType rocketKindOf(ItemStack stack) {
        for (RocketType kind : RocketType.values()) {
            if (stack.getItem() == ModItems.rocketItem(kind)) {
                return kind;
            }
        }
        return null;
    }

    @Nullable
    private static AerialBombType bombKindOf(ItemStack stack) {
        for (AerialBombType kind : AerialBombType.values()) {
            if (stack.getItem() == ModItems.aerialBombItem(kind)) {
                return kind;
            }
        }
        return null;
    }

    /**
     * Loads one item, or fills the station while sneaking: rockets into a rocket pod, rifle rounds
     * onto a gun mount's belt, shells into a cannon or howitzer, bombs into a bomb bay, crates into a cargo bay. A pod or
     * bomb bay holds one size at a time, so loading another size hands back what was already in it.
     */
    private void loadAmmo(EntityPlayer player, ItemStack stack) {
        VehicleType type = getUnitType();
        if (type == null) {
            refuse(player, "message.combat_drones.ramp.empty");
            return;
        }
        int station = type.stationOf(ammoWeapon(stack));
        if (station < 0) {
            refuse(player, "message.combat_drones.ramp.wrong_ammo");
            return;
        }
        RocketType kind = rocketKindOf(stack);
        if (kind != null && kind != loadout.getRocketKind()) {
            giveBack(player, ModItems.rocketItem(loadout.getRocketKind()), loadout.getAmmo(station));
            loadout.setAmmo(station, 0);
            loadout.setRocketKind(kind);
        }
        AerialBombType bombKind = bombKindOf(stack);
        if (bombKind != null && bombKind != loadout.getBombKind()) {
            giveBack(player, ModItems.aerialBombItem(loadout.getBombKind()), loadout.getAmmo(station));
            loadout.setAmmo(station, 0);
            loadout.setBombKind(bombKind);
        }
        int perItem = stack.getItem() == ModItems.rifleRounds ? AmmunitionConfig.rifleRoundsPerItem : 1;
        int capacity = loadout.capacity(type, station);
        int space = capacity - loadout.getAmmo(station);
        boolean crates = stack.getItem() == ModItems.cargoCrate;
        if (space <= 0) {
            refuse(player, crates ? "message.combat_drones.ramp.crates_full" : "message.combat_drones.ramp.ammo_full");
            return;
        }
        // A part-filled belt can be topped off with one last ammo item; spare rounds are lost
        ItemStack loaded = stack.copy();
        int items = AmmoLoading.load(player, stack, space, perItem);
        if (crates) {
            for (int crate = 0; crate < items; crate++) {
                loadout.addCrate(CargoCrate.fromStack(loaded));
            }
        } else {
            loadout.setAmmo(station, loadout.getAmmo(station) + (int) Math.min(space, (long) items * perItem));
        }
        Feedback.done(this, ModSounds.UNIT_AMMO, 1.0F);
        player.sendStatusMessage(new TextComponentTranslation(crates ? "message.combat_drones.ramp.crates_loaded"
                : "message.combat_drones.ramp.ammo_loaded", loadout.getAmmo(station), capacity), true);
    }

    /** Gives back rockets or bombs unloaded to make room for another size, in whole stacks. */
    private static void giveBack(EntityPlayer player, Item item, int count) {
        while (count > 0) {
            int stackSize = Math.min(count, item.getItemStackLimit());
            ItemHandlerHelper.giveItemToPlayer(player, new ItemStack(item, stackSize));
            count -= stackSize;
        }
    }

    /** Takes the unit off as its item (fuel kept on the item) and each crate it carried as its own, emptying the ramp. */
    @Override
    protected List<ItemStack> takeContents() {
        VehicleType type = getUnitType();
        if (type == null) {
            return Collections.emptyList();
        }
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(CombatDrones.MOD_ID, type.getId()));
        List<CargoCrate> crates = loadout.getCrates();
        if (!crates.isEmpty()) {
            loadout.setCrates(new ArrayList<>());
        }
        List<ItemStack> contents = new ArrayList<>();
        contents.add(item == null ? ItemStack.EMPTY
                : ItemVehicle.withHealth(ItemVehicle.withLoadout(ItemVehicle.withFuel(new ItemStack(item), fuel), loadout), getUnitHealth()));
        crates.forEach(crate -> contents.add(crate.toStack()));
        clearUnit();
        return contents;
    }

    @Override
    public List<CargoCrate> getCrates() {
        return isDead ? Collections.emptyList() : loadout.getCrates();
    }

    /** 0 with nothing loaded, or a unit that carries no crates. */
    @Override
    public int getCrateCapacity() {
        VehicleType type = getUnitType();
        return type == null ? 0 : type.getCrateCapacity();
    }

    @Override
    public Access getCargoAccess() {
        return Access.MANAGE;
    }

    @Override
    public CargoCrate takeCrate(int index) {
        return loadout.takeCrate(index);
    }

    @Override
    public void swapCrates(int first, int second) {
        loadout.swapCrates(first, second);
    }

    @Override
    public ITextComponent getCargoTitle() {
        VehicleType type = getUnitType();
        return type == null ? getDisplayName() : new TextComponentTranslation("item." + CombatDrones.MOD_ID + "." + type.getId() + ".name");
    }

    @Override
    public boolean isEmpDisabled() {
        return dataManager.get(EMP_DISABLED);
    }

    /** Server: an EMP field knocks it out for {@code ticks} (topped up while it stays in the field): no launches meanwhile. */
    @Override
    public void empDisable(int ticks) {
        empTicks = Math.max(empTicks, ticks);
        dataManager.set(EMP_DISABLED, true);
    }

    @Override
    public void empDestroy(float destroyBlastPower) {
        empDisable(0);
    }

    public float getUnitHealth() {
        return dataManager.get(UNIT_HEALTH);
    }

    private void setUnitHealth(float fraction) {
        dataManager.set(UNIT_HEALTH, Math.max(0, Math.min(1, fraction)));
    }

    private boolean hasDamagedUnit() {
        return isLoaded() && getUnitHealth() < 1;
    }

    @Override
    public float repairableHealth() {
        return !isDead && hasDamagedUnit() ? getUnitHealth() : super.repairableHealth();
    }

    @Override
    public void repair(float fraction) {
        if (hasDamagedUnit()) {
            setUnitHealth(getUnitHealth() + fraction);
        } else {
            super.repair(fraction);
        }
    }

    /** Server: puts a unit (back) on it as if installed: a runway taking a plane that just landed. */
    protected void putUnit(VehicleType type, UUID unitOwner, double unitFuel, float health, Loadout unitLoadout, Route unitRoute) {
        setHeldTypeId(type.getId());
        owner = unitOwner;
        setFuel(Math.min(unitFuel, type.getBatteryOrFuelCapacity()));
        setUnitHealth(health);
        loadout = unitLoadout.clampTo(type);
        route = unitRoute;
    }

    @Nullable
    public String launchProblem(EntityPlayer player) {
        if (isDead || !isLoaded() || getUnitHealth() <= 0) {
            return "message.combat_drones.planner.unit_gone";
        }
        if (!isOwnedBy(player)) {
            return "message.combat_drones.ramp.not_owner";
        }
        if (!isLinked()) {
            return "message.combat_drones.ramp.not_linked";
        }
        if (isEmpDisabled()) {
            return getKind().isRunway() ? "message.combat_drones.runway.emp_disabled" : "message.combat_drones.ramp.emp_disabled";
        }
        if (fuel <= 0 || getFuelFraction() < GeneralConfig.minLaunchFuel) {
            return "message.combat_drones.planner.low_fuel";
        }
        return null;
    }

    public boolean isParking(EntityAircraft unit) {
        return !isDead && parked == unit && isLoaded() && world.getEntityByID(getEntityId()) == this;
    }

    public void releasePilot(EntityAircraft unit) {
        if (parked == unit) {
            parked = null;
        }
    }

    public boolean hasPilot() {
        return parked != null && !parked.isDead;
    }

    @Nullable
    public EntityAircraft park() {
        if (hasPilot()) {
            return null;
        }
        EntityAircraft unit = createUnit();
        if (unit == null) {
            return null;
        }
        unit.parkOn(this);
        if (!world.spawnEntity(unit)) {
            return null;
        }
        parked = unit;
        return unit;
    }

    @Nullable
    protected EntityAircraft createUnit() {
        VehicleType type = getUnitType();
        if (type == null) {
            return null;
        }
        double radians = Math.toRadians(rotationYaw);
        double scale = getKind().railScale();
        double x = posX - Math.sin(radians) * RAIL_END * scale;
        double z = posZ + Math.cos(radians) * RAIL_END * scale;
        double y = posY + LAUNCH_HEIGHT * scale + LAUNCH_CLEARANCE;
        return new EntityAircraft(world, type, owner, route, fuel, loadout, getUnitHealth(), x, y, z, rotationYaw);
    }

    @Nullable
    public EntityAircraft launch() {
        boolean spawn = !hasPilot();
        EntityAircraft unit = spawn ? createUnit() : parked;
        if (unit == null) {
            return null;
        }
        unit.startTakeoff(this instanceof EntityRunway ? ((EntityRunway) this).geometry() : null);
        if (spawn && !world.spawnEntity(unit)) {
            return null;
        }
        if (!getKind().isRunway()) {
            world.playSound(null, posX, posY, posZ, ModSounds.UNIT_LAUNCH, SoundCategory.NEUTRAL, 3.0F, 1.0F);
            EffectPacket.launch(world, new Vec3d(posX, posY, posZ), Vec3d.fromPitchYaw(0, rotationYaw));
        }
        clearUnit();
        return unit;
    }

    /** Empties it. It keeps its owner and link: still theirs and on their map for the next unit (or a plane coming back). */
    public void clearUnit() {
        parked = null;
        clearHeldUnit();
        setUnitHealth(1);
        loadout = new Loadout();
        route = Route.empty(Route.TerminalAction.LOITER);
    }

    @Override
    public double maxHealth() {
        return getKind().isRunway() ? StationsConfig.runwayHealth : StationsConfig.launchRampHealth;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean isInRangeToRenderDist(double distanceSq) {
        return distanceSq < 128 * 128;
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound compound) {
        super.writeEntityToNBT(compound);
        compound.setInteger("Kind", getKind().ordinal());
        compound.setString("Unit", getHeldTypeId());
        compound.setDouble("Fuel", fuel);
        compound.setFloat("UnitHealth", getUnitHealth());
        ItemVehicle.writeLoadout(compound, loadout);
        CargoCrate.writeList(compound, loadout.getCrates());
        compound.setTag("Route", RouteCodec.toNbt(route));
        compound.setBoolean("Linked", linked);
        compound.setInteger("EmpTicks", empTicks);
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound compound) {
        super.readEntityFromNBT(compound);
        dataManager.set(KIND, compound.getInteger("Kind"));
        setHeldTypeId(compound.getString("Unit"));
        setFuel(compound.getDouble("Fuel"));
        setUnitHealth(compound.hasKey("UnitHealth") ? compound.getFloat("UnitHealth") : 1);
        loadout = ItemVehicle.readLoadout(compound);
        CargoCrate.readList(compound).forEach(loadout::addCrate);
        route = RouteCodec.fromNbt(compound.getCompoundTag("Route"), Route.TerminalAction.LOITER);
        linked = compound.getBoolean("Linked");
        empTicks = compound.getInteger("EmpTicks");
        dataManager.set(EMP_DISABLED, empTicks > 0);
    }
}
