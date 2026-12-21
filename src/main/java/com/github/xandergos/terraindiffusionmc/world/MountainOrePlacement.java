package com.github.xandergos.terraindiffusionmc.world;

import com.github.xandergos.terraindiffusionmc.config.TerrainDiffusionConfig;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;

import java.util.function.Consumer;

/**
 * {@code orogeny:mountain_rock} (Dec 20): ores in Orogeny's mountains at vanilla's mountain rate.
 *
 * <p>Vanilla's ore ranges stop at Y 384 (iron) and 480 (emerald), and upper coal is spread from Y 136 to the top of the
 * world, which in Orogeny (top Y 2031) makes it about ten times thinner than in a vanilla world. Mountains here reach
 * Y 1000-2000, so their upper rock had almost no ore. This modifier places tries at a fixed density per block of height
 * ({@code per_256} tries per chunk per 256 blocks), from {@code from} (or the height of {@code from_metres} real-world
 * metres at the world's scale) up to the ground in each column. With {@code full_at} above {@code from} the density
 * ramps up linearly between the two, so it adds up with a vanilla triangle that falls away over the same heights to
 * a steady rate. Tries above the ground are dropped before any ore is tried, so tall worlds cost little.
 *
 * <p>Only acts in Orogeny worlds (the features are added to vanilla biomes too, where it places nothing), and only
 * while {@code ores.mountain} is on.
 *
 * <pre>{"type": "orogeny:mountain_rock", "per_256": 151.6, "from": 232, "full_at": 384}</pre>
 */
public record MountainOrePlacement(float per256, int from, int fullAt, int fromMetres) implements PlacementModifier {
    public static final MapCodec<MountainOrePlacement> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.floatRange(0f, 4096f).fieldOf("per_256").forGetter(MountainOrePlacement::per256),
            Codec.INT.optionalFieldOf("from", 0).forGetter(MountainOrePlacement::from),
            Codec.INT.optionalFieldOf("full_at", Integer.MIN_VALUE).forGetter(MountainOrePlacement::fullAt),
            Codec.INT.optionalFieldOf("from_metres", Integer.MIN_VALUE).forGetter(MountainOrePlacement::fromMetres)
    ).apply(i, MountainOrePlacement::new));

    @Override
    public void modify(PlacementContext context, RandomSource random, BlockPos origin, Consumer<BlockPos> output) {
        if (!(context.generator().getBiomeSource() instanceof TerrainDiffusionBiomeSource)) return;
        if (!TerrainDiffusionConfig.mountainOres()) return;
        int lo = fromMetres != Integer.MIN_VALUE
                ? HeightConverter.convertToMinecraftHeight((short) Math.min(Short.MAX_VALUE, fromMetres),
                WorldScaleManager.getCurrentScale())
                : from;
        lo = Math.max(lo, context.getMinY());
        int worldTop = context.level().getMaxY();
        if (lo > worldTop) return;
        int x0 = origin.getX() & ~15, z0 = origin.getZ() & ~15;
        // The highest ground in the chunk (corners, edges and centre) bounds the tries; each is then kept only where it
        // lands in rock, so the density per block below the ground is exact.
        int chunkTop = Integer.MIN_VALUE;
        for (int dx = 0; dx <= 15; dx += 5) {
            for (int dz = 0; dz <= 15; dz += 5) {
                chunkTop = Math.max(chunkTop, context.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x0 + dx, z0 + dz) - 1);
            }
        }
        // Sampled columns can miss a peak by a few blocks: allow some headroom above the highest sample.
        int hi = Math.min(worldTop, chunkTop + 16);
        if (hi < lo) return;
        float tries = per256 * (hi - lo + 1) / 256f;
        int n = (int) tries;
        if (random.nextFloat() < tries - n) n++;
        boolean ramp = fullAt != Integer.MIN_VALUE && fullAt > lo;
        for (int k = 0; k < n; k++) {
            int x = x0 + random.nextInt(16), z = z0 + random.nextInt(16);
            int y = lo + random.nextInt(hi - lo + 1);
            if (ramp && y < fullAt && random.nextFloat() * (fullAt - lo) >= y - lo) continue;
            if (y > context.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1) continue;   // in the air
            output.accept(new BlockPos(x, y, z));
        }
    }

    /** Spread inside the chunk only (26.4 asks every placement modifier how it widens the horizontal spread). */
    @Override
    public net.minecraft.util.InclusiveRange<Integer> modifyXzDomain(net.minecraft.util.InclusiveRange<Integer> inputDomain) {
        return inputDomain;
    }

    @Override
    public MapCodec<MountainOrePlacement> codec() {
        return CODEC;
    }

    /** Registers {@code orogeny:mountain_rock}; called once from the mod initializer, before data packs load. */
    public static void register() {
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.PLACEMENT_MODIFIER_TYPE,
                Identifier.fromNamespaceAndPath("orogeny", "mountain_rock"), CODEC);
    }

    /**
     * Adds the mountain ores to every biome that has the vanilla ore they extend: coal and iron almost everywhere,
     * emerald where vanilla emerald is (mountain biomes), extra gold where badlands gold is, and the rare high diamonds
     * wherever diamonds are.
     */
    public static void registerFeatures() {
        add("ore_coal_upper", "mountain_ore_coal");
        add("ore_iron_upper", "mountain_ore_iron");
        add("ore_emerald", "mountain_ore_emerald");
        add("ore_gold_extra", "mountain_ore_gold");
        add("ore_diamond", "mountain_ore_diamond");
    }

    private static void add(String vanilla, String ours) {
        ResourceKey<PlacedFeature> v = ResourceKey.create(Registries.PLACED_FEATURE, Identifier.fromNamespaceAndPath("minecraft", vanilla));
        ResourceKey<PlacedFeature> o = ResourceKey.create(Registries.PLACED_FEATURE, Identifier.fromNamespaceAndPath("orogeny", ours));
        BiomeModifications.addFeature(c -> c.hasPlacedFeature(v), GenerationStep.Decoration.UNDERGROUND_ORES, o);
    }
}
