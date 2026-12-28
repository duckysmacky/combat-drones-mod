package io.github.duckysmacky.combatdrones.item;

import io.github.duckysmacky.combatdrones.ModSounds;
import io.github.duckysmacky.combatdrones.client.Tooltips;
import io.github.duckysmacky.combatdrones.entity.EntityCargoCrate;
import io.github.duckysmacky.combatdrones.type.CargoCrate;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;

/** Places a cargo crate, with whatever it carries, on top of the clicked block. */
public class ItemCargoCrate extends ItemWithTooltip {
    private static final int LISTED_ITEMS = 5;

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (facing != EnumFacing.UP) {
            return EnumActionResult.FAIL;
        }
        if (!world.isRemote) {
            ItemStack stack = player.getHeldItem(hand);
            EntityCargoCrate placed = new EntityCargoCrate(world, CargoCrate.fromStack(stack), pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5,
                    player.getHorizontalFacing().getHorizontalAngle());
            world.spawnEntity(placed);
            world.playSound(null, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, ModSounds.RAMP_PLACE, SoundCategory.PLAYERS, 0.8F, 1.2F);
            if (!player.capabilities.isCreativeMode) {
                stack.shrink(1);
            }
        }
        return EnumActionResult.SUCCESS;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        Tooltips.addSummary(getTranslationKey(), tooltip);
        Tooltips.addDamage(ItemVehicle.getHealth(stack), tooltip);

        CargoCrate crate = CargoCrate.fromStack(stack);
        Tooltips.addState(tooltip, "tooltip.combat_drones.cargo_crate.slots",
                I18n.format("tooltip.combat_drones.value.count", crate.getUsedSlots(), CargoCrate.SLOTS), crate.getUsedSlots() > 0);
        int listed = 0;
        for (ItemStack item : crate.getItems()) {
            if (!item.isEmpty() && listed < LISTED_ITEMS) {
                tooltip.add(TextFormatting.GRAY + I18n.format("tooltip.combat_drones.cargo_crate.item", item.getDisplayName(), item.getCount()));
                listed++;
            }
        }
        if (crate.getUsedSlots() > listed) {
            tooltip.add(TextFormatting.DARK_GRAY + I18n.format("container.shulkerBox.more", crate.getUsedSlots() - listed));
        }
        Tooltips.addDetails(getTranslationKey(), tooltip);
    }
}
