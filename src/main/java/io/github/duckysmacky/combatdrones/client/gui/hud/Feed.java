package io.github.duckysmacky.combatdrones.client.gui.hud;

import io.github.duckysmacky.combatdrones.common.data.VehicleType;

/**
 * What a vehicle's camera feed looks like to whoever is flying or watching it: the OSD layout and the picture grade.
 * Chosen directly from {@code traits.hud} in the vehicle JSON.
 */
public enum Feed {
    /** Racers: analog FPV goggles. Betaflight-style OSD, a warm, slightly bulged picture with scanlines. */
    ANALOG("analog"),
    /** DJI Drone: a clean digital link. Status pills and a gimbal scale, no grade. */
    DIGITAL(null),
    /** Light munition: a monochrome electro-optical seeker with a target gate. */
    SEEKER("seeker"),
    /** Heavy munition: a cheap, noisy nose camera with a dive gate. */
    NOSECAM("nosecam"),
    /** Standard green flight instruments. */
    FLIGHT(null),
    STRIKER(null),
    SPITFIRE(null),
    UAV_FLIGHT(null),
    /** Viper fighter jet: green military HUD with air-to-air / SEAD seeker ring, weapon selector and flare counter. */
    FIGHTER(null),
    /** Standard flight instruments with a drop bay. */
    BOMBER(null),
    STEALTH(null),
    CARGO(null),
    /** Stealth Bomber's bombsight: a monochrome look straight down with a drift line and range ladder. */
    BOMBSIGHT("seeker"),
    /** Gunship in Gunnery mode: a white-hot turret sight with fire-control symbology. */
    GUNNER("flir"),
    /** Gunship in Flight mode: a cockpit/optical flight feed with its own grade. */
    GUNSHIP_FLIGHT("gunship_flight"),
    /** Recon UAV: a surveillance feed with data bars. */
    RECON("recon"),
    /** Cruise missile: the terminal seeker, a cone reticle and the impact countdown. */
    MISSILE("seeker");

    /** Post shader name under {@code shaders/post/}, or null for an ungraded picture. */
    public final String shader;

    Feed(String shader) {
        this.shader = shader;
    }

    public static Feed of(VehicleType type) {
        return of(type, false);
    }

    public static Feed of(VehicleType type, boolean focus) {
        VehicleType.Hud hud = type.getHud();
        String name = focus && hud.focus != null ? hud.focus : hud.flight;
        return Feed.valueOf(name);
    }
}
