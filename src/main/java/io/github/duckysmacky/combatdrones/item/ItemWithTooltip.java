package io.github.duckysmacky.combatdrones.item;

import io.github.duckysmacky.combatdrones.client.Tooltips;
import net.minecraft.client.util.ITooltipFlag;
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

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        Tooltips.addSummary(getTranslationKey(), tooltip);
        Tooltips.addDamage(ItemVehicle.getHealth(stack), tooltip);
        addExpandedInformation(tooltip);
    }

    @SideOnly(Side.CLIENT)
    protected void addExpandedInformation(List<String> tooltip) {
        if (stat != null) {
            if (!Tooltips.showDetails(tooltip)) {
                return;
            }
            Tooltips.addStat(tooltip, statKey, Tooltips.formatNumber(stat.getAsDouble()));
        }
        Tooltips.addDetails(getTranslationKey(), tooltip);
    }
}
