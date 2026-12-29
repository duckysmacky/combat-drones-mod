package io.github.duckysmacky.combatdrones.common.item;

import io.github.duckysmacky.combatdrones.common.config.ItemsConfig;
import io.github.duckysmacky.combatdrones.common.registry.ModItems;
import io.github.duckysmacky.combatdrones.common.registry.ModSounds;
import net.minecraft.item.Item;
import net.minecraft.util.SoundEvent;

/**
 * Stinger: an anti-air launcher holding one missile. Seeking, locking and firing run in {@code entity.StingerServer}.
 */
public class ItemStinger extends ItemLauncher {
    @Override
    public Item ammo() {
        return ModItems.stingerMissile;
    }

    @Override
    public int reloadTicks() {
        return (int) Math.round(ItemsConfig.stingerReloadSeconds * 20);
    }

    @Override
    public SoundEvent reloadSound() {
        return ModSounds.STINGER_RELOAD;
    }

    @Override
    public float zoom() {
        return 2.5F;
    }
}
