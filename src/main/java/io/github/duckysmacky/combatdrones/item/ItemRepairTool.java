package io.github.duckysmacky.combatdrones.item;

import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.ModSounds;
import io.github.duckysmacky.combatdrones.client.Tooltips;
import io.github.duckysmacky.combatdrones.config.ModConfig;
import io.github.duckysmacky.combatdrones.entity.Raytrace;
import io.github.duckysmacky.combatdrones.entity.Repairable;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Repair Tool: a blowtorch. Holding right-click keeps it burning and repairs the vehicle (or ramp-held unit) it points
 * at. Burning heats it up; it cools when let go, and overheating locks it until it has cooled down completely. Heat
 * lives on the stack ({@code Heat} as of world tick {@code HeatAt}), so cooling is worked out when read, not ticked.
 * One point of durability is one tick of actual repairing.
 */
public class ItemRepairTool extends ItemWithTooltip {
    private static final String TAG_HEAT = "Heat";
    private static final String TAG_HEAT_AT = "HeatAt";
    private static final String TAG_OVERHEATED = "Overheated";
    private static final int STATUS_INTERVAL = 10;

    public ItemRepairTool() {
        setMaxStackSize(1);
        // Real maximum comes from the config (getMaxDamage); vanilla only needs it non-zero to count as damageable
        setMaxDamage(1);
    }

    @Override
    public int getMaxDamage(ItemStack stack) {
        return Math.max(1, (int) Math.round(ModConfig.repairDurabilitySeconds * 20));
    }

    /** {@code heat} after {@code elapsedTicks} unused; the first tick doesn't count, so steady use never cools. */
    public static float cooled(float heat, long elapsedTicks, boolean overheated) {
        double seconds = overheated ? ModConfig.repairOverheatCooldownSeconds : ModConfig.repairCoolSeconds;
        return (float) Math.max(0, heat - Math.max(0, elapsedTicks - 1) / (seconds * 20));
    }

    /** Heat added by one tick of burning. */
    public static float heatPerTick() {
        return (float) (1 / (ModConfig.repairHeatSeconds * 20));
    }

    /** 0 = cold, 1 = overheating. */
    public static float getHeat(ItemStack stack, long worldTime) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null) {
            return 0;
        }
        return cooled(tag.getFloat(TAG_HEAT), worldTime - tag.getLong(TAG_HEAT_AT), tag.getBoolean(TAG_OVERHEATED));
    }

    /** Locked after overheating, until cold again. */
    public static boolean isOverheated(ItemStack stack, long worldTime) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag != null && tag.getBoolean(TAG_OVERHEATED) && getHeat(stack, worldTime) > 0;
    }

    /** Client: burning in someone's hand right now (the server stamps the heat every tick it burns). */
    public static boolean isBurning(ItemStack stack, long worldTime) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag != null && !tag.getBoolean(TAG_OVERHEATED) && worldTime - tag.getLong(TAG_HEAT_AT) <= 3;
    }

    private static void setHeat(ItemStack stack, float heat, long worldTime, boolean overheated) {
        NBTTagCompound tag = stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound();
        tag.setFloat(TAG_HEAT, heat);
        tag.setLong(TAG_HEAT_AT, worldTime);
        tag.setBoolean(TAG_OVERHEATED, overheated);
        stack.setTagCompound(tag);
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        if (hand != EnumHand.MAIN_HAND || isOverheated(stack, world.getTotalWorldTime())) {
            return new ActionResult<>(EnumActionResult.PASS, stack);
        }
        player.setActiveHand(hand);
        if (!world.isRemote) {
            world.playSound(null, player.posX, player.posY, player.posZ, ModSounds.REPAIR_TOOL_IGNITE, SoundCategory.PLAYERS, 1.0F, 1.0F);
        }
        return new ActionResult<>(EnumActionResult.SUCCESS, stack);
    }

    @Override
    public void onUsingTick(ItemStack stack, EntityLivingBase entity, int count) {
        World world = entity.world;
        long now = world.getTotalWorldTime();
        if (isOverheated(stack, now)) {
            entity.stopActiveHand();
            return;
        }
        if (world.isRemote) {
            CombatDrones.proxy.torchBurning(entity);
            return;
        }
        if (entity instanceof EntityPlayer) {
            work((EntityPlayer) entity, stack, now);
        }
    }

    /** Server, each tick it burns: repair what it points at, heat up, cut out on overheating. */
    private static void work(EntityPlayer player, ItemStack stack, long now) {
        float heat = Math.min(1, getHeat(stack, now) + heatPerTick());
        boolean overheated = heat >= 1;
        setHeat(stack, heat, now, overheated);

        Vec3d eyes = player.getPositionEyes(1.0F);
        RayTraceResult hit = Raytrace.firstResult(player.world, eyes, eyes.add(player.getLookVec().scale(ModConfig.repairReach)), player);
        Repairable target = hit != null && hit.entityHit instanceof Repairable ? (Repairable) hit.entityHit : null;
        float health = target == null ? -1 : target.repairableHealth();
        if (health >= 0 && health < 1) {
            target.repair((float) (ModConfig.repairPercentPerSecond / 100 / 20));
            float repaired = target.repairableHealth();
            if (repaired >= 1) {
                player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.repair_tool.repaired"), true);
            } else if (now % STATUS_INTERVAL == 0) {
                player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.repair_tool.repairing", Math.round(repaired * 100)), true);
            }
            stack.damageItem(1, player);
        }

        if (overheated) {
            player.world.playSound(null, player.posX, player.posY, player.posZ, ModSounds.REPAIR_TOOL_OVERHEAT, SoundCategory.PLAYERS, 1.0F, 1.0F);
            player.sendStatusMessage(new TextComponentTranslation("message.combat_drones.repair_tool.overheated"), true);
            player.stopActiveHand();
        }
    }

    @Override
    public EnumAction getItemUseAction(ItemStack stack) {
        return EnumAction.NONE;
    }

    @Override
    public int getMaxItemUseDuration(ItemStack stack) {
        return 72000;
    }

    /** Heat and wear change the stack every tick it burns: that isn't a new item being drawn or a reason to stop. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || oldStack.getItem() != newStack.getItem();
    }

    @Override
    public boolean canContinueUsing(ItemStack oldStack, ItemStack newStack) {
        return oldStack.getItem() == newStack.getItem();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        Tooltips.addSummary(getTranslationKey(), tooltip);
        if (Tooltips.showDetails(tooltip)) {
            Tooltips.addStat(tooltip, "tooltip.combat_drones.repair.overheat",
                    I18n.format("tooltip.combat_drones.value.seconds", Math.round(ModConfig.repairHeatSeconds)));
            Tooltips.addStat(tooltip, "tooltip.combat_drones.repair.durability",
                    I18n.format("tooltip.combat_drones.value.seconds", Math.round(ModConfig.repairDurabilitySeconds)));
        }
    }
}
