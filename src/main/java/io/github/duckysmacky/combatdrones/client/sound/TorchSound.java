package io.github.duckysmacky.combatdrones.client.sound;

import io.github.duckysmacky.combatdrones.common.registry.ModSounds;
import io.github.duckysmacky.combatdrones.common.item.ItemRepairTool;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.MovingSound;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.SoundCategory;

import java.util.Map;
import java.util.WeakHashMap;

/** The roar of a Repair Tool while its holder keeps it burning, following them. */
public class TorchSound extends MovingSound {
    private static final Map<Entity, TorchSound> PLAYING = new WeakHashMap<>();

    private final EntityLivingBase holder;

    private TorchSound(EntityLivingBase holder) {
        super(ModSounds.REPAIR_TOOL_LOOP, SoundCategory.PLAYERS);
        this.holder = holder;
        repeat = true;
        repeatDelay = 0;
        update();
    }

    /** Client, every tick someone burns a torch: starts its roar unless it's already playing. */
    public static void ensure(Entity holder) {
        TorchSound sound = PLAYING.get(holder);
        if (holder instanceof EntityLivingBase && (sound == null || sound.isDonePlaying())) {
            sound = new TorchSound((EntityLivingBase) holder);
            PLAYING.put(holder, sound);
            Minecraft.getMinecraft().getSoundHandler().playSound(sound);
        }
    }

    @Override
    public void update() {
        if (holder.isDead || !holder.isHandActive() || !(holder.getActiveItemStack().getItem() instanceof ItemRepairTool)) {
            donePlaying = true;
            return;
        }
        xPosF = (float) holder.posX;
        yPosF = (float) (holder.posY + holder.getEyeHeight() - 0.3);
        zPosF = (float) holder.posZ;
    }
}
