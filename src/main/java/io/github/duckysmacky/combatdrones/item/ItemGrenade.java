package io.github.duckysmacky.combatdrones.item;

import io.github.duckysmacky.combatdrones.client.Tooltips;
import io.github.duckysmacky.combatdrones.config.ModConfig;
import io.github.duckysmacky.combatdrones.type.VehicleType;
import io.github.duckysmacky.combatdrones.type.VehicleTypes;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.List;
import java.util.stream.Collectors;

public class ItemGrenade extends ItemWithTooltip {
    @Override
    @SideOnly(Side.CLIENT)
    protected void addExpandedInformation(List<String> tooltip) {
        if (!Tooltips.showDetails(tooltip)) {
            return;
        }

        List<VehicleType> carriers = VehicleTypes.all().stream()
                .filter(type -> type.getPayload() == VehicleType.PayloadKind.GRENADE && type.getPayloadCapacity() > 0)
                .collect(Collectors.toList());
        if (!carriers.isEmpty()) {
            double firstBonus = ModConfig.droneSettings(carriers.get(0)).grenadeBlastBonus;
            if (carriers.stream().allMatch(type -> ModConfig.droneSettings(type).grenadeBlastBonus == firstBonus)) {
                Tooltips.addStat(tooltip, "tooltip.combat_drones.grenade.blast", Tooltips.formatNumber(firstBonus));
            } else {
                for (VehicleType type : carriers) {
                    Tooltips.addStat(tooltip, "tooltip.combat_drones.grenade.blast_for",
                            Tooltips.formatNumber(ModConfig.droneSettings(type).grenadeBlastBonus),
                            I18n.format("item.combat_drones." + type.getId() + ".name"));
                }
            }
        }
        super.addExpandedInformation(tooltip);
    }
}
