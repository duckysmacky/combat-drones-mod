package io.github.duckysmacky.combatdrones.common.network.toclient;

import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.common.physics.FiberLine;
import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Server to a player near a drone's fiber: its {@link Header} and new nodes of it, that it came loose (and
 * where it was cut), or that it's gone.
 */
public class FiberPacket implements IMessage {
    public static final int NO_ENTITY = -1;
    public static final int NO_NODE = Integer.MIN_VALUE;

    private int fiberId;
    private boolean gone;
    private Header header = Header.LOOSE;
    private int cutNode = NO_NODE;
    /** Nodes by id. {@code laidAt} is minus the node's age, so the client can place it on its own clock. */
    private Map<Integer, FiberLine.Node> nodes = new HashMap<>();

    /**
     * The entities a fiber's ends run to (the drone, whoever holds the pilot's end), the ids of its end nodes and how far
     * it can be seen from.
     */
    public static final class Header {
        static final Header LOOSE = new Header(NO_ENTITY, NO_ENTITY, NO_NODE, NO_NODE, 0);

        public final int droneId;
        public final int anchorId;
        public final int firstNode;
        public final int lastNode;
        public final float viewRange;

        public Header(int droneId, int anchorId, int firstNode, int lastNode, float viewRange) {
            this.droneId = droneId;
            this.anchorId = anchorId;
            this.firstNode = firstNode;
            this.lastNode = lastNode;
            this.viewRange = viewRange;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Header)) {
                return false;
            }
            Header header = (Header) other;
            return droneId == header.droneId && anchorId == header.anchorId && firstNode == header.firstNode && lastNode == header.lastNode
                    && viewRange == header.viewRange;
        }

        @Override
        public int hashCode() {
            return (((droneId * 31 + anchorId) * 31 + firstNode) * 31 + lastNode) * 31 + Float.floatToIntBits(viewRange);
        }
    }

    public FiberPacket() {
    }

    private FiberPacket(int fiberId, boolean gone, Header header, int cutNode, Map<Integer, FiberLine.Node> nodes) {
        this.fiberId = fiberId;
        this.gone = gone;
        this.header = header;
        this.cutNode = cutNode;
        this.nodes = nodes;
    }

    public static FiberPacket nodes(int fiberId, Header header, Map<Integer, FiberLine.Node> nodes, long now) {
        Map<Integer, FiberLine.Node> aged = new HashMap<>();
        nodes.forEach((id, node) -> aged.put(id, new FiberLine.Node(node.x, node.y, node.z, node.restY, node.laidAt - now)));
        return new FiberPacket(fiberId, false, header, NO_NODE, aged);
    }

    public static FiberPacket loose(int fiberId, Header header, int cutNode) {
        return new FiberPacket(fiberId, false, header, cutNode, Collections.emptyMap());
    }

    public static FiberPacket gone(int fiberId) {
        return new FiberPacket(fiberId, true, Header.LOOSE, NO_NODE, Collections.emptyMap());
    }

    public int getFiberId() {
        return fiberId;
    }

    public boolean isGone() {
        return gone;
    }

    public Header getHeader() {
        return header;
    }

    /** The node to take out, or {@link #NO_NODE}. */
    public int getCutNode() {
        return cutNode;
    }

    public Map<Integer, FiberLine.Node> getNodes() {
        return nodes;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        fiberId = buf.readInt();
        gone = buf.readBoolean();
        header = new Header(buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readFloat());
        cutNode = buf.readInt();
        int count = ByteBufUtils.readVarInt(buf, 5);
        for (int read = 0; read < count; read++) {
            int id = buf.readInt();
            nodes.put(id, new FiberLine.Node(buf.readDouble(), buf.readFloat(), buf.readDouble(), buf.readFloat(), -buf.readInt()));
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(fiberId);
        buf.writeBoolean(gone);
        buf.writeInt(header.droneId);
        buf.writeInt(header.anchorId);
        buf.writeInt(header.firstNode);
        buf.writeInt(header.lastNode);
        buf.writeFloat(header.viewRange);
        buf.writeInt(cutNode);
        ByteBufUtils.writeVarInt(buf, nodes.size(), 5);
        nodes.forEach((id, node) -> {
            buf.writeInt(id);
            buf.writeDouble(node.x);
            buf.writeFloat((float) node.y);
            buf.writeDouble(node.z);
            buf.writeFloat((float) node.restY);
            buf.writeInt((int) Math.min(Integer.MAX_VALUE, -node.laidAt));
        });
    }

    public static class Handler implements IMessageHandler<FiberPacket, IMessage> {
        @Override
        public IMessage onMessage(FiberPacket message, MessageContext context) {
            FMLCommonHandler.instance().getWorldThread(context.netHandler).addScheduledTask(() -> CombatDrones.proxy.handleClientPacket(message));
            return null;
        }
    }
}
