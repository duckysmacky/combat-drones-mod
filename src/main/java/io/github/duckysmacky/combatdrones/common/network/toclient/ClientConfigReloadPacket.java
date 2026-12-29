package io.github.duckysmacky.combatdrones.common.network.toclient;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

/** Server to client, from {@code /combat_drones}: re-read the {@code [client]} options of your own config file. */
public class ClientConfigReloadPacket implements IMessage {
    @Override
    public void fromBytes(ByteBuf buf) {
    }

    @Override
    public void toBytes(ByteBuf buf) {
    }

}
