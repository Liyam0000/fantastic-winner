package net.skymods.skymap.render;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

/** Rend un chunk en vue de dessus (16x16 pixels ARGB), façon carte vanilla avec relief. */
public final class ChunkRenderer {
    private ChunkRenderer() {}

    /** Altitude du bloc visible de la colonne, ou minY si rien. */
    private static int topY(ServerLevel level, LevelChunk chunk, int x, int z, BlockPos.MutableBlockPos pos) {
        int minY = level.getMinBuildHeight();
        int wx = chunk.getPos().getMinBlockX() + x;
        int wz = chunk.getPos().getMinBlockZ() + z;
        int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
        if (level.dimensionType().hasCeiling()) {
            // Nether : on ignore le plafond, on cherche le premier sol sous une poche d'air.
            y = Math.min(y, 100);
            boolean seenAir = false;
            for (; y > minY; y--) {
                BlockState s = chunk.getBlockState(pos.set(wx, y, wz));
                if (s.isAir()) {
                    seenAir = true;
                } else if (seenAir) {
                    return y;
                }
            }
            return minY;
        }
        for (; y > minY; y--) {
            BlockState s = chunk.getBlockState(pos.set(wx, y, wz));
            if (!s.isAir() && s.getMapColor(chunk, pos) != MapColor.NONE) return y;
        }
        return minY;
    }

    public static int[] render(ServerLevel level, LevelChunk chunk) {
        int[] out = new int[256];
        int minY = level.getMinBuildHeight();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int[] heights = new int[256];
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) heights[z * 16 + x] = topY(level, chunk, x, z, pos);
        }
        // Ligne nord (z = -1) prise dans le chunk voisin, pour éviter les coutures entre chunks.
        int[] north = new int[16];
        LevelChunk nc = level.getChunkSource().getChunkNow(chunk.getPos().x, chunk.getPos().z - 1);
        for (int x = 0; x < 16; x++) north[x] = nc != null ? topY(level, nc, x, 15, pos) : heights[x];

        int wx0 = chunk.getPos().getMinBlockX();
        int wz0 = chunk.getPos().getMinBlockZ();
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int y = heights[z * 16 + x];
                if (y <= minY) { out[z * 16 + x] = 0; continue; }
                BlockState s = chunk.getBlockState(pos.set(wx0 + x, y, wz0 + z));
                int col;
                int m;
                if (s.getFluidState().is(FluidTags.WATER)) {
                    int depth = 0;
                    int yy = y;
                    while (yy > minY + 1 && depth < 24
                            && chunk.getBlockState(pos.set(wx0 + x, yy - 1, wz0 + z)).getFluidState().is(FluidTags.WATER)) {
                        depth++;
                        yy--;
                    }
                    col = MapColor.WATER.col;
                    m = 240 - Math.min(depth, 16) * 8;
                } else {
                    col = s.getMapColor(chunk, pos).col;
                    int yn = z > 0 ? heights[(z - 1) * 16 + x] : north[x];
                    int diff = Math.max(-4, Math.min(4, y - yn));
                    m = Math.min(255, 220 + diff * 10);
                }
                int r = ((col >> 16) & 0xFF) * m / 255;
                int g = ((col >> 8) & 0xFF) * m / 255;
                int b = (col & 0xFF) * m / 255;
                out[z * 16 + x] = 0xFF000000 | (r << 16) | (g << 8) | b;
            }
        }
        return out;
    }
}
