package io.github.duckysmacky.combatdrones.inventory;

import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.type.CargoCrate;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IContainerListener;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.ItemHandlerHelper;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The crates of a {@link CargoHolder}, 27 slots each in order, then the player's inventory. There are slots for as many
 * crates as fit; how many are aboard is synced, and the slots past them are off.
 */
public class ContainerCargo extends Container {
    /** Button actions: the window button ID is {@code crate * ACTIONS + action}. It travels as a byte. */
    public static final int MOVE_UP = 0;
    public static final int MOVE_DOWN = 1;
    public static final int OFFLOAD = 2;
    public static final int ACTIONS = 3;
    /** Most crates a hold can be set to: every button has to fit the byte. */
    public static final int MAX_CRATES = 32;
    private static final int PROPERTY_CRATES = 0;

    /** A crate slot, placed by the screen as it scrolls. */
    public static final class CrateSlot extends Slot {
        public boolean shown;

        CrateSlot(IInventory inventory, int index) {
            super(inventory, index, 0, 0);
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return CargoCrate.accepts(stack) && inventory.isItemValidForSlot(getSlotIndex(), stack);
        }

        @Override
        @SideOnly(Side.CLIENT)
        public boolean isEnabled() {
            return shown;
        }
    }

    /** Null on the client. */
    @Nullable
    private final CargoHolder holder;
    @Nullable
    private final List<CargoCrate> cargo;
    private final CargoHolder.Access access;
    private final int crateSlots;
    private int crates;

    /** Server: a live view of the holder's crates. */
    public ContainerCargo(InventoryPlayer playerInventory, CargoHolder holder, int capacity) {
        this(playerInventory, holder, holder.getCargoAccess(), capacity, new CargoInventory(holder, capacity));
    }

    /** Client: a copy the server fills in. */
    public ContainerCargo(InventoryPlayer playerInventory, CargoHolder.Access access, int capacity) {
        this(playerInventory, null, access, capacity, new InventoryBasic("", false, capacity * CargoCrate.SLOTS));
    }

    private ContainerCargo(InventoryPlayer playerInventory, @Nullable CargoHolder holder, CargoHolder.Access access, int capacity,
                           IInventory inventory) {
        this.holder = holder;
        this.cargo = holder == null ? null : holder.getCrates();
        this.access = access;
        crateSlots = capacity * CargoCrate.SLOTS;
        crates = countCrates();

        for (int slot = 0; slot < crateSlots; slot++) {
            addSlotToContainer(new CrateSlot(inventory, slot));
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlotToContainer(new Slot(playerInventory, 9 + row * 9 + column, 0, 0));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlotToContainer(new Slot(playerInventory, column, 0, 0));
        }
    }

    /** Server: opens {@code holder}'s crates for {@code player}. */
    public static <T extends Entity & CargoHolder> void open(EntityPlayer player, T holder) {
        int capacity = Math.min(MAX_CRATES, Math.max(holder.getCrateCapacity(), holder.getCrates().size()));
        player.openGui(CombatDrones.instance, holder.getCargoAccess().ordinal(), holder.world, holder.getEntityId(), capacity, 0);
    }

    private int countCrates() {
        return holder == null ? crates : Math.min(holder.getCrates().size(), crateSlots / CargoCrate.SLOTS);
    }

    public int getCrates() {
        return crates;
    }

    public CargoHolder.Access getAccess() {
        return access;
    }

    /** Slots before the player's own. */
    public int getCrateSlots() {
        return crateSlots;
    }

    @Override
    public void addListener(IContainerListener listener) {
        super.addListener(listener);
        listener.sendWindowProperty(this, PROPERTY_CRATES, crates);
    }

    @Override
    public void detectAndSendChanges() {
        int current = countCrates();
        if (current != crates) {
            crates = current;
            for (IContainerListener listener : listeners) {
                listener.sendWindowProperty(this, PROPERTY_CRATES, crates);
            }
        }
        super.detectAndSendChanges();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void updateProgressBar(int id, int data) {
        if (id == PROPERTY_CRATES) {
            crates = data;
        }
    }

    /** Closes when out of reach, and when the hold no longer has the cargo it was opened on (launched, taken off). */
    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return holder == null || (holder.getCrates() == cargo && CargoHolder.inReach((Entity) holder, player));
    }

    /** A crate's buttons, sent the way the enchanting table's are. */
    @Override
    public boolean enchantItem(EntityPlayer player, int id) {
        if (holder == null || id < 0 || !canInteractWith(player)) {
            return false;
        }
        int crate = id / ACTIONS;
        int action = id % ACTIONS;
        int count = holder.getCrates().size();
        if (crate >= count) {
            return false;
        }

        if (action == OFFLOAD) {
            if (access == CargoHolder.Access.ITEMS) {
                return false;
            }
            ItemHandlerHelper.giveItemToPlayer(player, holder.takeCrate(crate).toStack());
            return true;
        }
        int neighbour = action == MOVE_UP ? crate - 1 : crate + 1;
        if (access != CargoHolder.Access.MANAGE || neighbour < 0 || neighbour >= count) {
            return false;
        }
        holder.swapCrates(crate, neighbour);
        return true;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        Slot slot = inventorySlots.get(index);
        if (!slot.getHasStack()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getStack();
        ItemStack before = stack.copy();
        boolean moved = index < crateSlots ? mergeItemStack(stack, crateSlots, inventorySlots.size(), true)
                : mergeItemStack(stack, 0, countCrates() * CargoCrate.SLOTS, false);
        if (!moved) {
            return ItemStack.EMPTY;
        }

        if (stack.isEmpty()) {
            slot.putStack(ItemStack.EMPTY);
        } else {
            slot.onSlotChanged();
        }
        return before;
    }
}
