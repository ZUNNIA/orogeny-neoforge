package com.github.xandergos.terraindiffusionmc.world;

import com.github.xandergos.terraindiffusionmc.config.TerrainDiffusionConfig;
import com.github.xandergos.terraindiffusionmc.hydrology.RiverCarver;
import com.github.xandergos.terraindiffusionmc.pipeline.LocalTerrainProvider;
import com.github.xandergos.terraindiffusionmc.pipeline.LocalTerrainProvider.HeightmapData;

/**
 * The universal surface-structure rule: where (and how often) any structure built at the surface may start, whatever
 * mod it comes from. Two parts, both decided from the start position only, so {@code /locate}, maps and the world
 * agree:
 * <ul>
 *   <li><b>Rarity.</b> Each candidate is kept with a fixed chance, so every structure type ends up about
 *       {@link #spacingFactor()} times farther apart than its own vanilla (or mod-set) spacing. The factor grows with
 *       world scale, because larger scales stretch the land; at scale 3 a village lands roughly every 1,000 blocks.
 *       It is a feel, not a hard minimum: two can still turn up closer now and then.</li>
 *   <li><b>Level ground.</b> The ground under and around the start is sampled from the terrain tiles (cheap, no chunk
 *       is generated). Flat ground always passes; the steeper it gets the less likely the structure stays, and a
 *       mountainside or cliff face practically never keeps one. Structures in the sea are judged by the sea floor,
 *       with a little more slack.</li>
 * </ul>
 */
public final class StructureSites {
    private StructureSites() {
    }

    /** Y of the sea surface (sea level 63 is the first air block). */
    private static final int SEA_SURFACE_Y = 62;

    /**
     * How many times farther apart than their own spacing surface structures are, for the current world scale.
     * {@code structures.spacing} is the value at scale 3; it shrinks in proportion at smaller scales and never goes
     * below 1 (never denser than the structure's own spacing).
     */
    public static double spacingFactor() {
        double atScale3 = TerrainDiffusionConfig.structureSpacing();
        return Math.max(1.0, atScale3 * WorldScaleManager.getCurrentScale() / 3.0);
    }

    /** Chance a candidate survives the rarity thinning: spacing grows with 1/sqrt(keep). */
    public static double rarityKeep() {
        double f = spacingFactor();
        return 1.0 / (f * f);
    }

    /** True if the column's ground is below the sea surface (the start is in the sea). */
    public static boolean isUnderSea(int x, int z) {
        int y = groundY(x, z, new Object[3]);
        return y != Integer.MIN_VALUE && y < SEA_SURFACE_Y;
    }

    // Sample rings around the start: radius, then how many points on it.
    private static final int[] RADII = {8, 16, 28};
    private static final int RING_POINTS = 8;

    /**
     * How steep the site is, 0 (level) to 1 (mountainside or cliff). Relief (highest minus lowest ground) is measured
     * close in (within 16 blocks: the footprint of a temple, outpost or village centre) and farther out (within 28
     * blocks: is it perched on a slope or at a cliff edge?). Up to 3 blocks close in and 8 farther out counts as level;
     * 12 close in or 24 farther out (about 20 degrees) counts as a mountainside. Sea floors get 1.5 times the slack.
     */
    public static double steepness(int x, int z, boolean seaFloor) {
        Object[] cache = new Object[3];   // the samples of one site almost always fall in one tile
        int c = groundY(x, z, cache);
        if (c == Integer.MIN_VALUE) return 0;
        int innerMin = c, innerMax = c, outerMin = c, outerMax = c;
        for (int r : RADII) {
            for (int k = 0; k < RING_POINTS; k++) {
                double a = k * (Math.PI * 2 / RING_POINTS);
                int y = groundY(x + (int) Math.round(r * Math.cos(a)), z + (int) Math.round(r * Math.sin(a)), cache);
                if (y == Integer.MIN_VALUE) continue;
                if (r <= 16) {
                    innerMin = Math.min(innerMin, y);
                    innerMax = Math.max(innerMax, y);
                }
                outerMin = Math.min(outerMin, y);
                outerMax = Math.max(outerMax, y);
            }
        }
        double slack = seaFloor ? 1.5 : 1.0;
        double inner = ((innerMax - innerMin) - 3 * slack) / (9 * slack);
        double outer = ((outerMax - outerMin) - 8 * slack) / (16 * slack);
        return Math.max(0, Math.min(1, Math.max(inner, outer)));
    }

    /** Chance a site of the given steepness keeps its structure: 1 on level ground, falling fast on slopes. */
    public static double groundKeep(double steepness) {
        double k = 1 - steepness;
        return k * k;
    }

    /** Deterministic 0..1 value for (seed, chunk, salt), the same every time it is asked. */
    public static double roll(long seed, int chunkX, int chunkZ, long salt) {
        long h = seed ^ 0x2545F4914F6CDD1DL;
        h ^= (long) chunkX * 0x9E3779B97F4A7C15L;
        h ^= (long) chunkZ * 0xC2B2AE3D27D4EB4FL;
        h ^= salt * 0x165667B19E3779F9L;
        h = (h ^ (h >>> 33)) * 0xFF51AFD7ED558CCDL;
        h = (h ^ (h >>> 33)) * 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return (h >>> 40) / (double) (1L << 24);
    }

    /**
     * Top solid block of the column (the sea floor under the sea, the lake bed under a lake), or MIN_VALUE.
     * {@code cache} holds the last tile looked up: {data, startX, startZ}.
     */
    static int groundY(int x, int z, Object[] cache) {
        int tileSize = TerrainDiffusionConfig.tileSize();
        int shift = Integer.numberOfTrailingZeros(tileSize);
        int startX = (x >> shift) << shift, startZ = (z >> shift) << shift;
        HeightmapData data;
        if (cache[0] != null && (Integer) cache[1] == startX && (Integer) cache[2] == startZ
                && cache[0] instanceof HeightmapData d) {
            data = d;
        } else {
            data = LocalTerrainProvider.getInstance().fetchHeightmap(startZ, startX, startZ + tileSize, startX + tileSize);
            cache[0] = data;
            cache[1] = startX;
            cache[2] = startZ;
        }
        if (data == null || data.heightmap == null) return Integer.MIN_VALUE;
        int lx = x - startX, lz = z - startZ;
        if (data.surfaceY != null && data.surfaceY[lz][lx] != RiverCarver.NONE) return data.surfaceY[lz][lx];
        return HeightConverter.convertToMinecraftHeight(data.heightmap[lz][lx]) - 1;
    }
}
