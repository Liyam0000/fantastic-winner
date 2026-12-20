package net.skymods.skymap.client;

import java.io.ByteArrayInputStream;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.skymods.skymap.SkyMap;
import net.skymods.skymap.network.MapNetwork;
import net.skymods.skymap.network.TileRequestPacket;

/** Tuiles de carte reçues du serveur, converties en textures GPU. Thread client uniquement. */
public final class TileCache {
    private TileCache() {}

    private static final int MAX_ENTRIES = 220;
    private static final int MAX_PENDING = 8;
    private static final long REFRESH_MS = 20_000;
    private static final long TIMEOUT_MS = 8_000;

    private static final class Entry {
        ResourceLocation rl;
        DynamicTexture tex;
        long loaded;
        long requested;
        boolean pending;
    }

    private static final Map<String, Entry> MAP = new LinkedHashMap<>(256, 0.75f, true);
    private static int pendingCount;
    private static int counter;

    private static String key(String dim, int n, int tx, int tz) {
        return dim + "|" + n + "|" + tx + "|" + tz;
    }

    /** Renvoie la texture de la tuile (ou null si absente/en cours) et lance la requête si besoin. */
    public static ResourceLocation get(String dim, int n, int tx, int tz) {
        String k = key(dim, n, tx, tz);
        Entry e = MAP.get(k);
        if (e == null) {
            e = new Entry();
            MAP.put(k, e);
        }
        long now = System.currentTimeMillis();
        if (e.pending && now - e.requested > TIMEOUT_MS) {
            e.pending = false;
            pendingCount = Math.max(0, pendingCount - 1);
        }
        boolean stale = e.loaded == 0 || now - e.loaded > REFRESH_MS;
        if (!e.pending && stale && pendingCount < MAX_PENDING) {
            e.pending = true;
            e.requested = now;
            pendingCount++;
            MapNetwork.CHANNEL.sendToServer(new TileRequestPacket(dim, n, tx, tz));
        }
        return e.rl;
    }

    public static void onTile(String dim, int n, int tx, int tz, byte[] png) {
        Entry e = MAP.get(key(dim, n, tx, tz));
        if (e == null) return;
        if (e.pending) {
            e.pending = false;
            pendingCount = Math.max(0, pendingCount - 1);
        }
        e.loaded = System.currentTimeMillis();
        Minecraft mc = Minecraft.getInstance();
        if (png.length == 0) {
            release(e, mc);
            return;
        }
        try (ByteArrayInputStream in = new ByteArrayInputStream(png)) {
            NativeImage img = NativeImage.read(in);
            DynamicTexture tex = new DynamicTexture(img);
            tex.setFilter(false, false);
            if (e.rl == null) e.rl = new ResourceLocation(SkyMap.MODID, "tiles/t" + (counter++));
            mc.getTextureManager().register(e.rl, tex); // remplace (et ferme) l'ancienne texture
            e.tex = tex;
        } catch (Exception ex) {
            // PNG illisible : on réessaiera au prochain rafraîchissement
        }
        trim(mc);
    }

    private static void release(Entry e, Minecraft mc) {
        if (e.rl != null) {
            mc.getTextureManager().release(e.rl);
            e.rl = null;
            e.tex = null;
        }
    }

    private static void trim(Minecraft mc) {
        Iterator<Map.Entry<String, Entry>> it = MAP.entrySet().iterator();
        while (MAP.size() > MAX_ENTRIES && it.hasNext()) {
            Entry e = it.next().getValue();
            if (e.pending) {
                pendingCount = Math.max(0, pendingCount - 1);
            }
            release(e, mc);
            it.remove();
        }
    }

    public static void clear() {
        Minecraft mc = Minecraft.getInstance();
        for (Entry e : MAP.values()) release(e, mc);
        MAP.clear();
        pendingCount = 0;
    }
}
