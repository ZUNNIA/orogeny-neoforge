package com.github.xandergos.terraindiffusionmc.pipeline;

/**
 * Sunken forest (Dec 19, after Calvin's reference and the tiankeng of southern China): a long, winding chasm sunk into
 * the ground of hot, wet country, its walls dropping sheer from the ground around it to a flat floor 30-60 blocks
 * down, where a jungle grows as if in a roofless cave. Not tied to rivers: a chasm stands only where no stream, river
 * or lake comes near it, so it stays dry (the hydrology knows nothing of it, and water could not hang over it).
 *
 * <p>One candidate per cell of the world grid, in sunken forest zones: a centreline that starts at a random point and
 * heading and meanders, a half-width that swells in the middle and rounds off at the ends, ragged walls. The floor lies
 * {@code depth} under the model's smooth ground at the chasm's middle. Only lowers. Sizes are in blocks, as at scale 6
 * (like the dunes and the pillar forest). Every test is made on the chasm's own data, so tiles agree.
 *
 * <p>About as rare as the jacaranda grove: zones over about a quarter of hot, wet land, chasms in most of their cells.
 */
public final class SunkenForest {

    private static final FastNoiseLite ZONE = noise(7531, 1f / 9000f, 2);
    private static final FastNoiseLite WALL = noise(7532, 1f / 45f, 2);
    private static final FastNoiseLite FLOOR = noise(7533, 1f / 120f, 2);

    /** Zone noise level (higher = rarer). */
    static final float ZONE_LEVEL = 0.3f;
    /** Chance a zone cell holds a chasm. */
    static final float CHANCE = 0.75f;
    /** Scale-6 metres: cell, length range, half-width range, depth range. */
    static final float CELL_M = 1600f, LEN_MIN_M = 700f, LEN_ADD_M = 1300f, HW_MIN_M = 70f, HW_ADD_M = 90f;
    static final float DEPTH_MIN_M = 150f, DEPTH_ADD_M = 150f;
    /** Centreline points. */
    private static final int N = 24;

    private SunkenForest() {
    }

    /**
     * World data at a block position, the same for every tile (a chasm reaches hundreds of blocks past the tile, beyond
     * the tile's own ground and climate): {ground (m), mean temperature (deg C), precipitation (mm)}, or null.
     */
    public interface Probe {
        float[] at(float bi, float bj);
    }

    private static FastNoiseLite noise(int seed, float freqPerMetre, int octaves) {
        FastNoiseLite n = new FastNoiseLite(seed);
        n.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
        n.SetFrequency(freqPerMetre);
        n.SetFractalType(FastNoiseLite.FractalType.FBm);
        n.SetFractalOctaves(octaves);
        return n;
    }

    /** Scale-6 size factor (blocks), as the dunes: at most 3 times. */
    private static float size(float metresPerBlock) {
        return Math.min(metresPerBlock / AridLandforms.DUNE_BLOCK_M, AridLandforms.DUNE_MAX_FACTOR);
    }

    /** Whether a sunken forest zone comes near the tile. */
    public static boolean mayApply(int i1, int j1, int H, int W, float metresPerBlock) {
        float reach = (LEN_MIN_M + LEN_ADD_M) * size(metresPerBlock) / metresPerBlock;
        int step = 32, m = (int) reach + 8;
        for (int r = -m; r <= H + m; r += step)
            for (int c = -m; c <= W + m; c += step)
                if (ZONE.GetNoise((j1 + c) * metresPerBlock, (i1 + r) * metresPerBlock) > ZONE_LEVEL - 0.05f) return true;
        return false;
    }

    /** One chasm: its centreline (block coordinates), half-widths along it, floor level, and bounding box. */
    private record Chasm(float[] x, float[] z, float[] hw, float depthU, float minX, float maxX, float minZ, float maxZ) {}

    public static void apply(float[] elev, short[] biomes, Probe probe, KarstTowers.RiverNear rivers,
                             int i1, int j1, int H, int W, int scale) {
        float metresPerBlock = WorldPipelineModelConfig.nativeResolution() / scale;
        float size = size(metresPerBlock);
        float k = size / metresPerBlock;   // scale-6 metres -> blocks
        int cell = Math.max(16, Math.round(CELL_M * k));
        float reach = (LEN_MIN_M + LEN_ADD_M) * k + (HW_MIN_M + HW_ADD_M) * k * 1.5f;
        for (int gi = Math.floorDiv((int) (i1 - reach), cell); gi <= Math.floorDiv((int) (i1 + H + reach), cell); gi++) {
            for (int gj = Math.floorDiv((int) (j1 - reach), cell); gj <= Math.floorDiv((int) (j1 + W + reach), cell); gj++) {
                long h = AridLandforms.hash(gi, gj, 0x5C4A5L);
                if (AridLandforms.unit(h, 1) > CHANCE) continue;
                float sz = (gi + 0.2f + 0.6f * AridLandforms.unit(h, 2)) * cell;
                float sx = (gj + 0.2f + 0.6f * AridLandforms.unit(h, 3)) * cell;
                if (ZONE.GetNoise(sx * metresPerBlock, sz * metresPerBlock) < ZONE_LEVEL) continue;
                Chasm ch = chasm(h, sx, sz, k);
                if (ch.maxX + 2 < j1 || ch.minX - 2 > j1 + W || ch.maxZ + 2 < i1 || ch.minZ - 2 > i1 + H) continue;
                // Hot, wet, on land, along its length; ground not so uneven that the chasm would be a slot in a hillside.
                float depth = (DEPTH_MIN_M + DEPTH_ADD_M * ch.depthU) * size;
                boolean ok = true;
                float gLo = Float.MAX_VALUE, gHi = -Float.MAX_VALUE;
                for (int q = 0; q < N && ok; q += 4) {
                    float[] w = probe.at(ch.z[q], ch.x[q]);
                    if (w == null) { ok = false; break; }
                    float g = w[0];
                    if (PillarForest.climate(w[1], w[2]) < 0.7f || g < 15f) ok = false;
                    gLo = Math.min(gLo, g); gHi = Math.max(gHi, g);
                }
                if (!ok || gHi - gLo > 0.6f * depth) continue;
                // Dry: no stream, river or lake over it or close by.
                if (rivers != null) {
                    for (int q = 0; q < N && ok; q += 2) {
                        if (rivers.test(ch.z[q] / scale, ch.x[q] / scale, ch.hw[q] * 1.3f / scale + 3f)) ok = false;
                    }
                }
                if (!ok) continue;
                carve(elev, biomes, ch, gLo - depth, i1, j1, H, W, metresPerBlock, size);
            }
        }
    }

    /** The chasm of cell hash {@code h} starting at (sx, sz) blocks; {@code k} turns scale-6 metres into blocks. */
    private static Chasm chasm(long h, float sx, float sz, float k) {
        float len = (LEN_MIN_M + LEN_ADD_M * AridLandforms.unit(h, 4)) * k;
        float hwMax = (HW_MIN_M + HW_ADD_M * AridLandforms.unit(h, 5)) * k;
        double head = 2 * Math.PI * AridLandforms.unit(h, 6);
        float bend = 0.9f * (AridLandforms.unit(h, 7) - 0.5f);           // overall curve (radians over the length)
        float wig = 0.2f + 0.25f * AridLandforms.unit(h, 8);              // meander amplitude (radians)
        float wigPh = (float) (2 * Math.PI * AridLandforms.unit(h, 9));
        float[] x = new float[N], z = new float[N], hw = new float[N];
        float px = sx, pz = sz;
        float step = len / (N - 1);
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minZ = Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
        for (int q = 0; q < N; q++) {
            float s = q / (float) (N - 1);
            x[q] = px; z[q] = pz;
            // Swelling in the middle, rounded ends; a second swell here and there.
            float swell = (float) Math.sqrt(Math.max(0.0, Math.sin(Math.PI * s)));
            swell *= 0.75f + 0.25f * (float) Math.sin(2 * Math.PI * (2.3f * s + AridLandforms.unit(h, 10)));
            hw[q] = Math.max(0.3f * hwMax, hwMax * swell);
            double ang = head + bend * s + wig * Math.sin(2 * Math.PI * 1.4 * s + wigPh);
            px += step * (float) Math.cos(ang);
            pz += step * (float) Math.sin(ang);
        }
        for (int q = 0; q < N; q++) {
            minX = Math.min(minX, x[q] - hw[q] * 1.4f); maxX = Math.max(maxX, x[q] + hw[q] * 1.4f);
            minZ = Math.min(minZ, z[q] - hw[q] * 1.4f); maxZ = Math.max(maxZ, z[q] + hw[q] * 1.4f);
        }
        return new Chasm(x, z, hw, AridLandforms.unit(h, 11), minX, maxX, minZ, maxZ);
    }

    private static void carve(float[] elev, short[] biomes, Chasm ch, float floorLevel, int i1, int j1, int H, int W,
                              float metresPerBlock, float size) {
        int r0 = Math.max(0, (int) Math.floor(ch.minZ) - i1), r1 = Math.min(H - 1, (int) Math.ceil(ch.maxZ) - i1);
        int c0 = Math.max(0, (int) Math.floor(ch.minX) - j1), c1 = Math.min(W - 1, (int) Math.ceil(ch.maxX) - j1);
        if (r0 > r1 || c0 > c1) return;
        // The floor: one level, a depth under the lowest of the model's smooth ground along the chasm (world data, so
        // tiles agree).
        for (int r = r0; r <= r1; r++) {
            for (int c = c0; c <= c1; c++) {
                float bx = j1 + c + 0.5f, bz = i1 + r + 0.5f;
                // Nearest point on the centreline: distance over the local half-width.
                float best = Float.MAX_VALUE;
                for (int q = 0; q < N - 1; q++) {
                    float ax = ch.x[q], az = ch.z[q], ex = ch.x[q + 1] - ax, ez = ch.z[q + 1] - az;
                    float l2 = ex * ex + ez * ez;
                    float t = l2 > 0 ? Math.max(0f, Math.min(1f, ((bx - ax) * ex + (bz - az) * ez) / l2)) : 0f;
                    float dx = ax + t * ex - bx, dz = az + t * ez - bz;
                    float hwq = ch.hw[q] + (ch.hw[q + 1] - ch.hw[q]) * t;
                    float u = (float) Math.sqrt(dx * dx + dz * dz) / hwq;
                    if (u < best) best = u;
                }
                float mx = bx * metresPerBlock / size, mz = bz * metresPerBlock / size;
                float u = best / (1f + 0.18f * WALL.GetNoise(mx, mz));
                if (u >= 1f) continue;
                int k = r * W + c;
                float e = elev[k];
                if (e <= 0f || BiomeClassifier.isOceanBiome(biomes[k])) continue;
                // A flat floor (with low hummocks) under sheer walls; the wall drops straight from the ground.
                float floor = floorLevel + 2f * size * FLOOR.GetNoise(mx, mz);
                if (u > 0.97f) floor += (e - floor) * smoothstep(0.97f, 1f, u);
                if (floor < e) elev[k] = floor;
                biomes[k] = RegionalBiomes.SUNKEN_FOREST;
            }
        }
    }

    private static float smoothstep(float e0, float e1, float v) {
        float t = Math.max(0f, Math.min(1f, (v - e0) / (e1 - e0)));
        return t * t * (3f - 2f * t);
    }
}
