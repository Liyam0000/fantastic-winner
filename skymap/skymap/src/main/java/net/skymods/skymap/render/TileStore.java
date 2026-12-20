package net.skymods.skymap.render;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

/**
 * Tuiles de zoom 0 : 256x256 blocs (1 pixel = 1 bloc), stockées en PNG dans le dossier du monde.
 * Les zooms inférieurs sont composés à la demande à partir de celles-ci.
 */
public final class TileStore {
    public static final int SIZE = 256;
    private static final int MAX_CACHED = 96;

    private static final class Tile {
        final String dim;
        final int tx, tz;
        final BufferedImage img;
        boolean dirty;
        Tile(String dim, int tx, int tz, BufferedImage img) {
            this.dim = dim; this.tx = tx; this.tz = tz; this.img = img;
        }
    }

    private final Path root;
    private final LinkedHashMap<String, Tile> cache = new LinkedHashMap<>(128, 0.75f, true);

    public TileStore(Path root) {
        this.root = root;
    }

    private static String key(String dim, int tx, int tz) {
        return dim + "/" + tx + "_" + tz;
    }

    private Path file(String dim, int tx, int tz) {
        return root.resolve(dim).resolve(tx + "_" + tz + ".png");
    }

    /** À appeler avec le verrou pris. */
    private Tile load(String dim, int tx, int tz, boolean create) {
        String k = key(dim, tx, tz);
        Tile t = cache.get(k);
        if (t != null) return t;
        Path f = file(dim, tx, tz);
        BufferedImage img = null;
        if (Files.isRegularFile(f)) {
            try {
                BufferedImage read = ImageIO.read(f.toFile());
                if (read != null) {
                    img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
                    img.getGraphics().drawImage(read, 0, 0, null);
                }
            } catch (IOException ignored) {
                // tuile corrompue : on la recrée
            }
        }
        if (img == null) {
            if (!create) return null;
            img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        }
        t = new Tile(dim, tx, tz, img);
        cache.put(k, t);
        evict();
        return t;
    }

    private void evict() {
        Iterator<Map.Entry<String, Tile>> it = cache.entrySet().iterator();
        while (cache.size() > MAX_CACHED && it.hasNext()) {
            Tile t = it.next().getValue();
            if (t.dirty) write(t.dim, t.tx, t.tz, t.img);
            it.remove();
        }
    }

    private void write(String dim, int tx, int tz, BufferedImage img) {
        Path f = file(dim, tx, tz);
        try {
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
            ImageIO.write(img, "png", tmp.toFile());
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            // best effort
        }
    }

    /** Écrit un chunk (16x16 pixels ARGB) dans la tuile correspondante. */
    public synchronized void setChunk(String dim, int cx, int cz, int[] argb) {
        Tile t = load(dim, Math.floorDiv(cx, 16), Math.floorDiv(cz, 16), true);
        t.img.setRGB(Math.floorMod(cx, 16) * 16, Math.floorMod(cz, 16) * 16, 16, 16, argb, 0, 16);
        t.dirty = true;
    }

    /** Écrit sur disque les tuiles modifiées (l'encodage PNG se fait hors verrou). */
    public void flush() {
        List<Object[]> jobs = new ArrayList<>();
        synchronized (this) {
            for (Tile t : cache.values()) {
                if (!t.dirty) continue;
                t.dirty = false;
                BufferedImage copy = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
                copy.setRGB(0, 0, SIZE, SIZE, t.img.getRGB(0, 0, SIZE, SIZE, null, 0, SIZE), 0, SIZE);
                jobs.add(new Object[] { t.dim, t.tx, t.tz, copy });
            }
        }
        for (Object[] j : jobs) write((String) j[0], (Integer) j[1], (Integer) j[2], (BufferedImage) j[3]);
    }

    /**
     * Renvoie le PNG de la tuile (tx, tz) au niveau de zoom -n (n >= 0), ou null si rien n'est rendu.
     * Au zoom -n, une tuile couvre 2^n x 2^n tuiles de zoom 0.
     */
    public synchronized byte[] tilePng(String dim, int n, int tx, int tz) {
        BufferedImage out;
        if (n == 0) {
            Tile t = load(dim, tx, tz, false);
            if (t == null) return null;
            out = t.img;
        } else {
            int step = 1 << n;
            int sub = SIZE >> n;
            out = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
            boolean any = false;
            for (int i = 0; i < step; i++) {
                for (int j = 0; j < step; j++) {
                    Tile t = load(dim, tx * step + i, tz * step + j, false);
                    if (t == null) continue;
                    any = true;
                    for (int py = 0; py < sub; py++) {
                        for (int px = 0; px < sub; px++) {
                            int argb = t.img.getRGB(px * step + step / 2, py * step + step / 2);
                            out.setRGB(i * sub + px, j * sub + py, argb);
                        }
                    }
                }
            }
            if (!any) return null;
        }
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream(32 * 1024);
            ImageIO.write(out, "png", bos);
            return bos.toByteArray();
        } catch (IOException e) {
            return null;
        }
    }
}
