package net.skymods.skymap.client;

import java.nio.charset.StandardCharsets;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.world.level.Level;

/** Réceptions réseau côté client + petits utilitaires JSON. */
public final class ClientHooks {
    private ClientHooks() {}

    public static volatile JsonObject state = new JsonObject();
    public static volatile long stateTime = 0;

    public static void onTile(String dim, int n, int tx, int tz, byte[] png) {
        TileCache.onTile(dim, n, tx, tz, png);
    }

    public static void onState(byte[] json) {
        try {
            JsonElement e = JsonParser.parseString(new String(json, StandardCharsets.UTF_8));
            if (e.isJsonObject()) {
                state = e.getAsJsonObject();
                stateTime = System.currentTimeMillis();
            }
        } catch (Exception ignored) {
            // JSON invalide : on garde l'ancien état
        }
    }

    public static String dimKey(Level l) {
        return l.dimension().location().toString().replaceAll("[^a-zA-Z0-9_.-]", "_");
    }

    public static JsonArray arr(JsonObject o, String k) {
        JsonElement e = o.get(k);
        return e != null && e.isJsonArray() ? e.getAsJsonArray() : new JsonArray();
    }

    public static JsonObject obj(JsonObject o, String k) {
        JsonElement e = o.get(k);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
    }

    public static String str(JsonObject o, String k) {
        JsonElement e = o.get(k);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
    }

    public static double num(JsonObject o, String k) {
        JsonElement e = o.get(k);
        try {
            return e != null && e.isJsonPrimitive() ? e.getAsDouble() : 0;
        } catch (Exception ex) {
            return 0;
        }
    }

    /** Couleur JSON (entier RGB ou "#rrggbb") -> ARGB opaque. */
    public static int color(JsonObject o, String k, int def) {
        JsonElement e = o.get(k);
        if (e == null || !e.isJsonPrimitive()) return def;
        try {
            if (e.getAsJsonPrimitive().isNumber()) return 0xFF000000 | (e.getAsInt() & 0xFFFFFF);
            String s = e.getAsString().trim();
            if (s.startsWith("#")) s = s.substring(1);
            return 0xFF000000 | (Integer.parseInt(s, 16) & 0xFFFFFF);
        } catch (Exception ex) {
            return def;
        }
    }
}
