package io.github.duckysmacky.combatdrones.common.physics;

/**
 * Flies a {@link Route} by turning flight state into {@link FixedWingFlight.Controls}: banks toward the next waypoint,
 * pitches toward its altitude (never below the terrain floor it's given) and holds the leg's speed. Once the
 * waypoints are done it carries out the route's terminal action: orbit the last waypoint (loiter), fly the route
 * again (loop), fly straight on (continue), dive onto a point (dive / destroy), or fly back and land on its runway
 * (return, {@link RunwayOps}). Pure; the entity supplies terrain, fuel and the runway in a {@link Situation}.
 */
public final class RouteAutopilot {
    static final double BANK_GAIN = 1.5;
    static final double DIVE_BANK_GAIN = 4.0;
    static final double PITCH_GAIN = 2.0;
    static final double MAX_CLIMB_PITCH = 20.0;

    /** Degrees of extra turn toward (or away from) the orbit centre per orbit radius of error. */
    static final double ORBIT_CORRECTION_DEG = 60.0;
    /** A strike pushes over into its dive once the target sits this far below the horizon. */
    static final double DIVE_START_DEG = 25.0;
    /** A strike only extends (flies straight out to come round again) once the target is this far off the nose. */
    static final double EXTEND_BEARING_DEG = 90.0;
    /** The dive only starts with the target within this many degrees of the nose. */
    static final double DIVE_ALIGN_DEG = 15.0;
    /** Height above the target a strike climbs to while extending for another pass. */
    static final double REATTACK_HEIGHT = 30.0;
    /** Speed share flown while lining up a strike: slower turns tighter; the dive itself goes in at full power. */
    static final double STRIKE_APPROACH_SPEED = Route.Speed.MEDIUM.fraction;
    /** A pursuit dives straight down the line of sight once the target is within this many degrees of the nose. */
    static final double PURSUIT_ALIGN_DEG = 20.0;
    /** A pursuit only dives on a target at least this much shallower than the steepest dive. */
    static final double PURSUIT_DIVE_MARGIN_DEG = 5.0;
    /** Speed share a pursuit slows to while turning in: turn radius grows with the square of speed. */
    static final double PURSUIT_TURN_SPEED = 0.55;
    /** Steepest descent while turning in, so a target too steep to dive on is spiralled down to instead of looped. */
    static final double PURSUIT_SPIRAL_PITCH = 35.0;
    /** Returning units come down from their return height this close to the approach fix. */
    static final double LANDING_RADIUS = 48.0;
    /** Height above the runway a returning unit cruises at before the approach. */
    static final double RETURN_HEIGHT = 30.0;

    public enum Phase { ROUTE, LOITER, STRIKE, RETURN, LAND }

    /** What the unit knows about its surroundings this tick. */
    public static final class Situation {
        /** Launch altitude; waypoint altitudes are relative to it. */
        final double originY;
        /** Lowest absolute altitude allowed right now (terrain ahead plus clearance); ignored when diving or landing. */
        final double minSafeY;
        /** False means the engine is dead and the plane glides. */
        final boolean hasFuel;
        final double fuelFraction;
        /** Below this fuel fraction a loitering unit stops circling: warheads dive, everything else heads home. */
        final double lowFuelFraction;
        /** True for units with a warhead that goes off on impact (loitering munitions). */
        final boolean warhead;
        /** Ground height under the last waypoint (Dive aims here); NaN if unknown, then the launch altitude is used. */
        final double strikeGroundY;
        /** Where Return lands; null if it has none, then Return loiters instead. */
        final Route.Runway runway;
        /** False while the runway is taken by another plane or gone: Return circles over it. */
        final boolean runwayFree;
        /** Optional fixed speed fraction (0..1) overriding waypoint speeds when > 0 (Gunship Gunnery mode). */
        final double fixedSpeedFraction;

        public Situation(double originY, double minSafeY, boolean hasFuel, double fuelFraction, double lowFuelFraction, boolean warhead,
                         double strikeGroundY, Route.Runway runway, boolean runwayFree) {
            this(originY, minSafeY, hasFuel, fuelFraction, lowFuelFraction, warhead, strikeGroundY, runway, runwayFree, 0);
        }

        public Situation(double originY, double minSafeY, boolean hasFuel, double fuelFraction, double lowFuelFraction, boolean warhead,
                         double strikeGroundY, Route.Runway runway, boolean runwayFree, double fixedSpeedFraction) {
            this.originY = originY;
            this.minSafeY = minSafeY;
            this.hasFuel = hasFuel;
            this.fuelFraction = fuelFraction;
            this.lowFuelFraction = lowFuelFraction;
            this.warhead = warhead;
            this.strikeGroundY = strikeGroundY;
            this.runway = runway;
            this.runwayFree = runwayFree;
            this.fixedSpeedFraction = fixedSpeedFraction;
        }

        /** Plenty of fuel, no runway and no known ground: just flying the route. */
        static Situation basic(double originY, double minSafeY, boolean hasFuel) {
            return new Situation(originY, minSafeY, hasFuel, 1, 0, false, Double.NaN, null, false);
        }

        boolean hasHome() {
            return runway != null;
        }
    }

    /** Controls for this tick, the waypoint index to aim at next (== route size once done) and the current phase. */
    public static final class Command {
        public final FixedWingFlight.Controls controls;
        public final int waypointIndex;
        public final Phase phase;

        Command(FixedWingFlight.Controls controls, int waypointIndex, Phase phase) {
            this.controls = controls;
            this.waypointIndex = waypointIndex;
            this.phase = phase;
        }
    }

    private RouteAutopilot() {
    }

    /** Route flight without terminal-action context (no home, full fuel). */
    public static Command guide(FixedWingFlight.State state, Route route, int waypointIndex, double originY, double minSafeY,
                                FixedWingFlight.Params params, boolean hasFuel) {
        return guide(state, route, waypointIndex, Situation.basic(originY, minSafeY, hasFuel), params);
    }

    public static Command guide(FixedWingFlight.State state, Route route, int waypointIndex, Situation situation, FixedWingFlight.Params params) {
        if (route.size() == 0) {
            return route.getTerminal() == Route.TerminalAction.RETURN ? returnToRunway(state, situation, params, waypointIndex)
                    : new Command(hold(state, situation, params), waypointIndex, Phase.ROUTE);
        }
        int index = Math.min(waypointIndex, route.size());
        boolean lowFuel = situation.fuelFraction < situation.lowFuelFraction;
        // A circuit never finishes by itself and a lap can outlast the reserve: leave it as soon as fuel runs low
        if (lowFuel && route.isCircuit() && situation.hasHome()) {
            return returnHome(state, situation, params, index);
        }
        if (index < route.size()) {
            Route.Waypoint next = route.get(index);
            if (Math.hypot(next.x - state.position.x, next.z - state.position.z) < acceptRadius(state.speed)) {
                index++;
            }
        }
        // With fuel low and no runway, a circuit ends with its lap and circles the last waypoint
        if (index >= route.size() && route.isCircuit() && !lowFuel) {
            index = 0;
        }
        if (index < route.size()) {
            Route.Waypoint target = route.get(index);
            double bank = insideTurn(state, target, params) ? 0 : bankToward(state, bearing(state, target.x, target.z));
            double targetY = Math.max(situation.originY + target.altitude, situation.minSafeY);
            double speed = situation.fixedSpeedFraction > 0 ? situation.fixedSpeedFraction : target.speed.fraction;
            return new Command(controls(state, bank, targetY, speed, params, situation.hasFuel), index, Phase.ROUTE);
        }

        Route.Waypoint last = route.get(route.size() - 1);
        double groundY = Double.isNaN(situation.strikeGroundY) ? situation.originY : situation.strikeGroundY;
        switch (route.getTerminal()) {
            case DIVE:
                return new Command(strike(state, last.x, groundY, last.z, situation.minSafeY, params, situation.hasFuel), index, Phase.STRIKE);
            case DESTROY: {
                Route.Target target = route.getTarget();
                FixedWingFlight.Controls controls = target != null && !Double.isNaN(target.y)
                        ? strike(state, target.x, target.y, target.z, situation.minSafeY, params, situation.hasFuel)
                        : strike(state, last.x, groundY, last.z, situation.minSafeY, params, situation.hasFuel);
                return new Command(controls, index, Phase.STRIKE);
            }
            case RETURN:
                if (situation.hasHome()) {
                    return returnHome(state, situation, params, index);
                }
                break;
            default:
                // LOITER, CONTINUE or a finished LOOP: carry on, until fuel runs low / without a home to go to
                if (lowFuel && situation.warhead) {
                    return new Command(strike(state, last.x, groundY, last.z, situation.minSafeY, params, situation.hasFuel), index, Phase.STRIKE);
                }
                if (lowFuel && situation.hasHome()) {
                    return returnHome(state, situation, params, index);
                }
                break;
        }
        if (route.getTerminal() == Route.TerminalAction.CONTINUE) {
            return new Command(flyOn(state, last, situation, params), index, Phase.ROUTE);
        }
        return new Command(orbit(state, route, last, situation, params), index, Phase.LOITER);
    }

    /** Radius of the tightest turn at its current speed. */
    private static double turnRadius(FixedWingFlight.State state, FixedWingFlight.Params params) {
        return state.speed * state.speed
                / (FixedWingFlight.TURN_GRAVITY * params.agility * Math.tan(Math.toRadians(FixedWingFlight.MAX_BANK_DEG)));
    }

    /** Too tight to turn onto: turning toward {@code target} would circle it forever, so it has to fly on straight first. */
    private static boolean insideTurn(FixedWingFlight.State state, Route.Waypoint target, FixedWingFlight.Params params) {
        double radius = turnRadius(state, params);
        double side = Math.signum(FixedWingFlight.wrap(bearing(state, target.x, target.z) - state.heading));
        double towardCentre = Math.toRadians(state.heading + 90 * side);
        double centreX = state.position.x - Math.sin(towardCentre) * radius;
        double centreZ = state.position.z + Math.cos(towardCentre) * radius;
        return Math.hypot(target.x - centreX, target.z - centreZ) < radius;
    }

    /** Wings level on whatever heading it has, at the last waypoint's height and speed. */
    private static FixedWingFlight.Controls flyOn(FixedWingFlight.State state, Route.Waypoint last, Situation situation,
                                                  FixedWingFlight.Params params) {
        double targetY = Math.max(situation.originY + last.altitude, situation.minSafeY);
        double speed = situation.fixedSpeedFraction > 0 ? situation.fixedSpeedFraction : last.speed.fraction;
        return controls(state, 0, targetY, speed, params, situation.hasFuel);
    }

    /** Circle the last waypoint clockwise, steering in or out to hold the route's loiter radius. */
    private static FixedWingFlight.Controls orbit(FixedWingFlight.State state, Route route, Route.Waypoint center, Situation situation,
                                                  FixedWingFlight.Params params) {
        double distance = Math.hypot(center.x - state.position.x, center.z - state.position.z);
        double radius = route.getLoiterRadius();
        double correction = FixedWingFlight.clamp((distance - radius) / radius * ORBIT_CORRECTION_DEG, 70);
        double bank = bankToward(state, bearing(state, center.x, center.z) - 90 + correction);
        double targetY = Math.max(situation.originY + center.altitude, situation.minSafeY);
        double speed = situation.fixedSpeedFraction > 0 ? situation.fixedSpeedFraction : center.speed.fraction;
        return controls(state, bank, targetY, speed, params, situation.hasFuel);
    }

    /**
     * Builds a clockwise loiter route tangent to the aircraft's current position, heading, speed and height.
     * The orbit centre sits to starboard (+90 degrees) so the aircraft enters the orbit smoothly without turning back.
     */
    public static Route createLoiterRoute(FixedWingFlight.State state, double originY, double defaultRadius,
                                          FixedWingFlight.Params params, Route.Runway runway) {
        double turnRadius = turnRadius(state, params);
        double radius = Math.max(defaultRadius, turnRadius * 1.5);
        double starboard = Math.toRadians(state.heading + 90.0);
        double centerX = state.position.x - Math.sin(starboard) * radius;
        double centerZ = state.position.z + Math.cos(starboard) * radius;
        double altitude = state.position.y - originY;
        Route.Waypoint center = new Route.Waypoint(centerX, centerZ, altitude, Route.Speed.MEDIUM);
        return new Route(java.util.Collections.singletonList(center), Route.TerminalAction.LOITER, radius, null, runway);
    }

    /**
     * Fly onto a fixed point and hit it: hold altitude (above the terrain floor) on the approach, push over into a dive
     * once the target is {@link #DIVE_START_DEG} below the horizon and lined up on the nose, and follow the line of
     * sight down at full power. If it isn't lined up, it first extends out (far enough to turn back in a straight line)
     * and comes round for another pass. Designated points use {@link #pursue} instead.
     */
    public static FixedWingFlight.Controls strike(FixedWingFlight.State state, double targetX, double targetY, double targetZ, double minSafeY,
                                                  FixedWingFlight.Params params, boolean hasFuel) {
        double bearing = bearing(state, targetX, targetZ);
        double bank = bankToward(state, bearing);
        double horizontal = Math.hypot(targetX - state.position.x, targetZ - state.position.z);
        double lineOfSight = Math.toDegrees(Math.atan2(state.position.y - targetY, horizontal)); // positive = below the horizon
        double headingError = Math.abs(FixedWingFlight.wrap(bearing - state.heading));
        boolean linedUp = headingError <= DIVE_ALIGN_DEG || horizontal <= 3;
        // Target behind it and too close to come round in time (inside the dive cone plus a turn's width): fly straight
        // out first, climbing. Turning now would just circle it. Anything less far off the nose: keep turning in.
        double coneDistance = Math.max(0, state.position.y - targetY) / Math.tan(Math.toRadians(DIVE_START_DEG));
        double turnDiameter = 2 * turnRadius(state, params);
        // The nose can't come down to the line of sight before it's over the target (lined up too late, too close)
        double catchUpTicks = Math.max(0, lineOfSight - state.pitch) / (FixedWingFlight.PITCH_RATE_DEG * params.agility);
        boolean tooSteep = lineOfSight >= DIVE_START_DEG && horizontal > 3 && state.speed * catchUpTicks > horizontal;
        if ((headingError > EXTEND_BEARING_DEG || tooSteep) && horizontal < coneDistance + turnDiameter) {
            return controls(state, 0, Math.max(targetY + REATTACK_HEIGHT, minSafeY), STRIKE_APPROACH_SPEED, params, hasFuel);
        }
        if (lineOfSight < DIVE_START_DEG || !linedUp) {
            // Approach: turn toward the target at height until it's on the nose and inside the dive cone
            return controls(state, bank, Math.max(state.position.y, minSafeY), STRIKE_APPROACH_SPEED, params, hasFuel);
        }
        // In the dive, steer harder: small heading errors become misses once the point is close
        bank = FixedWingFlight.clamp(FixedWingFlight.wrap(bearing - state.heading) * DIVE_BANK_GAIN, FixedWingFlight.MAX_BANK_DEG);
        // Lead the line of sight slightly so the nose doesn't trail behind it as it steepens
        double pitch = Math.max(-FixedWingFlight.MAX_PITCH_DEG, Math.min(FixedWingFlight.MAX_DIVE_PITCH_DEG,
                lineOfSight + (lineOfSight - state.pitch) * 0.5));
        return new FixedWingFlight.Controls(bank, pitch, hasFuel ? 1 : 0, hasFuel);
    }

    /**
     * Go straight for a point picked from the camera (click-designate). Unlike {@link #strike} it never climbs or
     * holds height to line up a dive: it turns in right away, slowed for a tight turn, descending toward the target
     * along the line of sight (never below it, nor below the terrain floor) at most {@link #PURSUIT_SPIRAL_PITCH}
     * steep, and once the target is on the nose and shallow enough it dives down the line of sight at full power. Only
     * a target behind it or too steep to dive on, and too close to come round onto, makes it fly on straight first,
     * and only as far as that low, slow turn needs.
     */
    public static FixedWingFlight.Controls pursue(FixedWingFlight.State state, double targetX, double targetY, double targetZ, double minSafeY,
                                                  FixedWingFlight.Params params, boolean hasFuel) {
        double bearingError = FixedWingFlight.wrap(bearing(state, targetX, targetZ) - state.heading);
        double horizontal = Math.hypot(targetX - state.position.x, targetZ - state.position.z);
        double lineOfSight = Math.toDegrees(Math.atan2(state.position.y - targetY, horizontal)); // positive = below the horizon
        // Steeper than the airframe can dive: overshoot and come round lower rather than miss short of it
        boolean reachable = lineOfSight <= FixedWingFlight.MAX_DIVE_PITCH_DEG - PURSUIT_DIVE_MARGIN_DEG;
        if (Math.abs(bearingError) <= PURSUIT_ALIGN_DEG && reachable) {
            double bank = FixedWingFlight.clamp(bearingError * DIVE_BANK_GAIN, FixedWingFlight.MAX_BANK_DEG);
            double pitch = Math.max(-FixedWingFlight.MAX_PITCH_DEG, Math.min(FixedWingFlight.MAX_DIVE_PITCH_DEG,
                    lineOfSight + (lineOfSight - state.pitch) * 0.5));
            return new FixedWingFlight.Controls(bank, pitch, hasFuel ? 1 : 0, hasFuel);
        }
        // Too close to come round onto it (behind, or too steep): straight on for just that far, still descending
        double steepest = Math.toRadians(FixedWingFlight.MAX_DIVE_PITCH_DEG - PURSUIT_DIVE_MARGIN_DEG);
        double coneDistance = Math.max(0, state.position.y - targetY) / Math.tan(steepest);
        double turnDiameter = 2 * turnRadius(state, params);
        boolean comeRound = (Math.abs(bearingError) > EXTEND_BEARING_DEG || !reachable) && horizontal < coneDistance + turnDiameter;
        double bank = comeRound ? 0 : FixedWingFlight.clamp(bearingError * BANK_GAIN, FixedWingFlight.MAX_BANK_DEG);
        double pitch = Math.max(-MAX_CLIMB_PITCH, Math.min(PURSUIT_SPIRAL_PITCH, lineOfSight));
        pitch = Math.min(pitch, (state.position.y - minSafeY) * PITCH_GAIN);
        double throttle = Math.max(0, Math.min(1, PURSUIT_TURN_SPEED * PURSUIT_TURN_SPEED
                + (params.maxSpeed * PURSUIT_TURN_SPEED - state.speed) * 5));
        return new FixedWingFlight.Controls(bank, pitch, hasFuel ? throttle : 0, hasFuel);
    }

    /** Fly back to the runway and land on it. */
    private static Command returnHome(FixedWingFlight.State state, Situation situation, FixedWingFlight.Params params, int index) {
        return RunwayOps.approach(state, situation.runway, situation.runwayFree, situation.minSafeY, params, situation.hasFuel, index);
    }

    /** "Return to runway": the route set aside, straight back to land (straight and level if it has no runway). */
    public static Command returnToRunway(FixedWingFlight.State state, Situation situation, FixedWingFlight.Params params, int index) {
        return situation.hasHome() ? returnHome(state, situation, params, index) : new Command(hold(state, situation, params), index, Phase.ROUTE);
    }

    /** A steady bank keeps an unplanned plane nearby without adding a route point. */
    public static Command circle(FixedWingFlight.State state, Situation situation, FixedWingFlight.Params params) {
        if (situation.hasHome() && situation.fuelFraction < situation.lowFuelFraction) {
            return returnHome(state, situation, params, 0);
        }
        double speed = situation.fixedSpeedFraction > 0 ? situation.fixedSpeedFraction : Route.Speed.MEDIUM.fraction;
        double height = Math.max(state.position.y, situation.minSafeY);
        return new Command(controls(state, 30, height, speed, params, situation.hasFuel), 0, Phase.LOITER);
    }

    /** No route: fly straight and level (above the floor). */
    private static FixedWingFlight.Controls hold(FixedWingFlight.State state, Situation situation, FixedWingFlight.Params params) {
        return controls(state, 0, Math.max(state.position.y, situation.minSafeY), Route.Speed.FAST.fraction, params, situation.hasFuel);
    }

    /** How close (blocks, along the ground) a unit flying at {@code speed} comes to a waypoint before it counts as passed. */
    public static double acceptRadius(double speed) {
        return Math.max(6, 8 * speed);
    }

    /** Carpet run: straight on along a fixed heading at a waypoint's height and speed. */
    public static FixedWingFlight.Controls holdCourse(FixedWingFlight.State state, double heading, double targetY, double speedFraction,
                                                      FixedWingFlight.Params params, boolean hasFuel) {
        return controls(state, bankToward(state, heading), targetY, speedFraction, params, hasFuel);
    }

    /**
     * Bomb run: wings toward a fixed heading and nose toward a fixed altitude, at whatever throttle the pilot left set.
     */
    public static FixedWingFlight.Controls holdHeading(FixedWingFlight.State state, double heading, double targetY, double throttle, boolean hasFuel) {
        double bank = bankToward(state, heading);
        if (!hasFuel) {
            return new FixedWingFlight.Controls(bank, FixedWingFlight.GLIDE_PITCH_DEG, 0, false);
        }
        double pitch = FixedWingFlight.clamp(-(targetY - state.position.y) * PITCH_GAIN, MAX_CLIMB_PITCH);
        return new FixedWingFlight.Controls(bank, pitch, throttle, true);
    }

    static double bankToward(FixedWingFlight.State state, double desiredHeading) {
        return FixedWingFlight.clamp(FixedWingFlight.wrap(desiredHeading - state.heading) * BANK_GAIN, FixedWingFlight.MAX_BANK_DEG);
    }

    static FixedWingFlight.Controls controls(FixedWingFlight.State state, double bank, double targetY, double speedFraction,
                                                     FixedWingFlight.Params params, boolean hasFuel) {
        if (!hasFuel) {
            return new FixedWingFlight.Controls(bank, FixedWingFlight.GLIDE_PITCH_DEG, 0, false);
        }
        // Nose up (negative pitch) when below the target altitude
        double pitch = FixedWingFlight.clamp(-(targetY - state.position.y) * PITCH_GAIN, MAX_CLIMB_PITCH);
        double cruise = params.maxSpeed * speedFraction;
        double climbBoost = Math.max(0, -pitch) / MAX_CLIMB_PITCH * 0.3;
        // Feed-forward: the throttle that exactly balances drag at the target speed, plus a correction toward it
        double balance = speedFraction * speedFraction;
        double throttle = Math.max(0, Math.min(1, balance + (cruise - state.speed) * 5 + climbBoost));
        return new FixedWingFlight.Controls(bank, pitch, throttle, true);
    }

    /** Vanilla yaw pointing from the plane toward (x, z). */
    static double bearing(FixedWingFlight.State state, double x, double z) {
        return Math.toDegrees(Math.atan2(-(x - state.position.x), z - state.position.z));
    }
}
