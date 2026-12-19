package com.github.xandergos.terraindiffusionmc.explorer;

import com.github.xandergos.terraindiffusionmc.pipeline.BiomeClassifier;
import com.github.xandergos.terraindiffusionmc.infinitetensor.FloatTensor;
import com.github.xandergos.terraindiffusionmc.pipeline.LaplacianUtils;
import com.github.xandergos.terraindiffusionmc.pipeline.LocalTerrainProvider;
import com.github.xandergos.terraindiffusionmc.pipeline.WorldPipelineModelConfig;

/**
 * The explorer's "Climate" view of the coarse map: each coarse pixel's climate group (tropical, arid, temperate,
 * continental, polar), from the biome Orogeny's classifier gives its climate. The climate is built the way the
 * pipeline builds it for native pixels (sea-level temperature and lapse rate from a 15-pixel regression, the coarse
 * seasonality, rainfall and its variability), at the coarse pixel's mean elevation; the groups are the ones in the
 * biome survey (savanna counted as arid). Coastal currents and local relief are left out, so a coast or a valley can
 * differ from what is generated there; it is a map of the broad pattern.
 */
public final class ClimateGroups {
    private ClimateGroups() {
    }

    public static final byte OCEAN = 0, TROPICAL = 1, ARID = 2, TEMPERATE = 3, CONTINENTAL = 4, POLAR = 5, AZONAL = 6;
    public static final String[] NAMES = {"Ocean", "Tropical", "Arid", "Temperate", "Continental", "Polar", "Any climate"};
    /** Display colours (0..255 RGB) per group. */
    public static final int[][] COLORS = {
            {38, 70, 128}, {28, 140, 48}, {226, 186, 92}, {148, 206, 104}, {44, 104, 92}, {236, 242, 250}, {140, 140, 140}};

    /** Group of each biome id (digit per id, see NAMES); ids past the end or 0 are azonal. */
    private static final String GROUP_OF_BIOME = "033402303333344442244421112003325556330000000000005554444443343232333332114333322333256652221636341343251263333110044000000000000065661";

    static byte groupOf(int biome, float elev) {
        if (elev <= 0f) return OCEAN;
        if (biome < 0 || biome >= GROUP_OF_BIOME.length()) return AZONAL;
        int g = GROUP_OF_BIOME.charAt(biome) - '0';
        return g == 0 ? AZONAL : (byte) g;
    }

    private static final int WIN = 15, PAD = WIN / 2;

    /** Climate group of every coarse pixel in [ci0, ci1) x [cj0, cj1), row-major. */
    public static byte[] groups(int ci0, int ci1, int cj0, int cj1, long seed) throws Exception {
        int H = ci1 - ci0, W = cj1 - cj0;
        int cH = H + 2 * PAD, cW = W + 2 * PAD;
        FloatTensor slice = LocalTerrainProvider.getPipelineCoarse(ci0 - PAD, cj0 - PAD, ci1 + PAD, cj1 + PAD);
        float[][] m = new float[6][cH * cW];
        for (int ch = 0; ch < 6; ch++)
            for (int px = 0; px < cH * cW; px++) {
                float w = slice.data[6 * cH * cW + px];
                m[ch][px] = w > 1e-6f ? slice.data[ch * cH * cW + px] / w : 0f;
            }
        float[][] t2 = new float[cH][cW], e2 = new float[cH][cW];
        for (int r = 0; r < cH; r++)
            for (int c = 0; c < cW; c++) {
                float v = Math.max(0f, m[0][r * cW + c]);
                t2[r][c] = m[2][r * cW + c];
                e2[r][c] = v * v;
            }
        float[][][] lbt = LaplacianUtils.localBaselineTemperature(t2, e2, WIN, 0.02f);   // H x W
        int n = H * W;
        float[] elev = new float[n], clim = new float[7 * n];
        for (int r = 0; r < H; r++)
            for (int c = 0; c < W; c++) {
                int k = r * W + c, q = (r + PAD) * cW + c + PAD;
                float ce = m[0][q];
                float e = Math.signum(ce) * ce * ce;
                elev[k] = e;
                clim[k] = lbt[0][r][c] + lbt[1][r][c] * Math.max(0f, e);
                clim[n + k] = m[3][q];
                clim[2 * n + k] = m[4][q];
                clim[3 * n + k] = m[5][q];
                clim[4 * n + k] = lbt[1][r][c];
                clim[5 * n + k] = 0f;
                clim[6 * n + k] = e;
            }
        float[] pad = new float[(H + 2) * (W + 2)];
        for (int r = 0; r < H + 2; r++)
            for (int c = 0; c < W + 2; c++) {
                int rr = Math.max(0, Math.min(H - 1, r - 1)), cc = Math.max(0, Math.min(W - 1, c - 1));
                pad[r * (W + 2) + c] = elev[rr * W + cc];
            }
        int S = 32 * WorldPipelineModelConfig.latentCompression();
        float pixelM = S * WorldPipelineModelConfig.nativeResolution();
        short[] biomes = BiomeClassifier.classify(elev, clim, ci0 * S, cj0 * S, pad, H, W, pixelM, seed);
        byte[] out = new byte[n];
        for (int k = 0; k < n; k++) out[k] = groupOf(biomes[k], elev[k]);
        return out;
    }
}
