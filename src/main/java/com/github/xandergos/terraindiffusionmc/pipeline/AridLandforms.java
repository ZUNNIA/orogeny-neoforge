package com.github.xandergos.terraindiffusionmc.pipeline;

import java.util.List;

/**
 * Dry-land landforms (biomes plan v1.4 round C), applied to a tile's final ground at block resolution, after the coast:
 * <ul>
 *   <li><b>Badlands mesas</b> ({@link #mesas}): in hot, arid zones the hills are terraced into tall banded cap-rock layers: a
 *   monotone remap of height, so every slope becomes a stair of flat benches and short cliffs (the Colorado Plateau's
 *   mesas and buttes). Badlands mesa biome.</li>
 *   <li><b>Canyons</b> ({@link #canyons}): rivers and streams through arid zones cut stepped gorges: the ground near a
 *   channel is lowered to a profile that rises from the river in three cliffs separated by broad benches (an inner
 *   gorge, a Tonto-like platform, the upper walls), reaching up to ~2 km over the river. Only ever lowers, so on low
 *   ground near a river nothing happens and in high plateaus the canyon is as deep as the plateau. Canyon biome.</li>
 *   <li><b>Desert dunes</b> ({@link #dunes}): in sand seas (erg zones of flat desert), transverse ridges across a wind
 *   from the west, a long windward rise and a shorter lee slope, about 180 blocks apart and 5-16 blocks high at
 *   scale 3, wandering and breaking along their crests.</li>
 *   <li><b>Hoodoos</b> ({@link #hoodoos}): clusters of thin spires 15-70 m tall on arid slopes in badlands, mesas and
 *   canyons (Bryce Canyon).</li>
 * </ul>
 * Everything depends only on world position, the model's ground and climate and the hydrology regions' rivers, so
 * neighbouring tiles agree.
 */
public final class AridLandforms {

    private static final FastNoiseLite MESA_ZONE = noise(7401, 1f / 130000f, 3);
    /** The strata's gentle regional dip (Dec 19): a slow rise and fall of every layer together, see {@link #MESA_DIP_M}. */
    private static final FastNoiseLite MESA_DIP = noise(7403, 1f / 30000f, 1);
    private static final FastNoiseLite CANYON_ZONE = noise(7404, 1f / 8000f, 2);
    private static final FastNoiseLite CANYON_WALL = noise(7405, 1f / 90f, 2);
    private static final FastNoiseLite ERG_ZONE = noise(7406, 1f / 7000f, 2);
    private static final FastNoiseLite DUNE_WARP = noise(7407, 1f / 2200f, 2);
    private static final FastNoiseLite DUNE_AMP = noise(7408, 1f / 3000f, 1);
    private static final FastNoiseLite DUNE_BREAK = noise(7409, 1f / 700f, 1);
    private static final FastNoiseLite DUNE_PHASE = noise(7414, 1f / 4000f, 1);
    /**
     * Dune ridge spacing (m, mean and +-), height (m, least and added), and the share of each ridge that is the
     * windward slope. Oct 28 (Calvin: packed ripples, wanted spaced-out, higher, hill-like dunes): spacing was 350 +- 100,
     * height 6-30 m, windward 78% with a steep slip face; now big rolling draa-like ridges.
     */
    static final float DUNE_SPACING_M = 900f, DUNE_MIN_M = 25f, DUNE_ADD_M = 55f, DUNE_WINDWARD = 0.65f;
    /**
     * How far crests wander east-west (m) and how many ridge spacings the slow phase noise shifts them (Dec 20). Chosen
     * so the phase always advances eastward: the local spacing stays between about 0.5 and 7 times its mean over a
     * 2000 km sample, so no ridge ever folds back into a crease.
     */
    static final float DUNE_WARP_M = 160f, DUNE_PHASE_VAR = 0.2f;
    /**
     * The dune sizes above are for 5 m blocks (scale 6); other scales stretch them by blocks, at most 3 times
     * (scale 2), so a dune is the same number of blocks wide and tall at scales 2-6.
     */
    static final float DUNE_BLOCK_M = 5f, DUNE_MAX_FACTOR = 3f;
    /** Dunes fade out toward rivers and streams between these distances (native pixels). */
    static final float DUNE_RIVER_NEAR_PX = 1.5f, DUNE_RIVER_FAR_PX = 7f;
    private static final FastNoiseLite HOODOO_ZONE = noise(7410, 1f / 700f, 2);

    /**
     * Zone noise levels (2-octave simplex; 0.55 leaves ~10% of the world in the zone, 0.6 ~7%): higher = rarer. Mesa
     * zones are whole red-desert provinces tens of kilometres across since Dec 8 (Calvin: "a vast desert rather than a
     * small patch", but no more common): about 3% of hot, dry land, as much as the ~2 km blobs they were, in few, big pieces.
     */
    static final float MESA_ZONE_LEVEL = 0.6f, CANYON_ZONE_LEVEL = 0.55f, ERG_ZONE_LEVEL = 0.0f, HOODOO_ZONE_LEVEL = 0.2f;
    /** Canyon half-width (native pixels) for a stream, a river and a main river (times 0.8-1.2 by channel). */
    static final float CANYON_HW_STREAM = 6f, CANYON_HW_RIVER = 10f, CANYON_HW_MAIN = 14f;
    /** How far past its half-width (fraction) a canyon segment is looked at; its profile is far above any rim there. */
    static final float CANYON_LOOK = 1.25f;
    /** Widest canyon half-width (native pixels, ~1.1 km): canyons widen to span the valley they are cut into. */
    public static final float CANYON_MAX_HW_PX = 36f;
    /** Widest a canyon reaches from its river (native pixels), wobble included. */
    public static final int CANYON_REACH_PX = (int) Math.ceil(CANYON_MAX_HW_PX * CANYON_LOOK) + 2;

    private AridLandforms() {
    }

    private static FastNoiseLite noise(int seed, float freqPerMetre, int octaves) {
        FastNoiseLite n = new FastNoiseLite(seed);
        n.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
        n.SetFrequency(freqPerMetre);
        if (octaves > 1) {
            n.SetFractalType(FastNoiseLite.FractalType.FBm);
            n.SetFractalOctaves(octaves);
        }
        return n;
    }

    /** How arid and warm (0..1) a place with annual mean temperature t (deg C) and precipitation p (mm) is. */
    static float arid(float t, float p) {
        return smoothstep(450f, 250f, p) * smoothstep(2f, 8f, t);
    }

    /**
     * As {@link #arid}, but warm desert country (mesas and hoodoos): rain over the evaporative demand the biome
     * classifier uses for trees ({@link BiomeClassifier}), where it makes desert or dry savanna, in warm climates. The
     * old test (under 420 mm, over 9-15 deg C) let mesas into temperate country the classifier covers with sparse
     * forest (Calvin, Oct 28, X 758 Z 3186: a terraced mesa in the middle of a forest).
     *
     * @param tSeason temperature seasonality (standard deviation x 100, as in the climate maps), or NaN
     */
    static float hotArid(float t, float p, float tSeason) {
        float tStd = Float.isNaN(tSeason) ? 0f : tSeason / 100f;
        float tEff = Math.max(0f, t + 0.5f * tStd);
        float pet = Math.max(250f, 250f + 25f * tEff + 0.7f * tEff * tEff);
        // Desert (no trees) below 0.2; savanna up to ~0.5; the mesas fade out across the dry edge of the savanna.
        return smoothstep(0.32f, 0.2f, p / pet) * smoothstep(17f, 20f, t);
    }

    // ---- Mesas ----

    /**
     * Red desert (the badlands mesa biome) over the hot, arid ground of the mesa zones, its hills terraced into mesas.
     *
     * @param climate the tile's climate (temperature at 0, precipitation at 2 * H * W)
     */
    public static void mesas(float[] elev, short[] biomes, float[] climate, float[] riverDist,
                             java.util.function.Supplier<float[]> riverFloor, int i1, int j1, int H, int W,
                             float metresPerBlock) {
        if (climate == null) return;
        float[] floor = null;
        boolean floorAsked = false;
        int HW = H * W;
        float[] at = new float[2];
        for (int k = 0; k < HW; k++) {
            float e = elev[k];
            if (e < 4f || BiomeClassifier.isOceanBiome(biomes[k])) continue;
            float a = hotArid(climate[k], climate[2 * HW + k], climate[HW + k]);
            if (a <= 0f) continue;
            int r = k / W, c = k % W;
            float wx = (j1 + c) * metresPerBlock, wz = (i1 + r) * metresPerBlock;
            BiomePatches.warp(wx, wz, at);
            float zone = smoothstep(MESA_ZONE_LEVEL, MESA_ZONE_LEVEL + 0.05f, MESA_ZONE.GetNoise(at[0], at[1]));
            if (zone <= 0f) continue;
            // The biome stops at woods and oases, the terraces don't: ending them there would leave walls round each one.
            if (isDryGround(biomes[k]) && zone * a > 0.3f + 0.2f * BiomeClassifier.edgeNoise(wx, wz)) {
                biomes[k] = RegionalBiomes.BADLANDS_MESA;
            }
            float raw = zone * a * smoothstep(250f, 500f, e);
            // Full strength over most of a mesa zone: half-strength terraces were low ledges like ripples (Calvin, Oct 26).
            float w = smoothstep(0.15f, 0.5f, raw);
            if (w <= 0f) continue;
            if (!floorAsked) {
                floorAsked = true;
                floor = riverFloor == null ? null : riverFloor.get();
            }
            // Without base levels (rivers off or unavailable), the old ~3-pixel fade around channels. With them, no fade
            // at all (Dec 20, second pass): ground beside a river is terraced like any other ground, and the carver cuts
            // the river down to it. Any strip treated differently along a channel stood above the benches beyond it.
            if (floor == null && riverDist != null) w *= awayFromChannel(riverDist[k], 0.8f, 3f);
            if (w <= 0f) continue;
            // Level strata (Dec 19): the layers' boundaries are fixed heights, the same everywhere but for a slow
            // regional dip, so every bench is level. The layer thickness and offset used to vary with position over
            // 2 km; since a bench's height is its layer number times the thickness (6-10 layers up), the benches tilted
            // by up to ~1 m per m and the terraces became a sawtooth of steep ramps and backward steps (Calvin, Dec 19).
            float dip = MESA_DIP_M * MESA_DIP.GetNoise(wx, wz);
            float terraced = dip + terrace(e - dip);
            // Base level (Dec 20): never terrace a bench below the lowest ground around it. The terraces only lower ground (to the foot of each layer) while rivers keep the hydrology's water
            // levels, so the ground left untouched along each channel stood up to a layer (85-155 m) over the benches
            // beyond: banks built up along every river through the mesas (Calvin, Dec 20). The first fix also held the
            // ground within 4-10 pixels of a river at its water level; wherever the lowest ground nearby lay below the
            // river (downstream, a side valley) that hold was itself a raised strip, stepping down away from the river
            // (Calvin, Dec 20 evening: still staircases up to the rivers). Now nothing is held for a river: the floor
            // is the lowest ground nearby, the same for every column, and rivers dig down to whatever ground is beside
            // them. Flat plains stay level, and steep mesa country is unchanged.
            if (floor != null && floor[k] > NO_FLOOR) terraced = Math.max(terraced, Math.min(e, floor[k]));
            elev[k] = e + (terraced - e) * w;
        }
    }

    /**
     * Mesa base level (see {@code LocalTerrainProvider.mesaRiverFloor}): the window (native pixels each way, ~1.2 km)
     * over which the lowest ground sets the floor below which no bench is cut.
     */
    public static final int MESA_BASE_RADIUS_PX = 40;
    /** "No floor here" in {@code mesaRiverFloor}'s result. */
    public static final float NO_FLOOR = -1e5f;
    /** Mesa strata: thickness range (m) of each layer, and how far the regional dip lifts or lowers them all (m). */
    static final float MESA_LAYER_MIN_M = 85f, MESA_LAYER_ADD_M = 70f, MESA_DIP_M = 60f;
    /** Lowest stratum boundary (m) and the boundaries from there up, thicknesses hashed per layer. */
    private static final float MESA_BASE_M = -1000f;
    private static final float[] MESA_BOUNDS = mesaBounds();

    private static float[] mesaBounds() {
        java.util.ArrayList<Float> b = new java.util.ArrayList<>();
        float y = MESA_BASE_M;
        for (int n = 0; y < 12000f; n++) {
            b.add(y);
            y += MESA_LAYER_MIN_M + MESA_LAYER_ADD_M * unit(hash(n, 0, 0x3E5AL), 1);
        }
        b.add(y);
        float[] out = new float[b.size()];
        for (int i = 0; i < out.length; i++) out[i] = b.get(i);
        return out;
    }

    /**
     * Height {@code e} (m) remapped onto the strata: the lower 95% of each layer is a nearly flat bench, the top 5% a
     * cliff (the cap rock's edge). The cliff takes only that share of the old slope's width, so even on gentle hills it
     * is near vertical; with 14% it was a 30-40 degree bank, and the hills read as rippled ledges rather than mesas.
     * Monotone in {@code e}.
     */
    static float terrace(float e) {
        float[] b = MESA_BOUNDS;
        if (e <= b[0] || e >= b[b.length - 1]) return e;
        int lo = 0, hi = b.length - 1;   // b[lo] <= e < b[hi]
        while (hi - lo > 1) {
            int mid = (lo + hi) >>> 1;
            if (b[mid] <= e) lo = mid; else hi = mid;
        }
        float base = b[lo], step = b[hi] - b[lo], f = (e - base) / step;
        float g = f < 0.95f ? 0.05f * f / 0.95f : 0.05f + 0.95f * smoothstep(0.95f, 1f, f);
        return base + step * g;
    }

    /** Open, dry ground the red desert can take over: not forests, shores, river woods, oases or other landforms. */
    private static boolean isDryGround(short b) {
        return b == BiomeClassifier.DESERT || b == BiomeClassifier.GROVE || b == BiomeClassifier.SAVANNA
                || b == BiomeClassifier.SAVANNA_PLATEAU || b == BiomeClassifier.WINDSWEPT_SAVANNA
                || b == BiomeClassifier.WINDSWEPT_HILLS || b == BiomeClassifier.WINDSWEPT_GRAVELLY_HILLS
                || b == BiomeClassifier.STONY_PEAKS || b == BiomeClassifier.SUNFLOWER_PLAINS || b == RegionalBiomes.STEPPE
                || b == RegionalBiomes.TALLGRASS_PRAIRIE || b == RegionalBiomes.ROCKY_DESERT
                || b == RegionalBiomes.PAINTED_MOUNTAINS || b == RegionalBiomes.MEDITERRANEAN_SCRUB;
    }

    // ---- Canyons ----

    /**
     * One river segment from the hydrology, from a channel pixel to the one downstream of it (native pixel centres),
     * with its water level (m), canyon half-width (native pixels) and canyon weight (0..1) at each end.
     */
    public record Segment(float ax, float az, float bx, float bz, float levelA, float levelB, float hwA, float hwB,
                          float wA, float wB, float rimA, float rimB, long hash) {}

    /** Canyon half-width (native pixels) for a channel of class {@code cls} and size (1 stream .. 3 main), at pixel (i, j). */
    public static float halfWidth(float size, int i, int j) {
        float s = Math.max(1f, Math.min(3f, size));
        float hw = s < 2f ? CANYON_HW_STREAM + (CANYON_HW_RIVER - CANYON_HW_STREAM) * (s - 1f)
                : CANYON_HW_RIVER + (CANYON_HW_MAIN - CANYON_HW_RIVER) * (s - 2f);
        return hw * (0.8f + 0.4f * unit(hash(i, j, 0xCA1L), 1));
    }

    /** Canyon weight (0..1) at native pixel (i, j) with climate t, p. */
    public static float canyonWeight(int i, int j, float t, float p) {
        float a = arid(t, p);
        if (a <= 0f) return 0f;
        float m = WorldPipelineModelConfig.nativeResolution();
        return a * smoothstep(CANYON_ZONE_LEVEL, CANYON_ZONE_LEVEL + 0.12f, CANYON_ZONE.GetNoise(j * m, i * m));
    }

    /**
     * Cuts the canyons of {@code segments} into the tile's ground (blocks; world block (i1 + r, j1 + c) at r * W + c).
     * The canyon's surface is worked out at native pixels (the lowest of every segment's profile there) and
     * interpolated to blocks at a position jittered by ~half a pixel of noise, which roughens the cliff lines. Columns
     * inside a canyon (cut or not, so the risers too) get the canyon biome.
     */
    public static void canyons(float[] elev, short[] biomes, List<Segment> segments, int i1, int j1, int H, int W,
                               int scale) {
        canyons(elev, biomes, segments, i1, j1, H, W, scale, MODE_CANYON, null);
    }

    /** As above, kept to the valley walls the model drew ({@link #wallMask}) when {@code field} is given. */
    public static void canyons(float[] elev, short[] biomes, List<Segment> segments, int i1, int j1, int H, int W,
                               int scale, Field field) {
        canyons(elev, biomes, segments, i1, j1, H, W, scale, MODE_CANYON, field);
    }

    /** Ground steeper than this (rise over run) is a canyon wall; fully from the second value. */
    static final float CANYON_WALL_SLOPE_MIN = 0.12f, CANYON_WALL_SLOPE_FULL = 0.24f;
    /** How far past the walls a canyon reaches (native pixels): over the rim and onto the floor at their foot. */
    static final int CANYON_WALL_REACH_PX = 2;
    /** Near the river (inner 40% of the half-width) a canyon's floor joins it if walls are within this many pixels. */
    static final int CANYON_FLOOR_REACH_PX = 4;

    /**
     * Canyon walls (0..1) on the native grid {@code nh x nw} whose cell (0, 0) is native pixel (ni0, nj0): how steep the
     * model's ground is at or within {@code R} pixels of each pixel ({@link #CANYON_WALL_REACH_PX} for the walls,
     * {@link #CANYON_FLOOR_REACH_PX} for the floor near the river, so a narrow floor between walls stays canyon).
     *
     * <p>Dec 18 (Calvin: canyons formed as perfect circles and spanned flat ground). A canyon's reach around its river
     * is a radius from the highest ground anywhere around it, up to a kilometre; on flat ground with no rim in reach
     * that radius was the maximum, so the canyon biome and its terraces filled a disc. Now a canyon takes only its
     * valley's walls and a little past them (over the rim, and the floor at their foot), so it follows the slopes the
     * model drew and stays off open ground. From the tile's model ground with its margin, so tiles agree.
     */
    static float[] wallMask(Field field, int ni0, int nj0, int nh, int nw, int scale, int R) {
        float res = WorldPipelineModelConfig.nativeResolution();
        int B = R + 1, gh = nh + 2 * B, gw = nw + 2 * B;
        float[] g = new float[gh * gw];
        for (int r = 0; r < gh; r++) {
            for (int c = 0; c < gw; c++) {
                g[r * gw + c] = field.ground((ni0 - B + r + 0.5f) * scale, (nj0 - B + c + 0.5f) * scale);
            }
        }
        float[] steep = new float[gh * gw];
        for (int r = 1; r < gh - 1; r++) {
            for (int c = 1; c < gw - 1; c++) {
                float sx = (g[r * gw + c + 1] - g[r * gw + c - 1]) / (2f * res);
                float sz = (g[(r + 1) * gw + c] - g[(r - 1) * gw + c]) / (2f * res);
                steep[r * gw + c] = smoothstep(CANYON_WALL_SLOPE_MIN, CANYON_WALL_SLOPE_FULL, (float) Math.sqrt(sx * sx + sz * sz));
            }
        }
        float[] out = new float[nh * nw];
        for (int r = 0; r < nh; r++) {
            for (int c = 0; c < nw; c++) {
                float m = 0f;
                for (int dr = -R; dr <= R && m < 1f; dr++) {
                    for (int dc = -R; dc <= R; dc++) {
                        if (dr * dr + dc * dc > R * R + 1) continue;
                        m = Math.max(m, steep[(r + B + dr) * gw + c + B + dc]);
                    }
                }
                out[r * nw + c] = m;
            }
        }
        return out;
    }

    /**
     * As above; {@code yosemite} cuts Yosemite valleys instead (biomes plan v1.4 round D): a U-shaped glacial valley
     * with a broad flat floor (the inner 35% of its half-width), sheer granite walls rising most of the way to the rim
     * within the next 12%, and rounded domes above. Only valleys at least 250-500 m deep.
     */
    public static void canyons(float[] elev, short[] biomes, List<Segment> segments, int i1, int j1, int H, int W,
                               int scale, boolean yosemite) {
        canyons(elev, biomes, segments, i1, j1, H, W, scale, yosemite ? MODE_YOSEMITE : MODE_CANYON, null);
    }

    /** What {@link #canyons} cuts: canyons or Yosemite valleys. */
    static final int MODE_CANYON = 0, MODE_YOSEMITE = 1;

    private static void canyons(float[] elev, short[] biomes, List<Segment> segments, int i1, int j1, int H, int W,
                                int scale, int mode, Field field) {
        boolean yosemite = mode == MODE_YOSEMITE;
        if (segments.isEmpty()) return;
        float metresPerBlock = WorldPipelineModelConfig.nativeResolution() / scale;
        final float NONE = 1e9f;
        int ni0 = Math.floorDiv(i1, scale) - 2, nj0 = Math.floorDiv(j1, scale) - 2;
        int nh = Math.floorDiv(i1 + H - 1, scale) + 3 - ni0 + 1, nw = Math.floorDiv(j1 + W - 1, scale) + 3 - nj0 + 1;
        float[] walls = field != null ? wallMask(field, ni0, nj0, nh, nw, scale, CANYON_WALL_REACH_PX) : null;
        float[] floors = field != null ? wallMask(field, ni0, nj0, nh, nw, scale, CANYON_FLOOR_REACH_PX) : null;
        float[] tn = new float[nh * nw], in = new float[nh * nw];
        java.util.Arrays.fill(tn, NONE);
        boolean any = false;
        for (Segment s : segments) {
            float hwMax = Math.max(s.hwA(), s.hwB()) * CANYON_LOOK;
            int r0 = Math.max(0, (int) Math.floor(Math.min(s.az(), s.bz()) - hwMax) - ni0);
            int r1 = Math.min(nh - 1, (int) Math.ceil(Math.max(s.az(), s.bz()) + hwMax) - ni0);
            int c0 = Math.max(0, (int) Math.floor(Math.min(s.ax(), s.bx()) - hwMax) - nj0);
            int c1 = Math.min(nw - 1, (int) Math.ceil(Math.max(s.ax(), s.bx()) + hwMax) - nj0);
            if (r0 > r1 || c0 > c1) continue;
            float ex = s.bx() - s.ax(), ez = s.bz() - s.az(), l2 = ex * ex + ez * ez;
            // Shares of the canyon's depth taken by the inner gorge and the middle cliffs (the upper cliffs take the rest).
            float f1 = 0.2f + 0.1f * unit(s.hash(), 2), f2 = 0.25f + 0.1f * unit(s.hash(), 3);
            for (int r = r0; r <= r1; r++) {
                float z = ni0 + r + 0.5f;
                for (int c = c0; c <= c1; c++) {
                    float x = nj0 + c + 0.5f;
                    float t = l2 > 0f ? Math.max(0f, Math.min(1f, ((x - s.ax()) * ex + (z - s.az()) * ez) / l2)) : 0f;
                    float qx = s.ax() + t * ex - x, qz = s.az() + t * ez - z;
                    float d = (float) Math.sqrt(qx * qx + qz * qz);
                    float hw = s.hwA() + (s.hwB() - s.hwA()) * t;
                    float u = d / hw;
                    if (u >= CANYON_LOOK) continue;
                    float w = s.wA() + (s.wB() - s.wA()) * t;
                    if (w <= 0f) continue;
                    float level = s.levelA() + (s.levelB() - s.levelA()) * t;
                    float depth = Math.max(0f, s.rimA() + (s.rimB() - s.rimA()) * t - level);
                    // Only deep valleys become canyons: shallow ones (grassland streams) were flagged as canyon too.
                    w *= yosemite ? smoothstep(250f, 500f, depth) : smoothstep(80f, 200f, depth);
                    if (walls != null) {
                        int kk = r * nw + c;
                        w *= Math.max(walls[kk], floors[kk] * (1f - smoothstep(0.3f, 0.45f, u)));
                    }
                    if (w <= 0f) continue;
                    float tgt = level + (1f - w) * 600f + (yosemite ? uProfile(u, depth) : profile(u, depth, f1, f2));
                    int k = r * nw + c;
                    if (tgt < tn[k]) tn[k] = tgt;
                    float inside = w * (1f - smoothstep(0.9f, 1.05f, u));
                    if (inside > in[k]) in[k] = inside;
                    any = true;
                }
            }
        }
        if (!any) return;
        for (int r = 0; r < H; r++) {
            for (int c = 0; c < W; c++) {
                float fz = (i1 + r + 0.5f) / scale - 0.5f - ni0, fx = (j1 + c + 0.5f) / scale - 0.5f - nj0;
                int z0 = (int) Math.floor(fz), x0 = (int) Math.floor(fx);
                // Skip blocks no canyon comes near (all four corners empty).
                if (tn[z0 * nw + x0] >= NONE && tn[z0 * nw + x0 + 1] >= NONE && tn[(z0 + 1) * nw + x0] >= NONE
                        && tn[(z0 + 1) * nw + x0 + 1] >= NONE) continue;
                float wx = (j1 + c) * metresPerBlock, wz = (i1 + r) * metresPerBlock;
                fz += 0.55f * CANYON_WALL.GetNoise(wx, wz);
                fx += 0.55f * CANYON_WALL.GetNoise(wz + 5000f, wx - 3000f);
                fz = Math.max(0f, Math.min(nh - 1.001f, fz));
                fx = Math.max(0f, Math.min(nw - 1.001f, fx));
                z0 = (int) fz; x0 = (int) fx;
                float tz = fz - z0, tx = fx - x0;
                float tgt = bilerp(tn, nw, z0, x0, tz, tx);
                int k = r * W + c;
                if (BiomeClassifier.isOceanBiome(biomes[k])) continue;
                if (tgt < elev[k]) elev[k] = tgt;
                if (bilerp(in, nw, z0, x0, tz, tx) > 0.4f) biomes[k] = yosemite ? RegionalBiomes.YOSEMITE : RegionalBiomes.CANYON;
            }
        }
    }

    private static float bilerp(float[] g, int w, int r0, int c0, float tr, float tc) {
        float a = g[r0 * w + c0], b = g[r0 * w + c0 + 1], c = g[(r0 + 1) * w + c0], d = g[(r0 + 1) * w + c0 + 1];
        return (a * (1 - tc) + b * tc) * (1 - tr) + (c * (1 - tc) + d * tc) * tr;
    }

    /**
     * Height (m) of a canyon's walls over its river at u half-widths out, for a canyon {@code depth} deep (its rim over
     * the river): a floor, the inner gorge (share f1 of the depth), a broad bench, the middle cliffs (f2), another bench,
     * the upper cliffs up to the rim, then steeply on (far over any rim).
     */
    static float profile(float u, float depth, float f1, float f2) {
        float bench = Math.min(8f, 0.03f * depth);
        float f3 = Math.max(0f, 1f - f1 - f2) * depth - 2f * bench;
        float g = f1 * depth * smoothstep(0.10f, 0.17f, u)
                + bench * smoothstep(0.17f, 0.45f, u)
                + f2 * depth * smoothstep(0.45f, 0.53f, u)
                + bench * smoothstep(0.53f, 0.75f, u)
                + f3 * smoothstep(0.75f, 0.83f, u)
                + 10f * smoothstep(0.83f, 1f, u);
        if (u > 1f) g += (u - 1f) * 6000f;
        return g;
    }

    /** A Yosemite valley's walls (m over its river) at u half-widths out: floor, sheer walls, domes, then steeply on. */
    static float uProfile(float u, float depth) {
        float g = 4f * smoothstep(0f, 0.35f, u)
                + 0.85f * depth * smoothstep(0.35f, 0.47f, u)
                + 0.15f * depth * smoothstep(0.47f, 0.95f, u);
        if (u > 1f) g += (u - 1f) * 6000f;
        return g;
    }

    // ---- Yosemite and Yellowstone, placed only where the terrain already suits them (Oct 27) ----

    /**
     * Yosemite and its lowlands along the river corridors of {@code segments} (see {@link #YOSEMITE_SPREAD_M}: each
     * segment's half-width is already its corridor's, and its weight already fades with the distance to the nearest
     * qualifying valley). Nothing is cut or raised. Each native pixel keeps the strongest corridor over it as
     * score = weight x (1 - distance / corridor); a block is Yosemite where the score passes a threshold shifted by
     * noise, so the border is ragged at two scales. Inside, low gentle ground (under 22% of the valley's depth over
     * its river, slope under 0.4) becomes the lowlands and the rest the cliffs.
     */
    public static void yosemiteBiomes(float[] elev, short[] biomes, List<Segment> segments, Field field, int i1, int j1,
                                      int H, int W, int scale) {
        if (segments.isEmpty()) return;
        float res = WorldPipelineModelConfig.nativeResolution(), metresPerBlock = res / scale;
        int ni0 = Math.floorDiv(i1, scale) - 2, nj0 = Math.floorDiv(j1, scale) - 2;
        int nh = Math.floorDiv(i1 + H - 1, scale) + 3 - ni0 + 1, nw = Math.floorDiv(j1 + W - 1, scale) + 3 - nj0 + 1;
        float[] sc = new float[nh * nw], lv = new float[nh * nw], dp = new float[nh * nw];
        boolean any = false;
        for (Segment s : segments) {
            float hwMax = Math.max(s.hwA(), s.hwB());
            int r0 = Math.max(0, (int) Math.floor(Math.min(s.az(), s.bz()) - hwMax) - ni0);
            int r1 = Math.min(nh - 1, (int) Math.ceil(Math.max(s.az(), s.bz()) + hwMax) - ni0);
            int c0 = Math.max(0, (int) Math.floor(Math.min(s.ax(), s.bx()) - hwMax) - nj0);
            int c1 = Math.min(nw - 1, (int) Math.ceil(Math.max(s.ax(), s.bx()) + hwMax) - nj0);
            if (r0 > r1 || c0 > c1) continue;
            float ex = s.bx() - s.ax(), ez = s.bz() - s.az(), l2 = ex * ex + ez * ez;
            for (int r = r0; r <= r1; r++) {
                float z = ni0 + r + 0.5f;
                for (int c = c0; c <= c1; c++) {
                    float x = nj0 + c + 0.5f;
                    float t = l2 > 0f ? Math.max(0f, Math.min(1f, ((x - s.ax()) * ex + (z - s.az()) * ez) / l2)) : 0f;
                    float qx = s.ax() + t * ex - x, qz = s.az() + t * ez - z;
                    float hw = s.hwA() + (s.hwB() - s.hwA()) * t;
                    float u = (float) Math.sqrt(qx * qx + qz * qz) / hw;
                    if (u >= 1f) continue;
                    float w = s.wA() + (s.wB() - s.wA()) * t;
                    float score = w * (1f - u);
                    int k = r * nw + c;
                    if (score > sc[k]) {
                        sc[k] = score;
                        float level = s.levelA() + (s.levelB() - s.levelA()) * t;
                        lv[k] = level;
                        dp[k] = Math.max(150f, s.rimA() + (s.rimB() - s.rimA()) * t - level);
                        any = true;
                    }
                }
            }
        }
        if (!any) return;
        float g = Math.max(1f, 20f / metresPerBlock);
        for (int r = 0; r < H; r++) {
            for (int c = 0; c < W; c++) {
                float fz = (i1 + r + 0.5f) / scale - 0.5f - ni0, fx = (j1 + c + 0.5f) / scale - 0.5f - nj0;
                fz = Math.max(0f, Math.min(nh - 1.001f, fz));
                fx = Math.max(0f, Math.min(nw - 1.001f, fx));
                int z0 = (int) fz, x0 = (int) fx;
                float tz = fz - z0, tx = fx - x0;
                float score = bilerp(sc, nw, z0, x0, tz, tx);
                if (score <= 0.02f) continue;
                float wx = (j1 + c) * metresPerBlock, wz = (i1 + r) * metresPerBlock;
                float edge = 0.3f + 0.2f * YOSEMITE_EDGE.GetNoise(wx, wz) + 0.08f * YOSEMITE_EDGE_FINE.GetNoise(wx, wz);
                if (score <= edge) continue;
                int k = r * W + c;
                short b = biomes[k];
                if (BiomeClassifier.isOceanBiome(b) || b == RegionalBiomes.GLACIER) continue;
                // The valley the nearest pixel belongs to: river level and depth.
                int kn = Math.round(fz) * nw + Math.round(fx);
                float depth = dp[kn] > 0f ? dp[kn] : 150f;
                float rel = (elev[k] - lv[kn]) / depth;
                float cz = i1 + r + 0.5f, cx = j1 + c + 0.5f;
                float sx = (field.ground(cz, cx + g) - field.ground(cz, cx - g)) / (2f * g * metresPerBlock);
                float sz = (field.ground(cz + g, cx) - field.ground(cz - g, cx)) / (2f * g * metresPerBlock);
                float slope = (float) Math.sqrt(sx * sx + sz * sz);
                biomes[k] = rel < 0.22f && slope < 0.4f ? RegionalBiomes.YOSEMITE_LOWLANDS : RegionalBiomes.YOSEMITE;
            }
        }
    }

    private static final FastNoiseLite YELLOWSTONE_ZONE = noise(7433, 1f / 14000f, 2);
    /** Zone level for Yellowstone (a few percent of the world in the zone). */
    static final float YELLOWSTONE_ZONE_LEVEL = 0.6f;

    /**
     * Yellowstone (Terralith's): in rare zones, on cool, wet-enough uplands (mean temperature about -2 to 10 C, at least
     * 300 mm a year) whose ground is already gently rolling (under about 100 m of relief within four native pixels) and
     * well above the sea. Biome only; nothing is reshaped. Geothermal basins keep their own biome (set after this).
     */
    public static void yellowstoneBiomes(short[] biomes, Field field, int i1, int j1, int H, int W, int scale) {
        float res = WorldPipelineModelConfig.nativeResolution(), metresPerBlock = res / scale;
        float[] at = new float[2];
        float ring = 4f * scale;   // four native pixels, inside every tile's model-ground margin
        for (int r = 0; r < H; r++) {
            for (int c = 0; c < W; c++) {
                float cz = i1 + r + 0.5f, cx = j1 + c + 0.5f;
                BiomePatches.warp(cx * metresPerBlock, cz * metresPerBlock, at);
                float zone = smoothstep(YELLOWSTONE_ZONE_LEVEL, YELLOWSTONE_ZONE_LEVEL + 0.1f,
                        YELLOWSTONE_ZONE.GetNoise(at[0], at[1]));
                if (zone <= 0f) continue;
                int k = r * W + c;
                short b = biomes[k];
                if (BiomeClassifier.isOceanBiome(b) || b == RegionalBiomes.GLACIER) continue;
                float t = field.temp(cz, cx), p = field.precip(cz, cx);
                float climate = smoothstep(-3f, 0f, t) * (1f - smoothstep(8f, 11f, t)) * smoothstep(250f, 400f, p);
                if (climate * zone <= 0.5f) continue;
                float g0 = field.ground(cz, cx), lo = g0, hi = g0;
                for (int a = 0; a < 8; a++) {
                    double ang = a * Math.PI / 4;
                    for (float rr : new float[]{ring * 0.5f, ring}) {
                        float gv = field.ground(cz + (float) (rr * Math.sin(ang)), cx + (float) (rr * Math.cos(ang)));
                        lo = Math.min(lo, gv);
                        hi = Math.max(hi, gv);
                    }
                }
                float terrain = (1f - smoothstep(70f, 130f, hi - lo)) * smoothstep(150f, 300f, g0);
                if (zone * climate * terrain > 0.5f) biomes[k] = RegionalBiomes.YELLOWSTONE;
            }
        }
    }

    private static final FastNoiseLite YOSEMITE_ZONE = noise(7411, 1f / 9000f, 2);
    /**
     * Zone level for Yosemite valleys. Oct 27 (Calvin: too rare): 0.35, so about 22% of the world is in a zone and 14% at
     * full strength (was 0.55: 10% and 5%).
     */
    static final float YOSEMITE_ZONE_LEVEL = 0.35f;

    /** The Yosemite zone alone (0..1) at native pixel (i, j), without the climate: a cheap test for skipping work. */
    public static float yosemiteZone(int i, int j) {
        float m = WorldPipelineModelConfig.nativeResolution();
        return smoothstep(YOSEMITE_ZONE_LEVEL, YOSEMITE_ZONE_LEVEL + 0.12f, YOSEMITE_ZONE.GetNoise(j * m, i * m));
    }

    /**
     * Whether a channel pixel is a Yosemite seed: a valley at least 200-360 m deep with walls averaging 0.38-0.6 or
     * steeper up to three quarters of its depth (the test Yosemite always used), in a Yosemite zone with the right
     * climate. {@code weight} is {@link #yosemiteWeight}; rim and half-width as {@code canyonShape} gives them.
     */
    public static boolean yosemiteSeed(float weight, float level, float rim, float hwPx) {
        if (weight <= 0f) return false;
        float res = WorldPipelineModelConfig.nativeResolution();
        float depth = Math.max(0f, rim - level);
        float wall = 0.75f * depth / Math.max(1f, hwPx * res);
        return weight * smoothstep(200f, 360f, depth) * smoothstep(0.38f, 0.6f, wall) > 0.5f;
    }

    /**
     * Dec 18 (Calvin: Yosemite formed as round patches; "where it forms, make the biome much larger, following along
     * rivers and streams, and make the border noisier"). A Yosemite starts in a qualifying valley ({@link #yosemiteSeed})
     * and spreads along the rivers and streams within {@link #YOSEMITE_SPREAD_M} of it, fading over the last 40%,
     * each channel carrying a corridor {@link #YOSEMITE_CORRIDOR_MIN_PX}-{@link #YOSEMITE_CORRIDOR_MAX_PX} native pixels
     * wide on each side (its valley's half-width x {@link #YOSEMITE_CORRIDOR_FACTOR}), with a ragged noise edge.
     */
    public static final float YOSEMITE_SPREAD_M = 5000f;
    public static final float YOSEMITE_CORRIDOR_MIN_PX = 16f, YOSEMITE_CORRIDOR_MAX_PX = 48f, YOSEMITE_CORRIDOR_FACTOR = 1.5f;
    /** Edge noise for Yosemite's border: broad lobes and fine raggedness (world metres). */
    private static final FastNoiseLite YOSEMITE_EDGE = noise(7412, 1f / 900f, 3);
    private static final FastNoiseLite YOSEMITE_EDGE_FINE = noise(7413, 1f / 140f, 2);

    /** Yosemite weight (0..1) at native pixel (i, j) with climate t, p: temperate, wet mountains in Yosemite zones. */
    public static float yosemiteWeight(int i, int j, float t, float p) {
        float climate = smoothstep(1f, 5f, t) * (1f - smoothstep(13f, 17f, t)) * smoothstep(300f, 550f, p);
        if (climate <= 0f) return 0f;
        float m = WorldPipelineModelConfig.nativeResolution();
        return climate * smoothstep(YOSEMITE_ZONE_LEVEL, YOSEMITE_ZONE_LEVEL + 0.12f, YOSEMITE_ZONE.GetNoise(j * m, i * m));
    }

    /** Most a canyon cuts (m): its rim over the river is capped at this. */
    static final float CANYON_MAX_DEPTH_M = 1500f;

    // ---- Dunes ----

    /**
     * Dune ridges on flat desert in erg zones (only raises).
     *
     * @param up    upsampled ground (m) with the tile's margin (for the slope test)
     * @param cropI row in {@code up} of the tile's first row
     * @param cropJ column in {@code up} of the tile's first column
     */
    public static void dunes(float[] elev, short[] biomes, float[] riverDist, float[][] up, int cropI, int cropJ, int i1,
                             int j1, int H, int W, float metresPerBlock) {
        for (int r = 0; r < H; r++) {
            for (int c = 0; c < W; c++) {
                int k = r * W + c;
                if (biomes[k] != BiomeClassifier.DESERT) continue;
                float e = elev[k];
                if (e < 4f) continue;
                float wx = (j1 + c) * metresPerBlock, wz = (i1 + r) * metresPerBlock;
                float zone = smoothstep(ERG_ZONE_LEVEL, ERG_ZONE_LEVEL + 0.15f, ERG_ZONE.GetNoise(wx, wz));
                if (zone <= 0f) continue;
                // Flat ground only: the smooth ground's spread over a ring 1 and 2 steps of ~2 native pixels out
                // (Dec 19). It was a central difference, which reads zero on every ridge crest and valley axis (the two
                // sides cancel), so in hilly desert dunes rose only along those lines as thin fins up to ~10 blocks
                // tall (Calvin, at a dev world's spawn). The spread is large there, as on any slope.
                int si = cropI + r, sj = cropJ + c, g = Math.max(2, (int) (60f / metresPerBlock));
                float lo = up[si][sj], hi = lo;
                for (int ring = 1; ring <= 2; ring++) {
                    int d = ring * g, dd = (int) (d * 0.7071f);
                    float[] v = {up[si][sj + d], up[si][sj - d], up[si + d][sj], up[si - d][sj],
                            up[si + dd][sj + dd], up[si + dd][sj - dd], up[si - dd][sj + dd], up[si - dd][sj - dd]};
                    for (float x : v) { lo = Math.min(lo, x); hi = Math.max(hi, x); }
                }
                float spread = (hi - lo) / (4f * g * metresPerBlock);   // a plane's slope; half that on a crest
                float flat = 1f - smoothstep(0.03f, 0.08f, spread);
                // Dec 20: faded over 1.5-7 native pixels (was 1-4): dunes up to 16 blocks tall ended in steep sand
                // walls lining desert rivers.
                if (riverDist != null) flat *= awayFromChannel(riverDist[k], DUNE_RIVER_NEAR_PX, DUNE_RIVER_FAR_PX);
                if (flat <= 0f) continue;
                // Dune shapes are sized in blocks, not metres (Dec 15, Calvin at scale 3: dunes 2-8 blocks tall over
                // ~90 blocks drew as tight rings of one-block sand steps). Their coordinates and heights are those of
                // the approved scale-6 look (5 m blocks) at every scale; at scales 1-2 the factor is capped so they
                // stay draa-sized (up to ~240 m) instead of ~500 m tall.
                float f = Math.min(metresPerBlock / DUNE_BLOCK_M, DUNE_MAX_FACTOR);
                wx = (j1 + c) * metresPerBlock / f;
                wz = (i1 + r) * metresPerBlock / f;
                // Ridges run north-south across a west wind, wandering, about 180 blocks apart. Dec 20: the phase is a
                // fixed-wavelength sweep plus bounded noise. It was the world position divided by a spacing that
                // varied with position, so its slope grew with distance from 0,0: fine near spawn (where every earlier
                // look was taken), 6 times too many ridges 10,000 blocks out, and walls of thin fins with 9-block
                // drops 40,000 blocks out, bent into rings along the spacing noise's contours (Calvin, Dec 20).
                double phase = (wx + DUNE_WARP_M * DUNE_WARP.GetNoise(wx, wz)) / (double) DUNE_SPACING_M
                        + DUNE_PHASE_VAR * DUNE_PHASE.GetNoise(wx, wz);
                float p = (float) (phase - Math.floor(phase));
                // A long smooth windward rise and a shorter lee slope, both eased at top and bottom: rounded hills.
                float h = p < DUNE_WINDWARD ? smoothstep(0f, DUNE_WINDWARD, p) : 1f - smoothstep(DUNE_WINDWARD, 1f, p);
                // Crests break into crescents and fade in and out along their length.
                float brk = 0.6f + 0.4f * DUNE_BREAK.GetNoise(wx * 0.4f, wz * 1.3f);
                float amp = DUNE_MIN_M + DUNE_ADD_M * (0.5f + 0.5f * DUNE_AMP.GetNoise(wx, wz));
                elev[k] = e + f * amp * h * brk * zone * flat;
            }
        }
    }

    // ---- Hoodoos ----

    /** Where the hoodoo pass may look up the model's smooth ground and climate outside the tile. */
    public interface Field {
        /** Smooth ground (m) at world block (bi, bj). */
        float ground(float bi, float bj);

        /** Temperature (deg C) at world block (bi, bj). */
        float temp(float bi, float bj);

        /** Precipitation (mm) at world block (bi, bj). */
        float precip(float bi, float bj);

        /** Temperature seasonality (standard deviation x 100, as in the climate maps) at world block (bi, bj), or NaN. */
        default float tSeason(float bi, float bj) {
            return Float.NaN;
        }
    }

    /**
     * Hoodoos: one candidate spire per 4-block cell (sized in blocks as at scale 6, see the method), in hoodoo zones on arid slopes; each column within
     * a spire's radius is raised by the spire's height times a flat-topped profile (columns judged on their own, so
     * the spire stands on whatever ground the tile has). Only on canyon, mesa, badlands and painted mountain columns.
     */
    public static void hoodoos(float[] elev, short[] biomes, float[] riverDist, Field field, int i1, int j1, int H, int W,
                               int scale) {
        float metresPerBlock = WorldPipelineModelConfig.nativeResolution() / scale;
        // Sized in blocks, like the dunes (Dec 19): in metres, at scale 3 a spire was a 1-block pin a few blocks tall,
        // and a field of them read as a bed of nails (Calvin). Every scale gets scale 6's spires (1-2 blocks wide, 3-14
        // tall, one candidate per 4 blocks), stretched at most 3 times.
        float size = Math.min(metresPerBlock / DUNE_BLOCK_M, DUNE_MAX_FACTOR);
        float cellM = 20f * size;
        int cell = Math.max(1, Math.round(cellM / metresPerBlock));
        float maxR = 9f * size / metresPerBlock + 1f;
        int m = (int) Math.ceil(maxR);
        for (int gi = Math.floorDiv(i1 - m, cell); gi <= Math.floorDiv(i1 + H + m, cell); gi++) {
            for (int gj = Math.floorDiv(j1 - m, cell); gj <= Math.floorDiv(j1 + W + m, cell); gj++) {
                long h = hash(gi, gj, 0x400D00L);
                if (unit(h, 1) > 0.35f) continue;
                float cz = (gi + 0.2f + 0.6f * unit(h, 2)) * cell, cx = (gj + 0.2f + 0.6f * unit(h, 3)) * cell;
                float wx = cx * metresPerBlock, wz = cz * metresPerBlock;
                if (HOODOO_ZONE.GetNoise(wx, wz) < HOODOO_ZONE_LEVEL) continue;
                if (hotArid(field.temp(cz, cx), field.precip(cz, cx), field.tSeason(cz, cx)) < 0.5f) continue;
                float g = Math.max(1f, 30f / metresPerBlock);
                float sx = (field.ground(cz, cx + g) - field.ground(cz, cx - g)) / (2f * g * metresPerBlock);
                float sz = (field.ground(cz + g, cx) - field.ground(cz - g, cx)) / (2f * g * metresPerBlock);
                float slope = (float) Math.sqrt(sx * sx + sz * sz);
                if (slope < 0.12f || slope > 1.6f) continue;
                float radius = (4f + 5f * unit(h, 4)) * size / metresPerBlock + 0.35f;
                float height = (15f + 55f * unit(h, 5) * unit(h, 6)) * size;
                for (int r = Math.max(0, (int) Math.floor(cz - radius) - i1); r <= Math.min(H - 1, (int) Math.ceil(cz + radius) - i1); r++) {
                    for (int c = Math.max(0, (int) Math.floor(cx - radius) - j1); c <= Math.min(W - 1, (int) Math.ceil(cx + radius) - j1); c++) {
                        float dx = j1 + c + 0.5f - cx, dz = i1 + r + 0.5f - cz;
                        float d = (float) Math.sqrt(dx * dx + dz * dz);
                        if (d >= radius) continue;
                        int k = r * W + c;
                        if (riverDist != null && riverDist[k] < 1.5f) continue;
                        short b = biomes[k];
                        if (b != RegionalBiomes.CANYON && b != RegionalBiomes.BADLANDS_MESA && b != BiomeClassifier.BADLANDS
                                && b != RegionalBiomes.PAINTED_MOUNTAINS) continue;
                        // Flat top, then the spire narrows toward its top: the outer columns stand lower.
                        float f = d / radius;
                        float prof = f < 0.45f ? 1f : 1f - 0.75f * smoothstep(0.45f, 1f, f);
                        elev[k] += height * prof;
                    }
                }
            }
        }
    }

    // ---- Helpers ----

    /** 0 on a channel (closer than {@code near} native pixels), rising to 1 at {@code far}. */
    public static float awayFromChannel(float distPx, float near, float far) {
        return smoothstep(near, far, distPx);
    }

    static long hash(int a, int b, long salt) {
        return (long) a * 0x9E3779B97F4A7C15L ^ (long) b * 0xC2B2AE3D27D4EB4FL ^ salt;
    }

    static float unit(long h, long salt) {
        long z = h + salt * 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        z ^= z >>> 31;
        return (z >>> 40) / (float) (1L << 24);
    }

    static float smoothstep(float e0, float e1, float v) {
        float t = Math.max(0f, Math.min(1f, (v - e0) / (e1 - e0)));
        return t * t * (3f - 2f * t);
    }
}
