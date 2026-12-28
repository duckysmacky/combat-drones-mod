package io.github.duckysmacky.combatdrones.common.data;

import io.github.duckysmacky.combatdrones.common.registry.ModItems;
import io.github.duckysmacky.combatdrones.common.item.ItemCargoCrate;
import net.minecraft.block.BlockShulkerBox;
import net.minecraft.inventory.ItemStackHelper;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.NonNullList;
import net.minecraftforge.common.util.Constants;

import java.util.ArrayList;
import java.util.List;

/**
 * A cargo crate's contents, whether it stands on the ground, sits in a plane's hold or falls under a parachute. Its tag
 * is the crate item's own, so an empty, undamaged, unnamed crate has none and stacks with fresh ones.
 */
public final class CargoCrate {
    /** A chest's worth. */
    public static final int SLOTS = 27;
    private static final String TAG_ITEMS = "Items";
    private static final String TAG_CRATES = "Crates";

    private final NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
    /** The rest of the item's tag: health and custom name. */
    private final NBTTagCompound tag;

    public CargoCrate() {
        this(null);
    }

    private CargoCrate(NBTTagCompound tag) {
        this.tag = tag == null ? new NBTTagCompound() : tag.copy();
        if (this.tag.hasKey(TAG_ITEMS, Constants.NBT.TAG_LIST)) {
            ItemStackHelper.loadAllItems(this.tag, items);
            this.tag.removeTag(TAG_ITEMS);
        }
    }

    public static CargoCrate fromStack(ItemStack stack) {
        return new CargoCrate(stack.getTagCompound());
    }

    public ItemStack toStack() {
        ItemStack stack = new ItemStack(ModItems.cargoCrate);
        NBTTagCompound written = write();
        if (!written.isEmpty()) {
            stack.setTagCompound(written);
        }
        return stack;
    }

    public static CargoCrate read(NBTTagCompound tag) {
        return new CargoCrate(tag);
    }

    public NBTTagCompound write() {
        NBTTagCompound written = tag.copy();
        if (getUsedSlots() > 0) {
            ItemStackHelper.saveAllItems(written, items);
        }
        return written;
    }

    public static List<CargoCrate> readList(NBTTagCompound compound) {
        List<CargoCrate> crates = new ArrayList<>();
        NBTTagList list = compound.getTagList(TAG_CRATES, Constants.NBT.TAG_COMPOUND);
        for (int index = 0; index < list.tagCount(); index++) {
            crates.add(read(list.getCompoundTagAt(index)));
        }
        return crates;
    }

    public static void writeList(NBTTagCompound compound, List<CargoCrate> crates) {
        if (crates.isEmpty()) {
            return;
        }
        NBTTagList list = new NBTTagList();
        for (CargoCrate crate : crates) {
            list.appendTag(crate.write());
        }
        compound.setTag(TAG_CRATES, list);
    }

    public NonNullList<ItemStack> getItems() {
        return items;
    }

    public int getUsedSlots() {
        int used = 0;
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) {
                used++;
            }
        }
        return used;
    }

    /** No containers in containers: crates in crates would make storage, and item data, endless. */
    public static boolean accepts(ItemStack stack) {
        return !(stack.getItem() instanceof ItemCargoCrate)
                && !(stack.getItem() instanceof ItemBlock && ((ItemBlock) stack.getItem()).getBlock() instanceof BlockShulkerBox);
    }
}
