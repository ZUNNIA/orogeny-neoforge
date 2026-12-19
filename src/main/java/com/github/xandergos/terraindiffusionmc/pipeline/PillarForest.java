package com.github.xandergos.terraindiffusionmc.pipeline;

/**
 * Pillar forest (Dec 19, after Zhangjiajie's sandstone pillars; Calvin's reference: a forest of sheer grey pillars with
 * trees on their tops, a river winding between them, bamboo and blossom on the valley floor). In pillar zones of hot,
 * wet country the forest biome becomes the pillar forest, and in the zone's core a crowd of tall, slender pillars rises
 * from the ground: one candidate per cell of the world grid, each 12-32 blocks across (mostly the narrower) and 25-65 blocks tall, in clumps with open valleys between (sized in
 * blocks, as at scale 6, like the dunes and hoodoos), with a ragged outline, sheer sides and a flat, slightly domed top
 * that the biome's trees grow on. Rivers keep their valleys between the pillars. Only raises, and every test is made at
 * the pillar's centre on world data (or per column from its own position and climate), so tiles agree.
 *
 * <p>About as rare as the jacaranda grove: the zones cover about a fifth of hot, wet forest, in patches of a few
 * kilometres.
 */
public final class PillarForest {

    private static final FastNoiseLite ZONE = noise(7521, 1f / 7000f, 2);
    private static final FastNoiseLite EDGE = noise(7522, 1f / 40f, 2);
    private static final FastNoiseLite TOP = noise(7523, 1f / 35f, 2);
    private static final FastNoiseLite BORDER = noise(7524, 1f / 600f, 2);
    /** Clumps of pillars and open valleys between them (scale-6 metres). */
    private static final FastNoiseLite CLUMP = noise(7525, 1f / 450f, 2);

    /** Zone noise level (higher = rarer) for the biome, and how far into the zone the pillars start. */
    static final float ZONE_LEVEL = 0.35f, CORE = 0.07f;
    /** Pillar sizes at scale 6 (5 m blocks), in metres: cell, radius range, height range; scaled by blocks below. */
    static final float CELL_M = 150f, R_MIN_M = 30f, R_ADD_M = 50f, H_MIN_M = 125f, H_ADD_M = 200f;
    /** Chance a cell in the core holds a pillar. */
    static final float CHANCE = 0.85f;
    /** Hot and wet enough: the classifier's tropical line, and this much rain (mm a year), each over a ramp. */
    static final float RAIN_MIN_MM = 1100f, RAIN_FULL_MM = 1400f;

    private PillarForest() {
    }

    private static FastNoiseLite noise(int seed, float freqPerMetre, int octaves) {
        FastNoiseLite n = new FastNoiseLite(seed);
        n.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
        n.SetFrequency(freqPerMetre);
        n.SetFractalType(FastNoiseLite.FractalType.FBm);
        n.SetFractalOctaves(octaves);
        return n;
    }

    /** How hot and wet (0..1) a place with mean temperature t (deg C) and precipitation p (mm) is for the pillars. */
    static float climate(float t, float p) {
        return smoothstep(BiomeClassifier.TROPICAL_C - 1.5f, BiomeClassifier.TROPICAL_C, t)
                * smoothstep(RAIN_MIN_MM, RAIN_FULL_MM, p);
    }

    /** Whether any column of the tile may lie in a pillar zone (the zone noise moves little over 16 blocks). */
    public static boolean mayApply(int i1, int j1, int H, int W, float metresPerBlock) {
        int step = Math.max(1, Math.min(16, (int) (80f / metresPerBlock)));
        for (int r = -step * 8; r <= H + step * 8; r += step) {
            for (int c = -step * 8; c <= W + step * 8; c += step) {
                if (ZONE.GetNoise((j1 + c) * metresPerBlock, (i1 + r) * metresPerBlock) > ZONE_LEVEL - 0.1f) return true;
            }
        }
        return false;
    }

    /** Forest the pillar forest takes over: the hot, wet forests and their open versions. */
    private static boolean isTropicalForest(short b) {
        return b == BiomeClassifier.JUNGLE || b == BiomeClassifier.SPARSE_JUNGLE || b == BiomeClassifier.BAMBOO_JUNGLE
                || b == BiomeClassifier.FOREST || b == BiomeClassifier.FOREST_SPARSE || b == BiomeClassifier.CHERRY_GROVE
                || b == RegionalBiomes.CLOUD_FOREST || b == RegionalBiomes.TROPICAL_DRY_FOREST
                || b == RegionalBiomes.KARST;
    }

    public static void apply(float[] elev, short[] biomes, AridLandforms.Field field, KarstTowers.RiverNear rivers,
                             int i1, int j1, int H, int W, int scale) {
        float metresPerBlock = WorldPipelineModelConfig.nativeResolution() / scale;
        // Sized in blocks: scale 6's look at every scale, stretched at most 3 times (as the dunes).
        float size = Math.min(metresPerBlock / AridLandforms.DUNE_BLOCK_M, AridLandforms.DUNE_MAX_FACTOR);

        // The biome over the zone, column by column (its own position and climate).
        for (int r = 0; r < H; r++) {
            for (int c = 0; c < W; c++) {
                int k = r * W + c;
                if (!isTropicalForest(biomes[k]) || elev[k] < 2f) continue;
                float bi = i1 + r + 0.5f, bj = j1 + c + 0.5f;
                float wx = bj * metresPerBlock, wz = bi * metresPerBlock;
                float edge = ZONE_LEVEL + 0.04f * BORDER.GetNoise(wx, wz);
                if (ZONE.GetNoise(wx, wz) < edge) continue;
                if (climate(field.temp(bi, bj), field.precip(bi, bj)) < 0.5f) continue;
                biomes[k] = RegionalBiomes.PILLAR_FOREST;
            }
        }

        // The pillars.
        int cell = Math.max(3, Math.round(CELL_M * size / metresPerBlock));
        float rMax = (R_MIN_M + R_ADD_M) * size / metresPerBlock * 1.25f;
        int m = (int) Math.ceil(rMax) + 1;
        for (int gi = Math.floorDiv(i1 - m, cell); gi <= Math.floorDiv(i1 + H + m, cell); gi++) {
            for (int gj = Math.floorDiv(j1 - m, cell); gj <= Math.floorDiv(j1 + W + m, cell); gj++) {
                long h = AridLandforms.hash(gi, gj, 0x9111A2L);
                // Clumped: crowded where the clump noise is high, open valleys where it is low.
                float gx = (gj + 0.5f) * cell * metresPerBlock / size, gz = (gi + 0.5f) * cell * metresPerBlock / size;
                float clump = smoothstep(-0.35f, 0.35f, CLUMP.GetNoise(gx, gz));
                if (AridLandforms.unit(h, 1) > CHANCE * clump) continue;
                // Many slender pillars, a few broad ones (a radius skewed to the small end).
                float ru = AridLandforms.unit(h, 2);
                float radius = (R_MIN_M + R_ADD_M * ru * ru) * size / metresPerBlock;
                float slack = Math.max(0f, cell - 2f * radius * 1.25f);
                float cz = gi * cell + radius * 1.25f + slack * AridLandforms.unit(h, 3);
                float cx = gj * cell + radius * 1.25f + slack * AridLandforms.unit(h, 4);
                if (cz + rMax < i1 || cz - rMax > i1 + H || cx + rMax < j1 || cx - rMax > j1 + W) continue;
                float wx = cx * metresPerBlock, wz = cz * metresPerBlock;
                if (ZONE.GetNoise(wx, wz) < ZONE_LEVEL + CORE) continue;
                if (climate(field.temp(cz, cx), field.precip(cz, cx)) < 0.8f) continue;
                float g0 = field.ground(cz, cx);
                if (g0 < 5f || g0 > 1600f) continue;
                if (rivers != null && rivers.test(cz / scale, cx / scale, radius * 1.25f / scale + 2f)) continue;
                // Mostly mid-height, now and then a very tall one.
                float u = AridLandforms.unit(h, 5);
                float height = (H_MIN_M + H_ADD_M * u * (0.35f + 0.65f * AridLandforms.unit(h, 6))) * size;
                float top = g0 + height;
                int rr0 = (int) Math.floor(cz - rMax) - i1, rr1 = (int) Math.ceil(cz + rMax) - i1;
                int cc0 = (int) Math.floor(cx - rMax) - j1, cc1 = (int) Math.ceil(cx + rMax) - j1;
                for (int r = Math.max(0, rr0); r <= Math.min(H - 1, rr1); r++) {
                    for (int c = Math.max(0, cc0); c <= Math.min(W - 1, cc1); c++) {
                        float bx = j1 + c + 0.5f, bz = i1 + r + 0.5f;
                        float mx = bx * metresPerBlock / size, mz = bz * metresPerBlock / size;
                        float rEff = radius * (1f + 0.2f * EDGE.GetNoise(mx, mz));
                        float d = (float) Math.sqrt((bx - cx) * (bx - cx) + (bz - cz) * (bz - cz));
                        if (d >= rEff) continue;
                        float f = d / rEff;
                        // A flat, slightly domed top with knobs; sheer sides over the outer tenth.
                        float v = top - 0.05f * height * f * f + 3f * size * TOP.GetNoise(mx, mz);
                        v -= (v - g0) * smoothstep(0.9f, 1f, f);
                        int k = r * W + c;
                        if (v > elev[k]) {
                            elev[k] = v;
                            if (isTropicalForest(biomes[k])) biomes[k] = RegionalBiomes.PILLAR_FOREST;
                        }
                    }
                }
            }
        }
    }

    private static float smoothstep(float e0, float e1, float v) {
        float t = Math.max(0f, Math.min(1f, (v - e0) / (e1 - e0)));
        return t * t * (3f - 2f * t);
    }
}
