package io.github.duckysmacky.combatdrones.common.config;

/** Client-only options under {@code [client]}. Ignored by dedicated servers. */
public final class ClientConfig {
    static final String CLIENT_COMMENT = "Options for your own client only. Apply edits with /combat_drones reload_client_config "
            + "(an op's config_reload also reloads everyone's).";

    public static boolean invertMousePitch = false;
    public static double staticIntensity = 1.0;
    public static double planeMouseSensitivity = 1.0;
    public static int maxEngineVoices = 4;
    public static int maxProjectileSounds = 6;
    public static int maxLockWarnings = 3;

    private ClientConfig() {
    }

    static void load(ConfigHelper.Defaults defaults) {
        invertMousePitch = defaults.get("client.invertMousePitch",
                (Boolean) ModConfig.compiledDefault(ClientConfig.class, "invertMousePitch"),
                "Invert vertical mouse movement when flying a drone in FPV.");
        planeMouseSensitivity = defaults.number("client.planeMouseSensitivity",
                (Double) ModConfig.compiledDefault(ClientConfig.class, "planeMouseSensitivity"), 0.1, 5,
                "Mouse sensitivity when flying a ramp unit by hand (1 = default).");
        staticIntensity = defaults.number("client.staticIntensity",
                (Double) ModConfig.compiledDefault(ClientConfig.class, "staticIntensity"), 0, 1,
                "Strength of the analog-goggle static while flying (0 = off). Also scales gunner CRT lines.");
        maxEngineVoices = (int) defaults.number("client.maxEngineVoices",
                (Integer) ModConfig.compiledDefault(ClientConfig.class, "maxEngineVoices"), 1, 32,
                "How many drone/plane engines you hear at once: the nearest ones in earshot.");
        maxProjectileSounds = (int) defaults.number("client.maxProjectileSounds",
                (Integer) ModConfig.compiledDefault(ClientConfig.class, "maxProjectileSounds"), 1, 32,
                "How many rockets, shells and bombs in flight you hear at once: the nearest ones in earshot.");
        maxLockWarnings = (int) defaults.number("client.maxLockWarnings",
                (Integer) ModConfig.compiledDefault(ClientConfig.class, "maxLockWarnings"), 1, 10,
                "How many lock-on warning banners stack down the top of the screen at once.");
    }

    static void addComments(ConfigHelper.Defaults defaults) {
        defaults.comment("client", CLIENT_COMMENT);
    }
}
