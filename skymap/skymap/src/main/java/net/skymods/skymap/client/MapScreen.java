package net.skymods.skymap.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.skymods.skymap.network.MapNetwork;
import net.skymods.skymap.network.StateRequestPacket;

/** Carte plein écran en jeu : tuiles du serveur + joueurs, avions, pistes, métros et trains. */
public class MapScreen extends Screen {
    private static final int TOP = 24;
    private static final double MIN_SCALE = 1.0 / 16.0;
    private static final double MAX_SCALE = 4.0;

    private static final class Target {
        final String id; final double bx, bz; final int sx, sy; final List<Component> tip;
        Target(String id, double bx, double bz, int sx, int sy, List<Component> tip) {
            this.id = id; this.bx = bx; this.bz = bz; this.sx = sx; this.sy = sy; this.tip = tip;
        }
    }

    private double cx, cz;
    private double scale = 1.0;
    private String dim;
    private boolean showPlayers = true, showAir = true, showTransit = true, showAtc = true;
    private String followId;
    private int tickCount;
    private final List<Target> targets = new ArrayList<>();
    private Button bPlayers, bAir, bTransit, bAtc;

    public MapScreen() {
        super(Component.translatable("skymap.screen.title"));
        Minecraft mc = Minecraft.getInstance();
        this.dim = ClientHooks.dimKey(mc.level);
        this.cx = mc.player.getX();
        this.cz = mc.player.getZ();
    }

    @Override
    protected void init() {
        int x = 6;
        bPlayers = addRenderableWidget(toggle(x, 62, "skymap.btn.players", () -> showPlayers = !showPlayers, () -> showPlayers));
        x += 64;
        bAir = addRenderableWidget(toggle(x, 62, "skymap.btn.aircraft", () -> showAir = !showAir, () -> showAir));
        x += 64;
        bTransit = addRenderableWidget(toggle(x, 62, "skymap.btn.transit", () -> showTransit = !showTransit, () -> showTransit));
        x += 64;
        bAtc = addRenderableWidget(toggle(x, 62, "skymap.btn.atc", () -> showAtc = !showAtc, () -> showAtc));
        x += 70;
        addRenderableWidget(Button.builder(Component.translatable("skymap.btn.dim"), b -> cycleDim())
                .bounds(x, 2, 72, 20).build());
        x += 76;
        addRenderableWidget(Button.builder(Component.translatable("skymap.btn.me"), b -> {
            Minecraft mc = Minecraft.getInstance();
            dim = ClientHooks.dimKey(mc.level);
            cx = mc.player.getX();
            cz = mc.player.getZ();
            followId = null;
        }).bounds(x, 2, 40, 20).build());
        requestState();
    }

    private Button toggle(int x, int w, String key, Runnable flip, java.util.function.BooleanSupplier on) {
        Button[] ref = new Button[1];
        ref[0] = Button.builder(label(key, on.getAsBoolean()), b -> {
            flip.run();
            b.setMessage(label(key, on.getAsBoolean()));
        }).bounds(x, 2, w, 20).build();
        return ref[0];
    }

    private Component label(String key, boolean on) {
        return Component.translatable(key).append(Component.literal(on ? " §aON" : " §cOFF"));
    }

    private void cycleDim() {
        List<String> dims = new ArrayList<>();
        for (JsonElement e : ClientHooks.arr(ClientHooks.state, "dims")) dims.add(e.getAsString());
        if (dims.isEmpty()) return;
        int i = dims.indexOf(dim);
        dim = dims.get((i + 1) % dims.size());
        followId = null;
    }

    private void requestState() {
        MapNetwork.CHANNEL.sendToServer(new StateRequestPacket());
    }

    @Override
    public void tick() {
        if (tickCount++ % 20 == 0) requestState();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private double sx(double bx) { return width / 2.0 + (bx - cx) * scale; }

    private double sy(double bz) { return (TOP + height) / 2.0 + (bz - cz) * scale; }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        // suivi d'une cible : on recentre avant de dessiner
        if (followId != null) {
            boolean found = false;
            for (Target t : targets) {
                if (t.id.equals(followId)) { cx = t.bx; cz = t.bz; found = true; break; }
            }
            if (!found && System.currentTimeMillis() - ClientHooks.stateTime > 5000) followId = null;
        }
        g.fill(0, 0, width, height, 0xFF0B0D10);
        g.enableScissor(0, TOP, width, height);
        drawTiles(g);
        targets.clear();
        drawTransit(g);
        drawAtc(g);
        drawAircraft(g);
        drawPlayers(g);
        drawSelf(g);
        g.disableScissor();
        g.fill(0, 0, width, TOP, 0xFF14171C);
        super.render(g, mx, my, pt);
        drawStatus(g, mx, my);
        drawHover(g, mx, my);
    }

    // ---------- tuiles ----------
    private void drawTiles(GuiGraphics g) {
        int n = (int) Math.floor(Math.log(1.0 / scale) / Math.log(2.0));
        n = Math.max(0, Math.min(4, n));
        int span = 256 << n;
        double halfW = width / 2.0 / scale;
        double halfH = (height - TOP) / 2.0 / scale;
        int tx0 = Math.floorDiv((int) Math.floor(cx - halfW), span);
        int tx1 = Math.floorDiv((int) Math.floor(cx + halfW), span);
        int tz0 = Math.floorDiv((int) Math.floor(cz - halfH), span);
        int tz1 = Math.floorDiv((int) Math.floor(cz + halfH), span);
        if ((long) (tx1 - tx0 + 1) * (tz1 - tz0 + 1) > 150) return;
        List<int[]> list = new ArrayList<>();
        for (int tz = tz0; tz <= tz1; tz++) for (int tx = tx0; tx <= tx1; tx++) list.add(new int[] { tx, tz });
        final double fcx = cx, fcz = cz;
        final int fspan = span;
        list.sort(Comparator.comparingDouble(t -> Math.pow((t[0] + 0.5) * fspan - fcx, 2) + Math.pow((t[1] + 0.5) * fspan - fcz, 2)));
        for (int[] t : list) {
            ResourceLocation rl = TileCache.get(dim, n, t[0], t[1]);
            if (rl == null) continue;
            int x0 = (int) Math.round(sx((double) t[0] * span));
            int x1 = (int) Math.round(sx((double) (t[0] + 1) * span));
            int y0 = (int) Math.round(sy((double) t[1] * span));
            int y1 = (int) Math.round(sy((double) (t[1] + 1) * span));
            if (x1 <= x0 || y1 <= y0) continue;
            g.blit(rl, x0, y0, x1 - x0, y1 - y0, 0, 0, 256, 256, 256, 256);
        }
    }

    // ---------- helpers de dessin ----------
    private static boolean sameDim(JsonObject o, String dim) {
        String d = ClientHooks.str(o, "dim");
        return d.isEmpty() || d.equals(dim);
    }

    private void dot(GuiGraphics g, int x, int y, int r, int color) {
        g.fill(x - r - 1, y - r - 1, x + r + 2, y + r + 2, 0xFF000000);
        g.fill(x - r, y - r, x + r + 1, y + r + 1, color);
    }

    private void line(GuiGraphics g, int x0, int y0, int x1, int y1, int color, int th) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        if (steps > 4000) return;
        if (steps == 0) { g.fill(x0, y0, x0 + th, y0 + th, color); return; }
        for (int i = 0; i <= steps; i++) {
            int x = x0 + (x1 - x0) * i / steps;
            int y = y0 + (y1 - y0) * i / steps;
            g.fill(x, y, x + th, y + th, color);
        }
    }

    private void arrow(GuiGraphics g, int x, int y, double heading, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees((float) heading));
        g.fill(-2, -7, 2, 6, 0xFF000000);
        g.fill(-7, -2, 7, 2, 0xFF000000);
        g.fill(-4, 2, 4, 5, 0xFF000000);
        g.fill(-1, -6, 1, 5, color);
        g.fill(-6, -1, 6, 1, color);
        g.fill(-3, 3, 3, 4, color);
        g.pose().popPose();
    }

    private void label(GuiGraphics g, String text, int x, int y) {
        g.drawString(font, text, x, y, 0xFFFFFFFF, true);
    }

    private boolean onScreen(int x, int y) {
        return x > -40 && x < width + 40 && y > TOP - 40 && y < height + 40;
    }

    // ---------- couches ----------
    private void drawPlayers(GuiGraphics g) {
        if (!showPlayers) return;
        String me = Minecraft.getInstance().player.getGameProfile().getName();
        for (JsonElement el : ClientHooks.arr(ClientHooks.state, "players")) {
            JsonObject o = el.getAsJsonObject();
            if (!sameDim(o, dim)) continue;
            String name = ClientHooks.str(o, "name");
            if (name.equals(me)) continue;
            double bx = ClientHooks.num(o, "x"), bz = ClientHooks.num(o, "z");
            int x = (int) Math.round(sx(bx)), y = (int) Math.round(sy(bz));
            if (!onScreen(x, y)) continue;
            dot(g, x, y, 3, 0xFF4CC2FF);
            label(g, name, x + 7, y - 4);
            List<Component> tip = new ArrayList<>();
            tip.add(Component.literal(name));
            tip.add(Component.literal((long) bx + ", " + (long) ClientHooks.num(o, "y") + ", " + (long) bz));
            String w = ClientHooks.str(o, "weather");
            if (!w.isEmpty()) tip.add(Component.literal(w));
            targets.add(new Target("p:" + name, bx, bz, x, y, tip));
        }
    }

    private void drawSelf(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (!ClientHooks.dimKey(mc.level).equals(dim)) return;
        int x = (int) Math.round(sx(mc.player.getX())), y = (int) Math.round(sy(mc.player.getZ()));
        if (!onScreen(x, y)) return;
        arrow(g, x, y, mc.player.getYRot() + 180.0, 0xFFFFFFFF);
    }

    private void drawAircraft(GuiGraphics g) {
        if (!showAir) return;
        for (JsonElement el : ClientHooks.arr(ClientHooks.state, "aircraft")) {
            JsonObject o = el.getAsJsonObject();
            if (!sameDim(o, dim)) continue;
            double bx = ClientHooks.num(o, "x"), bz = ClientHooks.num(o, "z");
            int x = (int) Math.round(sx(bx)), y = (int) Math.round(sy(bz));
            if (!onScreen(x, y)) continue;
            arrow(g, x, y, ClientHooks.num(o, "heading"), 0xFF7DFF9A);
            String name = ClientHooks.str(o, "name");
            label(g, name, x + 9, y - 4);
            List<Component> tip = new ArrayList<>();
            tip.add(Component.literal(name));
            JsonArray crew = ClientHooks.arr(o, "crew");
            List<String> names = new ArrayList<>();
            for (JsonElement c : crew) names.add(c.getAsString());
            tip.add(Component.literal(names.isEmpty() ? "-" : String.join(", ", names)));
            tip.add(Component.literal((long) ClientHooks.num(o, "altFt") + " ft · " + (long) ClientHooks.num(o, "speedKt")
                    + " kt · " + (long) ClientHooks.num(o, "heading") + "°"));
            targets.add(new Target("a:" + ClientHooks.str(o, "id"), bx, bz, x, y, tip));
        }
    }

    private void drawAtc(GuiGraphics g) {
        if (!showAtc) return;
        for (JsonElement el : ClientHooks.arr(ClientHooks.state, "markers")) {
            JsonObject o = el.getAsJsonObject();
            if (!sameDim(o, dim)) continue;
            String type = ClientHooks.str(o, "type");
            if (type.equals("runway")) {
                int ax = (int) Math.round(sx(ClientHooks.num(o, "ax"))), az = (int) Math.round(sy(ClientHooks.num(o, "az")));
                int bx = (int) Math.round(sx(ClientHooks.num(o, "bx"))), bz = (int) Math.round(sy(ClientHooks.num(o, "bz")));
                line(g, ax, az, bx, bz, 0xFFFFB02E, 2);
                if (scale >= 0.1) label(g, ClientHooks.str(o, "name"), (ax + bx) / 2 + 4, (az + bz) / 2 - 4);
            } else if (type.equals("beacon")) {
                int x = (int) Math.round(sx(ClientHooks.num(o, "x"))), y = (int) Math.round(sy(ClientHooks.num(o, "z")));
                if (!onScreen(x, y)) continue;
                dot(g, x, y, 3, 0xFFFF5A5A);
                if (scale >= 0.3) label(g, "NDB " + ClientHooks.str(o, "name"), x + 7, y - 4);
            }
        }
    }

    private void drawTransit(GuiGraphics g) {
        if (!showTransit) return;
        JsonObject t = ClientHooks.obj(ClientHooks.state, "transit");
        for (JsonElement el : ClientHooks.arr(t, "lines")) {
            JsonObject o = el.getAsJsonObject();
            if (!sameDim(o, dim)) continue;
            int col = ClientHooks.color(o, "color", 0xFFFFFFFF);
            int px = 0, py = 0;
            boolean first = true;
            for (JsonElement pe : ClientHooks.arr(o, "points")) {
                JsonArray p = pe.getAsJsonArray();
                int x = (int) Math.round(sx(p.get(0).getAsDouble()));
                int y = (int) Math.round(sy(p.get(1).getAsDouble()));
                if (!first) line(g, px, py, x, y, col, 2);
                px = x; py = y; first = false;
            }
        }
        for (JsonElement el : ClientHooks.arr(t, "stations")) {
            JsonObject o = el.getAsJsonObject();
            if (!sameDim(o, dim)) continue;
            double bx = ClientHooks.num(o, "x"), bz = ClientHooks.num(o, "z");
            int x = (int) Math.round(sx(bx)), y = (int) Math.round(sy(bz));
            if (!onScreen(x, y)) continue;
            dot(g, x, y, 3, 0xFFFFFFFF);
            String name = ClientHooks.str(o, "name");
            if (scale >= 0.2) label(g, name, x + 7, y - 4);
            targets.add(new Target("s:" + name, bx, bz, x, y, List.of(Component.literal(name))));
        }
        for (JsonElement el : ClientHooks.arr(t, "trains")) {
            JsonObject o = el.getAsJsonObject();
            if (!sameDim(o, dim)) continue;
            double bx = ClientHooks.num(o, "x"), bz = ClientHooks.num(o, "z");
            int x = (int) Math.round(sx(bx)), y = (int) Math.round(sy(bz));
            if (!onScreen(x, y)) continue;
            int col = ClientHooks.color(o, "color", 0xFFFFD84C);
            dot(g, x, y, 4, col);
            String name = ClientHooks.str(o, "name");
            if (scale >= 0.3) label(g, name, x + 8, y - 4);
            List<Component> tip = new ArrayList<>();
            tip.add(Component.literal(name));
            String line = ClientHooks.str(o, "line");
            if (!line.isEmpty()) tip.add(Component.literal(line));
            tip.add(Component.literal((long) ClientHooks.num(o, "speedKmh") + " km/h"));
            targets.add(new Target("t:" + ClientHooks.str(o, "id"), bx, bz, x, y, tip));
        }
    }

    // ---------- UI ----------
    private void drawStatus(GuiGraphics g, int mx, int my) {
        double bx = cx + (mx - width / 2.0) / scale;
        double bz = cz + (my - (TOP + height) / 2.0) / scale;
        String s = "X " + (long) Math.floor(bx) + "  Z " + (long) Math.floor(bz) + "  |  " + dim.replace("minecraft_", "")
                + "  |  x" + String.format("%.2f", scale);
        if (ClientHooks.stateTime == 0) s += "  |  ...";
        g.fill(0, height - 14, font.width(s) + 10, height, 0xAA14171C);
        g.drawString(font, s, 5, height - 11, 0xFFB8C0CC, false);
        String hint = "Molette: zoom · Glisser: deplacer · Clic: suivre · O/Echap: fermer";
        int w = font.width(hint);
        g.fill(width - w - 10, height - 14, width, height, 0xAA14171C);
        g.drawString(font, hint, width - w - 5, height - 11, 0xFF8B95A3, false);
    }

    private Target pick(double mx, double my) {
        Target best = null;
        double bd = 12 * 12;
        for (Target t : targets) {
            double d = (t.sx - mx) * (t.sx - mx) + (t.sy - my) * (t.sy - my);
            if (d < bd) { bd = d; best = t; }
        }
        return best;
    }

    private void drawHover(GuiGraphics g, int mx, int my) {
        if (my < TOP) return;
        Target t = pick(mx, my);
        if (t != null) g.renderComponentTooltip(font, t.tip, mx, my);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (button == 0 && my >= TOP) {
            Target t = pick(mx, my);
            if (t != null) {
                followId = t.id.equals(followId) ? null : t.id;
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (button == 0 && my >= TOP) {
            cx -= dx / scale;
            cz -= dy / scale;
            followId = null;
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        double wx = cx + (mx - width / 2.0) / scale;
        double wz = cz + (my - (TOP + height) / 2.0) / scale;
        scale = Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale * (delta > 0 ? 1.25 : 0.8)));
        cx = wx - (mx - width / 2.0) / scale;
        cz = wz - (my - (TOP + height) / 2.0) / scale;
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (ClientModEvents.OPEN_KEY.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
