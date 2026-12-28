package io.github.duckysmacky.combatdrones.common.physics;

import java.util.ArrayList;
import java.util.List;

/**
 * The glass fiber a fiber-optic drone pays out: a string of nodes from the pilot's end to the drone's. Both ends pay out
 * fiber as they move away, and a node is laid where an end was and sinks to the ground. It never reels back in, so
 * doubling back uses up fiber too. Nodes keep their id as more are laid at either end. No Minecraft dependency.
 */
public final class FiberLine {
    /** Blocks between nodes. */
    public static final double NODE_SPACING = 3;
    /** How fast a freshly laid node sinks, in blocks per tick. */
    private static final double SINK_SPEED = 0.15;
    /** Saved coordinates are fixed point, in 1/32 block. */
    private static final double SAVE_SCALE = 32;

    /** Finds what a node dropped at a point comes to rest on. */
    public interface Ground {
        double below(double x, double y, double z);
    }

    public static final class Node {
        public final double x;
        public final double y;
        public final double z;
        /** Height it comes to rest at, never above {@link #y}. */
        public final double restY;
        public final long laidAt;

        public Node(double x, double y, double z, double restY, long laidAt) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.restY = Math.min(y, restY);
            this.laidAt = laidAt;
        }

        /** Current height on its way down. */
        public double heightAt(double now) {
            return Math.max(restY, y - SINK_SPEED * Math.max(0, now - laidAt));
        }

        double distanceTo(double x, double y, double z) {
            return Math.sqrt((this.x - x) * (this.x - x) + (this.y - y) * (this.y - y) + (this.z - z) * (this.z - z));
        }
    }

    /** Pilot's end first. */
    private final List<Node> nodes = new ArrayList<>();
    private int firstId;
    private double laidLength;

    /** Starts with one node where the pilot plugged in. */
    public FiberLine(double x, double y, double z, long now, Ground ground) {
        nodes.add(new Node(x, y, z, ground.below(x, y, z), now));
    }

    private FiberLine() {
    }

    public List<Node> getNodes() {
        return nodes;
    }

    public int firstId() {
        return firstId;
    }

    public int lastId() {
        return firstId + nodes.size() - 1;
    }

    public Node node(int id) {
        return nodes.get(id - firstId);
    }

    public Node first() {
        return nodes.get(0);
    }

    private Node last() {
        return nodes.get(nodes.size() - 1);
    }

    /** Fiber off the spool with the drone at {@code drone} and the pilot's end held at {@code pilot} (null: lying loose). */
    public double usedAt(double[] drone, double[] pilot) {
        double used = laidLength + last().distanceTo(drone[0], drone[1], drone[2]);
        return pilot == null ? used : used + first().distanceTo(pilot[0], pilot[1], pilot[2]);
    }

    /** Lays nodes up to the drone, stopping once {@code maxLength} is off the spool. */
    public void extendTo(double x, double y, double z, double maxLength, long now, Ground ground) {
        while (laidLength < maxLength) {
            Node node = toward(last(), x, y, z, now, ground);
            if (node == null) {
                return;
            }
            nodes.add(node);
            laidLength += NODE_SPACING;
        }
    }

    /** Lays nodes at the pilot's end up to where it is held, stopping once {@code maxLength} is off the spool. */
    public void extendFrom(double x, double y, double z, double maxLength, long now, Ground ground) {
        while (laidLength < maxLength) {
            Node node = toward(first(), x, y, z, now, ground);
            if (node == null) {
                return;
            }
            nodes.add(0, node);
            firstId--;
            laidLength += NODE_SPACING;
        }
    }

    /** The pilot lets go of their end: a last node right where they hold it. */
    public void dropFirst(double x, double y, double z, long now, Ground ground) {
        double distance = first().distanceTo(x, y, z);
        if (distance > 0.01) {
            nodes.add(0, new Node(x, y, z, ground.below(x, y, z), now));
            firstId--;
            laidLength += distance;
        }
    }

    /** The next node from {@code from} toward a point, or null if the point is closer than a node's spacing. */
    private static Node toward(Node from, double x, double y, double z, long now, Ground ground) {
        double left = from.distanceTo(x, y, z);
        if (left < NODE_SPACING) {
            return null;
        }
        double step = NODE_SPACING / left;
        double nodeX = from.x + (x - from.x) * step;
        double nodeY = from.y + (y - from.y) * step;
        double nodeZ = from.z + (z - from.z) * step;
        return new Node(nodeX, nodeY, nodeZ, ground.below(nodeX, nodeY, nodeZ), now);
    }

    /**
     * Id of the node starting the first stretch that passes within {@code radius} of the line from {@code from} to
     * {@code to} ({x, y, z}), or {@code Integer.MIN_VALUE}. The stretch to the pilot's end ({@code pilot}, if held) counts as
     * the first node's, the one to the drone as the last's.
     */
    public int touching(double[] from, double[] to, double radius, double[] drone, double[] pilot, double now) {
        if (pilot != null && segmentDistance(from, to, pilot, pointOf(0, now)) <= radius) {
            return firstId;
        }
        for (int index = 0; index < nodes.size(); index++) {
            double[] start = pointOf(index, now);
            double[] end = index + 1 < nodes.size() ? pointOf(index + 1, now) : drone;
            if (segmentDistance(from, to, start, end) <= radius) {
                return firstId + index;
            }
        }
        return Integer.MIN_VALUE;
    }

    private double[] pointOf(int index, double now) {
        Node node = nodes.get(index);
        return new double[]{node.x, node.heightAt(now), node.z};
    }

    /** {x, y, z, restY} of every node, for saving. */
    public int[] save() {
        int[] saved = new int[nodes.size() * 4];
        for (int index = 0; index < nodes.size(); index++) {
            Node node = nodes.get(index);
            saved[index * 4] = (int) Math.round(node.x * SAVE_SCALE);
            saved[index * 4 + 1] = (int) Math.round(node.y * SAVE_SCALE);
            saved[index * 4 + 2] = (int) Math.round(node.z * SAVE_SCALE);
            saved[index * 4 + 3] = (int) Math.round(node.restY * SAVE_SCALE);
        }
        return saved;
    }

    /** Reads {@link #save} back, or null if there is no whole node in it. */
    public static FiberLine load(int[] saved) {
        if (saved.length < 4) {
            return null;
        }
        FiberLine line = new FiberLine();
        for (int index = 0; index + 3 < saved.length; index += 4) {
            Node node = new Node(saved[index] / SAVE_SCALE, saved[index + 1] / SAVE_SCALE, saved[index + 2] / SAVE_SCALE,
                    saved[index + 3] / SAVE_SCALE, 0);
            if (!line.nodes.isEmpty()) {
                line.laidLength += line.last().distanceTo(node.x, node.y, node.z);
            }
            line.nodes.add(node);
        }
        return line;
    }

    /** Shortest distance between the segments a-b and c-d. A zero-length segment counts as a point. */
    static double segmentDistance(double[] a, double[] b, double[] c, double[] d) {
        double[] u = minus(b, a);
        double[] v = minus(d, c);
        double[] w = minus(a, c);
        double uu = dot(u, u);
        double vv = dot(v, v);
        double uv = dot(u, v);
        double uw = dot(u, w);
        double vw = dot(v, w);
        double denominator = uu * vv - uv * uv;

        double s = denominator > 1e-9 ? clamp((uv * vw - vv * uw) / denominator) : 0;
        double t = vv > 1e-9 ? clamp((uv * s + vw) / vv) : 0;
        s = uu > 1e-9 ? clamp((uv * t - uw) / uu) : 0;

        double x = w[0] + s * u[0] - t * v[0];
        double y = w[1] + s * u[1] - t * v[1];
        double z = w[2] + s * u[2] - t * v[2];
        return Math.sqrt(x * x + y * y + z * z);
    }

    private static double[] minus(double[] a, double[] b) {
        return new double[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]};
    }

    private static double dot(double[] a, double[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }
}
