package io.github.duckysmacky.combatdrones.common.item;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.DoubleSupplier;

/** Plain mod item with the standard summary + SHIFT-details tooltip from the lang file. */
public class ItemWithTooltip extends Item {
    private final String statKey;
    private final DoubleSupplier stat;

    public ItemWithTooltip() {
        this("", null);
    }

    public ItemWithTooltip(String statKey, @Nullable DoubleSupplier stat) {
        this.statKey = statKey;
        this.stat = stat;
    }

    public String getTooltipStatKey() { return statKey; }

    @Nullable
    public DoubleSupplier getTooltipStat() { return stat; }

}
