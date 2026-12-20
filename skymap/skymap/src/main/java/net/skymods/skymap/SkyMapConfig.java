package net.skymods.skymap;

import net.minecraftforge.common.ForgeConfigSpec;

public final class SkyMapConfig {
    private SkyMapConfig() {}

    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue ENABLED;
    public static final ForgeConfigSpec.BooleanValue WEB_ENABLED;
    public static final ForgeConfigSpec.BooleanValue INGAME;
    public static final ForgeConfigSpec.ConfigValue<String> BIND;
    public static final ForgeConfigSpec.IntValue PORT;
    public static final ForgeConfigSpec.IntValue RENDER_RADIUS;
    public static final ForgeConfigSpec.BooleanValue SHOW_PLAYERS;
    public static final ForgeConfigSpec.BooleanValue SHOW_ATC;
    public static final ForgeConfigSpec.BooleanValue SHOW_AIRCRAFT;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> AIRCRAFT_FILTERS;
    public static final ForgeConfigSpec.BooleanValue RIDDEN_MODDED;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        ENABLED = b.comment("Active le serveur web de la carte").define("enabled", true);
        WEB_ENABLED = b.comment("Serveur web (navigateur)").define("webEnabled", true);
        INGAME = b.comment("Autorise la carte en jeu (touche O) pour les joueurs qui ont le mod").define("inGameMap", true);
        BIND = b.comment("Adresse d'écoute (0.0.0.0 = toutes les interfaces, 127.0.0.1 = local uniquement)")
                .define("bindAddress", "0.0.0.0");
        PORT = b.comment("Port HTTP de la carte (à ouvrir dans le pare-feu)").defineInRange("port", 8100, 1024, 65535);
        RENDER_RADIUS = b.comment("Rayon (en chunks) rafraîchi autour de chaque joueur toutes les 2 s")
                .defineInRange("renderRadius", 5, 1, 16);
        SHOW_PLAYERS = b.comment("Affiche la position des joueurs sur la carte").define("showPlayers", true);
        SHOW_ATC = b.comment("Affiche pistes et balises de SkyATC (si installé)").define("showAtc", true);
        SHOW_AIRCRAFT = b.comment("Affiche les avions/véhicules en direct (entités de mods d'aviation)").define("showAircraft", true);
        AIRCRAFT_FILTERS = b.comment("Entités à afficher comme aéronefs : un modid (ex. \"ifs\") ou un id complet (ex. \"ifs:plane\"). Utilise /skymap entities pour trouver les ids.")
                .defineListAllowEmpty("aircraftEntities",
                        java.util.List.of("ifs", "immersive_flight_simulator", "immersive_vehicles", "immersivevehicles", "mts"),
                        o -> o instanceof String);
        RIDDEN_MODDED = b.comment("Affiche aussi toute entité de mod (non vanilla) pilotée par un joueur, même si elle n'est pas dans la liste")
                .define("showRiddenModdedEntities", true);
        SPEC = b.build();
    }
}
