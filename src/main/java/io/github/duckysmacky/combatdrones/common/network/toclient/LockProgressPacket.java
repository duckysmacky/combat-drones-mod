package io.github.duckysmacky.combatdrones.common.network.toclient;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

/** Server to a recon camera viewer: how far along a lock is (0 = nothing under the crosshair, 1 = locked). */
public class LockProgressPacket implements IMessage {
    private float progress;

    public LockProgressPacket() {
    }

    public LockProgressPacket(float progress) {
        this.progress = progress;
    }

    public float getProgress() {
        return progress;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        progress = buf.readFloat();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeFloat(progress);
    }

}
