package io.github.duckysmacky.combatdrones.common.inventory;

import io.github.duckysmacky.combatdrones.common.data.CargoCrate;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.ItemStackHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;

import java.util.List;

/**
 * Every crate of a holder as one inventory. Each access looks the crate up again, so reordered, dropped or offloaded
 * crates show up by themselves and a crate that's gone can't be reached.
 */
public final class CargoInventory extends InventoryBasic {
    private final CargoHolder holder;

    CargoInventory(CargoHolder holder, int crates) {
        super("", false, crates * CargoCrate.SLOTS);
        this.holder = holder;
    }

    private NonNullList<ItemStack> itemsAt(int slot) {
        List<CargoCrate> crates = holder.getCrates();
        int crate = slot / CargoCrate.SLOTS;
        return crate < crates.size() ? crates.get(crate).getItems() : null;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        NonNullList<ItemStack> items = itemsAt(slot);
        return items == null ? ItemStack.EMPTY : items.get(slot % CargoCrate.SLOTS);
    }

    @Override
    public ItemStack decrStackSize(int slot, int count) {
        NonNullList<ItemStack> items = itemsAt(slot);
        return items == null ? ItemStack.EMPTY : ItemStackHelper.getAndSplit(items, slot % CargoCrate.SLOTS, count);
    }

    @Override
    public ItemStack removeStackFromSlot(int slot) {
        NonNullList<ItemStack> items = itemsAt(slot);
        return items == null ? ItemStack.EMPTY : ItemStackHelper.getAndRemove(items, slot % CargoCrate.SLOTS);
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        NonNullList<ItemStack> items = itemsAt(slot);
        if (items != null) {
            items.set(slot % CargoCrate.SLOTS, stack);
        }
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return itemsAt(slot) != null && CargoCrate.accepts(stack);
    }
}
