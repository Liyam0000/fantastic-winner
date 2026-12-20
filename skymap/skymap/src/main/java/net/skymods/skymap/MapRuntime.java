package net.skymods.skymap;

import java.lang.reflect.Method;
import java.net.BindException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelResource;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.fml.ModList;
import net.skymods.skymap.render.ChunkRenderer;
import net.skymods.skymap.render.TileStore;
import net.skymods.skymap.web.WebServer;

/** État global du mod : stockage des tuiles, serveur web et instantanés JSON lus par le serveur web. */
public final class MapRuntime {
    private MapRuntime() {}

    private static volatile boolean running;
    private static TileStore store;
    private static WebServer web;
    private static ScheduledExecutorService scheduler;
    private static int ticks;

    public static volatile String configJson = "{}";
    public static volatile String playersJson = "[]";
    public static volatile String markersJson = "[]";
    public static volatile String aircraftJson = "[]";
    public static volatile String transitJson = "{}";
    public static volatile String dimsJson = "[]";
    public static volatile String stateJson = "{}";
    private static java.util.concurrent.ExecutorService io;
    private static final Map<java.util.UUID, double[]> PREV = new java.util.HashMap<>();
    public static volatile Set<String> dimKeys = Set.of();

    public static boolean running() { return running; }

    public static String dimKey(Level level) {
        return level.dimension().location().toString().replaceAll("[^a-zA-Z0-9_.-]", "_");
    }

    public static void start(MinecraftServer server) {
        if (!SkyMapConfig.ENABLED.get()) return;
        try {
            Path root = server.getWorldPath(LevelResource.ROOT).resolve("skymap");
            store = new TileStore(root);
            buildConfig(server);
            io = Executors.newFixedThreadPool(2, r -> {
                Thread t = new Thread(r, "SkyMap-io");
                t.setDaemon(true);
                return t;
            });
            if (SkyMapConfig.WEB_ENABLED.get()) {
                try {
                    web = new WebServer(SkyMapConfig.BIND.get(), SkyMapConfig.PORT.get(), store);
                    web.start();
                    SkyMap.LOG.info("Carte web : http://localhost:{}/", SkyMapConfig.PORT.get());
                } catch (BindException e) {
                    web = null;
                    SkyMap.LOG.error("Port {} déjà utilisé : carte web désactivée (la carte en jeu reste active).",
                            SkyMapConfig.PORT.get());
                }
            }
            scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "SkyMap-flush");
                t.setDaemon(true);
                return t;
            });
            scheduler.scheduleWithFixedDelay(() -> {
                try { store.flush(); } catch (Throwable ignored) { }
            }, 30, 30, TimeUnit.SECONDS);
            ticks = 0;
            running = true;
        } catch (Throwable t) {
            SkyMap.LOG.error("Impossible de démarrer la carte web", t);
            cleanup();
        }
    }

    public static void stop() {
        running = false;
        cleanup();
    }

    private static void cleanup() {
        if (web != null) { web.stop(); web = null; }
        if (scheduler != null) { scheduler.shutdownNow(); scheduler = null; }
        if (io != null) { io.shutdownNow(); io = null; }
        if (store != null) { try { store.flush(); } catch (Throwable ignored) { } }
    }

    private static void buildConfig(MinecraftServer server) {
        JsonObject o = new JsonObject();
        o.addProperty("name", server.getMotd());
        JsonArray dims = new JsonArray();
        Set<String> keys = new HashSet<>();
        for (ServerLevel l : server.getAllLevels()) {
            String k = dimKey(l);
            keys.add(k);
            JsonObject d = new JsonObject();
            d.addProperty("key", k);
            d.addProperty("name", l.dimension().location().getPath());
            BlockPos sp = l.getSharedSpawnPos();
            d.addProperty("spawnX", sp.getX());
            d.addProperty("spawnZ", sp.getZ());
            dims.add(d);
        }
        o.add("dims", dims);
        JsonArray dk = new JsonArray();
        for (String k : keys) dk.add(k);
        dimsJson = dk.toString();
        o.addProperty("players", SkyMapConfig.SHOW_PLAYERS.get());
        dimKeys = keys;
        configJson = o.toString();
    }

    /** Appelé chaque tick serveur (thread serveur). */
    public static void tick(MinecraftServer server) {
        ticks++;
        try {
            if (ticks % 10 == 0) {
                snapshotAircraft(server);
                try { transitJson = TransitBridge.collect(server).toString(); } catch (Throwable ignored) { }
            }
            if (ticks % 20 == 0) snapshotPlayers(server);
            if (ticks % 100 == 0) snapshotMarkers(server);
            if (ticks % 40 == 0) renderAroundPlayers(server, SkyMapConfig.RENDER_RADIUS.get());
            if (ticks % 10 == 0) {
                stateJson = "{\"players\":" + playersJson + ",\"aircraft\":" + aircraftJson
                        + ",\"markers\":" + markersJson + ",\"transit\":" + transitJson
                        + ",\"dims\":" + dimsJson + "}";
            }
        } catch (Throwable t) {
            SkyMap.LOG.warn("Erreur de tick SkyMap", t);
        }
    }

    public static void renderAroundPlayers(MinecraftServer server, int radius) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            ServerLevel level = p.serverLevel();
            int pcx = p.blockPosition().getX() >> 4;
            int pcz = p.blockPosition().getZ() >> 4;
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    LevelChunk c = level.getChunkSource().getChunkNow(pcx + dx, pcz + dz);
                    if (c != null) renderChunk(level, c);
                }
            }
        }
    }

    /** Sert une tuile à un joueur (hors thread serveur). */
    public static void serveTile(ServerPlayer sp, String dim, int n, int tx, int tz) {
        java.util.concurrent.ExecutorService ex = io;
        if (!running || ex == null || !SkyMapConfig.INGAME.get() || !dimKeys.contains(dim) || n < 0 || n > 4) return;
        try {
            ex.execute(() -> {
                byte[] d = store.tilePng(dim, n, tx, tz);
                if (d == null) d = new byte[0];
                net.skymods.skymap.network.MapNetwork.CHANNEL.send(
                        net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> sp),
                        new net.skymods.skymap.network.TileResponsePacket(dim, n, tx, tz, d));
            });
        } catch (java.util.concurrent.RejectedExecutionException ignored) {
            // arrêt du serveur
        }
    }

    public static void renderChunk(LevelAccessor la, LevelChunk chunk) {
        if (!running || !(la instanceof ServerLevel level)) return;
        try {
            store.setChunk(dimKey(level), chunk.getPos().x, chunk.getPos().z, ChunkRenderer.render(level, chunk));
        } catch (Throwable ignored) {
            // un chunk à moitié chargé ne doit jamais planter le serveur
        }
    }

    private static void snapshotPlayers(MinecraftServer server) {
        JsonArray arr = new JsonArray();
        if (SkyMapConfig.SHOW_PLAYERS.get()) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (p.isSpectator()) continue;
                JsonObject o = new JsonObject();
                o.addProperty("name", p.getGameProfile().getName());
                o.addProperty("dim", dimKey(p.level()));
                o.addProperty("x", Math.round(p.getX()));
                o.addProperty("y", Math.round(p.getY()));
                o.addProperty("z", Math.round(p.getZ()));
                o.addProperty("yaw", Math.round(p.getYRot()));
                String w = Bridge.weather(p.level(), p.blockPosition());
                if (w != null) o.addProperty("weather", w);
                arr.add(o);
            }
        }
        playersJson = arr.toString();
    }

    /** Aéronefs : entités des mods d'aviation (filtre config) + entités de mods pilotées par un joueur. */
    public static boolean isAircraft(net.minecraft.world.entity.Entity e) {
        if (e instanceof ServerPlayer) return false;
        net.minecraft.resources.ResourceLocation id =
                net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(e.getType());
        if (id == null) return false;
        String full = id.toString();
        for (String f : SkyMapConfig.AIRCRAFT_FILTERS.get()) {
            String l = f.toLowerCase(java.util.Locale.ROOT);
            if (l.equals(id.getNamespace()) || l.equals(full)) return true;
        }
        if (SkyMapConfig.RIDDEN_MODDED.get() && !"minecraft".equals(id.getNamespace())) {
            for (net.minecraft.world.entity.Entity p : e.getPassengers()) if (p instanceof ServerPlayer) return true;
        }
        return false;
    }

    private static void snapshotAircraft(MinecraftServer server) {
        if (!SkyMapConfig.SHOW_AIRCRAFT.get()) { aircraftJson = "[]"; return; }
        JsonArray arr = new JsonArray();
        long now = System.currentTimeMillis();
        Set<java.util.UUID> seen = new HashSet<>();
        for (ServerLevel level : server.getAllLevels()) {
            for (net.minecraft.world.entity.Entity e : level.getAllEntities()) {
                if (!isAircraft(e)) continue;
                java.util.UUID id = e.getUUID();
                seen.add(id);
                double[] prev = PREV.get(id);
                double speed = 0; // blocs/s
                if (prev != null && now > (long) prev[3]) {
                    double dt = (now - (long) prev[3]) / 1000.0;
                    speed = Math.sqrt(Math.pow(e.getX() - prev[0], 2) + Math.pow(e.getY() - prev[1], 2)
                            + Math.pow(e.getZ() - prev[2], 2)) / dt;
                }
                PREV.put(id, new double[] { e.getX(), e.getY(), e.getZ(), now });
                JsonObject o = new JsonObject();
                o.addProperty("id", id.toString());
                o.addProperty("name", e.hasCustomName() ? e.getCustomName().getString() : e.getName().getString());
                o.addProperty("type", String.valueOf(net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(e.getType())));
                o.addProperty("dim", dimKey(level));
                o.addProperty("x", Math.round(e.getX() * 10) / 10.0);
                o.addProperty("y", Math.round(e.getY()));
                o.addProperty("z", Math.round(e.getZ() * 10) / 10.0);
                o.addProperty("heading", Math.round(((e.getYRot() + 180.0f) % 360.0f + 360.0f) % 360.0f));
                o.addProperty("speedKt", Math.round(speed * 1.944));
                o.addProperty("altFt", Math.round((e.getY() - 63.0) * 3.281));
                JsonArray crew = new JsonArray();
                for (net.minecraft.world.entity.Entity p : e.getPassengers()) {
                    if (p instanceof ServerPlayer sp) crew.add(sp.getGameProfile().getName());
                }
                o.add("crew", crew);
                arr.add(o);
            }
        }
        PREV.keySet().retainAll(seen);
        aircraftJson = arr.toString();
    }

    private static void snapshotMarkers(MinecraftServer server) {
        markersJson = SkyMapConfig.SHOW_ATC.get() ? Bridge.atcMarkers(server).toString() : "[]";
    }

    /** Liens optionnels (par réflexion) avec SkyATC et SkyWeather : aucun crash si absents. */
    private static final class Bridge {
        static String weather(Level level, BlockPos pos) {
            if (!ModList.get().isLoaded("skyweather")) return null;
            try {
                Method m = Class.forName("net.skymods.skyweather.api.WeatherAPI")
                        .getMethod("describe", Level.class, BlockPos.class);
                return (String) m.invoke(null, level, pos);
            } catch (Throwable t) {
                return null;
            }
        }

        static JsonArray atcMarkers(MinecraftServer server) {
            JsonArray arr = new JsonArray();
            if (!ModList.get().isLoaded("skyatc")) return arr;
            try {
                Class<?> dc = Class.forName("net.skymods.skyatc.data.AtcData");
                Object data = dc.getMethod("get", MinecraftServer.class).invoke(null, server);
                List<?> runways = (List<?>) dc.getField("runways").get(data);
                List<?> beacons = (List<?>) dc.getField("beacons").get(data);
                String overworld = dimKey(server.overworld());
                for (Object r : runways) {
                    Class<?> rc = r.getClass();
                    BlockPos a = (BlockPos) rc.getField("a").get(r);
                    BlockPos b = (BlockPos) rc.getField("b").get(r);
                    JsonObject o = new JsonObject();
                    o.addProperty("type", "runway");
                    o.addProperty("dim", overworld);
                    o.addProperty("name", (String) rc.getMethod("name").invoke(r));
                    o.addProperty("ax", a.getX());
                    o.addProperty("az", a.getZ());
                    o.addProperty("bx", b.getX());
                    o.addProperty("bz", b.getZ());
                    arr.add(o);
                }
                for (Object bc : beacons) {
                    Class<?> cc = bc.getClass();
                    BlockPos p = (BlockPos) cc.getField("pos").get(bc);
                    JsonObject o = new JsonObject();
                    o.addProperty("type", "beacon");
                    o.addProperty("dim", overworld);
                    o.addProperty("name", (String) cc.getField("name").get(bc));
                    o.addProperty("x", p.getX());
                    o.addProperty("z", p.getZ());
                    arr.add(o);
                }
            } catch (Throwable t) {
                // SkyATC absent ou incompatible
            }
            return arr;
        }
    }
}
