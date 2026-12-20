package net.skymods.skymap;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.minecraft.server.MinecraftServer;

/**
 * Point d'entrée des transports en commun (métros, trains) pour la carte.
 *
 * Format attendu par la carte (web et en jeu) :
 * {
 *   "lines":    [{"name","dim","color","points":[[x,z],...]}],
 *   "stations": [{"name","dim","x","z","color"}],
 *   "trains":   [{"id","name","line","dim","x","z","heading","speedKmh","color"}]
 * }
 * "color" = entier RGB ou chaîne "#rrggbb"; "dim" = clé de dimension (ex. minecraft_overworld).
 *
 * TODO : remplir ces tableaux à partir des données du mod de transport (Minecraft Transit Railway).
 * Les trains de MTR ne sont pas des entités : il faut lire ses données serveur (réseau, dépôts, trains en
 * circulation), ce qui nécessite le jar / les sources de la version exacte installée.
 */
public final class TransitBridge {
    private TransitBridge() {}

    public static JsonObject collect(MinecraftServer server) {
        JsonObject o = new JsonObject();
        o.add("lines", new JsonArray());
        o.add("stations", new JsonArray());
        o.add("trains", new JsonArray());
        return o;
    }
}
