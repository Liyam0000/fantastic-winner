package net.skymods.skymap.web;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import net.skymods.skymap.MapRuntime;
import net.skymods.skymap.render.TileStore;

/** Petit serveur HTTP (JDK) : page Leaflet, API JSON et tuiles PNG. */
public final class WebServer {
    private static final Pattern TILE = Pattern.compile("^/tiles/([A-Za-z0-9_.\\-]+)/(-?\\d{1,2})/(-?\\d{1,7})_(-?\\d{1,7})\\.png$");
    private static final byte[] BLANK = blankPng();

    private static byte[] blankPng() {
        try {
            java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(img, "png", bos);
            return bos.toByteArray();
        } catch (IOException e) {
            return new byte[0];
        }
    }

    private static final class Cached {
        final byte[] data; final long time;
        Cached(byte[] d, long t) { data = d; time = t; }
    }

    private final HttpServer server;
    private final TileStore store;
    private final Map<String, Cached> composed = new ConcurrentHashMap<>();
    private byte[] index;

    public WebServer(String bind, int port, TileStore store) throws IOException {
        this.store = store;
        this.server = HttpServer.create(new InetSocketAddress(bind, port), 0);
        this.server.createContext("/", this::handle);
        this.server.setExecutor(Executors.newFixedThreadPool(4, r -> {
            Thread t = new Thread(r, "SkyMap-http");
            t.setDaemon(true);
            return t;
        }));
        try (InputStream in = WebServer.class.getResourceAsStream("/web/index.html")) {
            index = in != null ? in.readAllBytes() : "SkyMap: index.html manquant".getBytes(StandardCharsets.UTF_8);
        }
    }

    public void start() { server.start(); }

    public void stop() { server.stop(0); }

    private void handle(HttpExchange ex) throws IOException {
        try {
            if (!"GET".equals(ex.getRequestMethod())) { send(ex, 405, "text/plain", new byte[0], 0); return; }
            String path = ex.getRequestURI().getPath();
            switch (path) {
                case "/", "/index.html" -> send(ex, 200, "text/html; charset=utf-8", index, 0);
                case "/api/config.json" -> json(ex, MapRuntime.configJson);
                case "/api/players.json" -> json(ex, MapRuntime.playersJson);
                case "/api/markers.json" -> json(ex, MapRuntime.markersJson);
                case "/api/aircraft.json" -> json(ex, MapRuntime.aircraftJson);
                default -> tile(ex, path);
            }
        } catch (Throwable t) {
            try { send(ex, 500, "text/plain", new byte[0], 0); } catch (Throwable ignored) { }
        } finally {
            ex.close();
        }
    }

    private void tile(HttpExchange ex, String path) throws IOException {
        Matcher m = TILE.matcher(path);
        if (!m.matches()) { send(ex, 404, "text/plain", "not found".getBytes(StandardCharsets.UTF_8), 0); return; }
        String dim = m.group(1);
        int zoom = Integer.parseInt(m.group(2));
        int tx = Integer.parseInt(m.group(3));
        int tz = Integer.parseInt(m.group(4));
        if (!MapRuntime.dimKeys.contains(dim) || zoom > 0 || zoom < -4) {
            send(ex, 404, "text/plain", "not found".getBytes(StandardCharsets.UTF_8), 0);
            return;
        }
        int n = -zoom;
        String key = dim + "/" + n + "/" + tx + "_" + tz;
        long now = System.currentTimeMillis();
        Cached c = composed.get(key);
        byte[] data;
        if (c != null && now - c.time < 10_000) {
            data = c.data;
        } else {
            data = store.tilePng(dim, n, tx, tz);
            if (data == null) data = BLANK;
            if (composed.size() > 400) composed.clear();
            composed.put(key, new Cached(data, now));
        }
        send(ex, 200, "image/png", data, 10);
    }

    private void json(HttpExchange ex, String body) throws IOException {
        send(ex, 200, "application/json; charset=utf-8", body.getBytes(StandardCharsets.UTF_8), 0);
    }

    private void send(HttpExchange ex, int code, String type, byte[] data, int maxAge) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type);
        ex.getResponseHeaders().set("Cache-Control", maxAge > 0 ? "public, max-age=" + maxAge : "no-cache");
        ex.sendResponseHeaders(code, data.length == 0 ? -1 : data.length);
        if (data.length > 0) {
            try (OutputStream os = ex.getResponseBody()) { os.write(data); }
        }
    }
}
