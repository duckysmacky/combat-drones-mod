package io.github.duckysmacky.combatdrones.common.network.toclient;


import io.github.duckysmacky.combatdrones.common.network.ModNetwork;
import io.github.duckysmacky.combatdrones.CombatDrones;
import io.netty.buffer.ByteBuf;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * Server to nearby clients: a one-off visual + sound effect the client builds itself, so it can scale particles and
 * pick near or distant sounds (with a speed-of-sound delay) per listener, which vanilla sound packets can't.
 */
public class EffectPacket implements IMessage {
    public enum Kind {
        /** Scale = blast power. Heard out to {@link #EXPLOSION_RANGE}. */
        EXPLOSION,
        /** A unit leaving the catapult; direction = launch heading. */
        LAUNCH,
        /** A cruise missile lifting off its pad: a blast heard out to {@link #EXPLOSION_RANGE}. */
        MISSILE_LIFTOFF,
        /** A cruise missile starting its dive: alarm and HUD alert for everyone it's sent to. */
        STRIKE_ALERT,
        /** An {@link #EXPLOSION} with no ground near it (a unit shot down): the distant boom of an air burst. */
        AIR_EXPLOSION,
        /** The gunship's cannon firing: its report, heard out to {@link #CANNON_RANGE}. */
        CANNON_SHOT,
        /** The gunship's howitzer firing: a heavy report heard out to {@link #HOWITZER_RANGE}. */
        HOWITZER_SHOT,
        /** A Pilot Detector's pulse; scale = its range. */
        SCAN,
        /** A vehicle fried by an EMP: arcs crawling over it and a zap; scale = the vehicle's size. */
        EMP_ZAP,
        /** An EMP Blast Gadget going off: the discharge flash, ring and crack; scale = the blast radius. */
        EMP_BLAST,
        /** A Stinger firing: the backblast behind the tube and the motor lighting ahead of it; direction = the shot's. */
        STINGER_LAUNCH,
        /** An EMP Gun firing: a flash and a burst of arcs at the emitter; direction = the shot's. */
        EMP_GUN_FIRE,
        /** A countermeasure flare pulse: pyrotechnic pop, cockpit thump, flash and smoke burst under the jet. */
        FLARE_PULSE
    }

    public static final double EXPLOSION_RANGE = 400;
    public static final double CANNON_RANGE = 192;
    public static final double HOWITZER_RANGE = 320;
    private static final double LAUNCH_RANGE = 96;

    private Kind kind;
    private Vec3d position;
    private Vec3d direction;
    private float scale;

    public EffectPacket() {
    }

    private EffectPacket(Kind kind, Vec3d position, Vec3d direction, float scale) {
        this.kind = kind;
        this.position = position;
        this.direction = direction;
        this.scale = scale;
    }

    public static void explosion(World world, double x, double y, double z, float power, boolean airBurst) {
        send(world, new EffectPacket(airBurst ? Kind.AIR_EXPLOSION : Kind.EXPLOSION, new Vec3d(x, y, z), Vec3d.ZERO, power), EXPLOSION_RANGE);
    }

    public static void launch(World world, Vec3d position, Vec3d direction) {
        send(world, new EffectPacket(Kind.LAUNCH, position, direction, 1), LAUNCH_RANGE);
    }

    public static void missileLiftoff(World world, Vec3d position) {
        send(world, new EffectPacket(Kind.MISSILE_LIFTOFF, position, new Vec3d(0, 1, 0), 1), EXPLOSION_RANGE);
    }

    /** A gun's report, which each client layers by distance (see {@code Effects}). */
    public static void gunShot(World world, Vec3d position, boolean howitzer) {
        send(world, new EffectPacket(howitzer ? Kind.HOWITZER_SHOT : Kind.CANNON_SHOT, position, Vec3d.ZERO, 1),
                howitzer ? HOWITZER_RANGE : CANNON_RANGE);
    }

    /** A Pilot Detector scan from {@code position}: the pulse, seen by everyone near enough to be caught by it. */
    public static void scan(World world, Vec3d position, double range) {
        send(world, new EffectPacket(Kind.SCAN, position, Vec3d.ZERO, (float) range), range + 32);
    }

    /** An EMP knocking out a vehicle of about {@code size} blocks. */
    public static void empZap(World world, Vec3d position, float size) {
        send(world, new EffectPacket(Kind.EMP_ZAP, position, Vec3d.ZERO, size), LAUNCH_RANGE);
    }

    /** An EMP blast going off with the given radius. */
    public static void empBlast(World world, Vec3d position, float radius) {
        send(world, new EffectPacket(Kind.EMP_BLAST, position, Vec3d.ZERO, radius), LAUNCH_RANGE);
    }

    /** A Stinger fired from {@code muzzle} along {@code direction}. */
    public static void stingerLaunch(World world, Vec3d muzzle, Vec3d direction) {
        send(world, new EffectPacket(Kind.STINGER_LAUNCH, muzzle, direction, 1), LAUNCH_RANGE);
    }

    /** An EMP Gun fired from {@code muzzle} along {@code direction}. */
    public static void empGunFire(World world, Vec3d muzzle, Vec3d direction) {
        send(world, new EffectPacket(Kind.EMP_GUN_FIRE, muzzle, direction, 1), LAUNCH_RANGE);
    }

    /** A countermeasure flare pulse fired from {@code dispenser} while flying along {@code heading}. */
    public static void flarePulse(World world, Vec3d dispenser, Vec3d heading) {
        send(world, new EffectPacket(Kind.FLARE_PULSE, dispenser, heading, 1), CANNON_RANGE);
    }

    /** To every player within {@code radius} of the strike point. */
    public static void strikeAlert(World world, Vec3d target, double radius) {
        if (radius > 0) {
            send(world, new EffectPacket(Kind.STRIKE_ALERT, target, Vec3d.ZERO, 1), radius);
        }
    }

    private static void send(World world, EffectPacket packet, double range) {
        ModNetwork.CHANNEL.sendToAllAround(packet, new NetworkRegistry.TargetPoint(world.provider.getDimension(),
                packet.position.x, packet.position.y, packet.position.z, range));
    }

    public Kind getKind() {
        return kind;
    }

    public Vec3d getPosition() {
        return position;
    }

    public Vec3d getDirection() {
        return direction;
    }

    public float getScale() {
        return scale;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        int ordinal = buf.readByte();
        kind = ordinal >= 0 && ordinal < Kind.values().length ? Kind.values()[ordinal] : Kind.EXPLOSION;
        position = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
        direction = new Vec3d(buf.readFloat(), buf.readFloat(), buf.readFloat());
        scale = buf.readFloat();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(kind.ordinal());
        buf.writeDouble(position.x);
        buf.writeDouble(position.y);
        buf.writeDouble(position.z);
        buf.writeFloat((float) direction.x);
        buf.writeFloat((float) direction.y);
        buf.writeFloat((float) direction.z);
        buf.writeFloat(scale);
    }

    public static class Handler implements IMessageHandler<EffectPacket, IMessage> {
        @Override
        public IMessage onMessage(EffectPacket message, MessageContext context) {
            FMLCommonHandler.instance().getWorldThread(context.netHandler).addScheduledTask(() -> CombatDrones.proxy.handleClientPacket(message));
            return null;
        }
    }
}
