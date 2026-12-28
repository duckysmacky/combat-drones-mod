package io.github.duckysmacky.combatdrones.common.util;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

public final class AmmoLoading {
    private AmmoLoading() {
    }

    public static int load(EntityPlayer player, ItemStack stack, int room, int roundsPerItem) {
        boolean creative = player.capabilities.isCreativeMode;
        int count = itemsToLoad(room, roundsPerItem, creative ? Integer.MAX_VALUE : stack.getCount(), player.isSneaking());
        if (!creative) {
            stack.shrink(count);
        }
        return count;
    }

    static int itemsToLoad(int room, int roundsPerItem, int available, boolean bulk) {
        if (room <= 0) {
            return 0;
        }
        int needed = bulk ? 1 + (room - 1) / roundsPerItem : 1;
        return Math.min(available, needed);
    }
}
