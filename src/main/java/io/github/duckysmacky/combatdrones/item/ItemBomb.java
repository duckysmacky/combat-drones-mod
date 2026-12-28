package io.github.duckysmacky.combatdrones.item;

import io.github.duckysmacky.combatdrones.client.Tooltips;
import io.github.duckysmacky.combatdrones.type.DropBombType;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;

/** A droppable bomb of one size, loaded into a DJI-style drone's bomb bay. */
public class ItemBomb extends Item {
    private final DropBombType type;

    public ItemBomb(DropBombType type, int maxStackSize) {
        this.type = type;
        setMaxStackSize(maxStackSize);
    }

    public DropBombType getBombType() {
        return type;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        Tooltips.addSummary(getTranslationKey(), tooltip);
        if (!Tooltips.showDetails(tooltip)) {
            return;
        }
        Tooltips.addStat(tooltip, "tooltip.combat_drones.drone.blast", Tooltips.formatNumber(type.getBlastPower()));
        Tooltips.addStat(tooltip, "tooltip.combat_drones.bay_space", type.getBayUnits());
        Tooltips.addStat(tooltip, "tooltip.combat_drones.bomb.speed_change", Tooltips.percent(-Math.round(type.getWeight() * 100)));
        Tooltips.addDetails("tooltip.combat_drones.bomb", tooltip);
    }
}
