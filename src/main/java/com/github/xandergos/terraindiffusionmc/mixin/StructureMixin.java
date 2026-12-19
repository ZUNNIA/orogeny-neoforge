package com.github.xandergos.terraindiffusionmc.mixin;

import com.github.xandergos.terraindiffusionmc.config.TerrainDiffusionConfig;
import com.github.xandergos.terraindiffusionmc.world.InlandWater;
import com.github.xandergos.terraindiffusionmc.world.StructureSites;
import net.minecraft.core.registries.BuiltInRegistries;
import com.github.xandergos.terraindiffusionmc.world.TerrainDiffusionBiomeSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Structures pick their spot from the terrain before the mod's lakes and streams are filled in, so an igloo or a
 * village could start on what becomes open water. Any structure whose start lands on (or right beside) inland water
 * is skipped, and land structures whose pieces spread over lakes, streams or the sea are skipped too. Shipwrecks,
 * ocean ruins, ocean monuments and any other structure that may only start in ocean biomes (such as Dungeons and
 * Taverns' monument) are not checked for water, but are thinned out (see {@code oceans.structure_frequency}), since
 * Terra's oceans are much larger than vanilla's. On top of that, every surface structure (vanilla or modded,
 * land or sea) follows the universal site rule in {@link StructureSites}: rarer, and kept off slopes and cliffs.
 */
@Mixin(Structure.class)
public abstract class StructureMixin {

    /**
     * Land structures that would spread over water are dropped. The start check below only looks at the centre, so a
     * village whose centre was on land could still build its paths and houses out over a lake. This looks at every
     * piece's footprint, every 4 blocks, against the mod's lakes and streams and the sea; more than 3% water (a
     * stream crossing a village is fine, a lake or the sea is not) and the structure is skipped.
     */
    @Inject(method = "generate", at = @At("RETURN"), cancellable = true, require = 0)
    private void terra$noLandStructuresOverWater(Holder<Structure> selected, ResourceKey<Level> dimension,
                                                 net.minecraft.core.HolderGetter.Provider registryAccess, ChunkGenerator chunkGenerator,
                                                 BiomeSource biomeSource, Climate.Sampler climateSampler,
                                                 RandomState randomState, StructureTemplateManager structureTemplateManager,
                                                 long seed, ChunkPos sourceChunkPos,
                                                 LevelHeightAccessor heightAccessor, Predicate<Holder<Biome>> validBiome,
                                                 CallbackInfoReturnable<StructureStart> cir) {
        StructureStart start = cir.getReturnValue();
        if (start == null || !(biomeSource instanceof TerrainDiffusionBiomeSource)) return;
        Structure self = (Structure) (Object) this;
        if (!terra$isLandStructure(self)) return;
        try {
            List<int[]> boxes = new ArrayList<>();
            for (StructurePiece piece : start.getPieces()) {
                BoundingBox bb = piece.getBoundingBox();
                boxes.add(new int[]{bb.minX(), bb.minZ(), bb.maxX(), bb.maxZ()});
            }
            if (InlandWater.wetFraction(boxes, 4) > MAX_WET_FRACTION) cir.setReturnValue(null);   // 26.4: no start is null (INVALID_START is gone)
        } catch (RuntimeException e) {
            // Never let this check break structure generation.
        }
    }

    private static final double MAX_WET_FRACTION = 0.03;

    /** Structures built on dry land at the surface; ocean, underground and water-loving ones are not checked. */
    private static boolean terra$isLandStructure(Structure s) {
        if (terra$isSeaStructure(s)) return false;
        StructureType<?> t = s.type();
        if (t == StructureType.DESERT_PYRAMID || t == StructureType.JUNGLE_TEMPLE || t == StructureType.IGLOO
                || t == StructureType.WOODLAND_MANSION) return true;
        // Jigsaw structures: villages and pillager outposts build at the surface; ancient cities, trial chambers and
        // trail ruins are underground or buried.
        return t == StructureType.JIGSAW && s.step() == GenerationStep.Decoration.SURFACE_STRUCTURES;
    }

    /** Shipwrecks, ocean ruins and ocean monuments. */
    private static boolean terra$isOceanStructure(Structure s) {
        StructureType<?> t = s.type();
        return t == StructureType.SHIPWRECK || t == StructureType.OCEAN_RUIN || t == StructureType.OCEAN_MONUMENT;
    }

    /** Per structure: is it a sea structure? (Structures are registry objects; weak keys let a reload drop old ones.) */
    private static final java.util.Map<Structure, Boolean> TERRA$SEA = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /**
     * Vanilla's ocean structures, and any structure (from any mod) that may only start in ocean biomes. Dec 18: Dungeons
     * and Taverns replaces the ocean monument with a jigsaw structure at the surface-structures step, so it was taken
     * for a land structure, judged "over water" and dropped everywhere: Calvin's pack had no ocean monuments at all.
     */
    private static boolean terra$isSeaStructure(Structure s) {
        if (terra$isOceanStructure(s)) return true;
        return TERRA$SEA.computeIfAbsent(s, k -> {
            try {
                if (k.biomes().size() == 0) return false;
                for (Holder<Biome> b : k.biomes()) {
                    if (!b.is(net.minecraft.tags.BiomeTags.IS_OCEAN)) return false;
                }
                return true;
            } catch (RuntimeException e) {
                return false;   // tags not bound yet: treat as before
            }
        });
    }

    /**
     * Terra's oceans cover far more of the world than vanilla's, and vanilla spaces these for small seas, so they
     * turn up everywhere. Each candidate is kept with probability {@code oceans.structure_frequency}, decided by a
     * hash of the world seed, chunk and structure type, so it is the same every time it is asked.
     */
    private static boolean terra$keepOceanStructure(Structure s, Structure.GenerationContext context) {
        float keep = TerrainDiffusionConfig.oceanStructureFrequency();
        if (keep >= 1f) return true;
        if (keep <= 0f) return false;
        ChunkPos c = context.chunkPos();
        long h = context.seed() ^ 0x5DEECE66DL;
        h ^= (long) c.x() * 0x9E3779B97F4A7C15L;
        h ^= (long) c.z() * 0xC2B2AE3D27D4EB4FL;
        StructureType<?> t = s.type();
        // Vanilla's three keep their old salts (so their thinning is unchanged); modded sea structures go by type.
        long salt = t == StructureType.SHIPWRECK ? 1 : t == StructureType.OCEAN_RUIN ? 2 : t == StructureType.OCEAN_MONUMENT ? 3
                : 4 + String.valueOf(BuiltInRegistries.STRUCTURE_TYPE.getKey(t)).hashCode();
        h ^= salt * 0x165667B19E3779F9L;
        h = (h ^ (h >>> 33)) * 0xFF51AFD7ED558CCDL;
        h = (h ^ (h >>> 33)) * 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return (h >>> 40) / (double) (1L << 24) < keep;
    }

    @Inject(method = "findValidGenerationPoint", at = @At("RETURN"), cancellable = true, require = 0)
    private void terra$noStructuresOnInlandWater(Structure.GenerationContext context,
                                                 CallbackInfoReturnable<Optional<Structure.GenerationStub>> cir) {
        Optional<Structure.GenerationStub> stub = cir.getReturnValue();
        if (stub == null || stub.isEmpty()) return;
        if (!(context.biomeSource() instanceof TerrainDiffusionBiomeSource)) return;
        Structure self = (Structure) (Object) this;
        boolean ocean = terra$isSeaStructure(self);
        if (ocean) {
            // Thinned here rather than after generation, so /locate, maps and the actual world all agree.
            if (!terra$keepOceanStructure(self, context)) {
                cir.setReturnValue(Optional.empty());
                return;
            }
        } else {
            try {
                BlockPos pos = stub.get().position();
                if (InlandWater.isWaterNear(pos.getX(), pos.getZ(), 4)) {
                    cir.setReturnValue(Optional.empty());
                    return;
                }
            } catch (RuntimeException e) {
                // Never let this check break structure generation.
            }
        }
        if (!terra$siteAllowed(self, context, stub.get().position(), ocean)) cir.setReturnValue(Optional.empty());
    }

    /**
     * The universal surface-structure rule ({@link StructureSites}): every structure that builds at the surface
     * (vanilla's, and any mod's that uses the surface-structures step) is made rarer, and rarely keeps a start on a
     * slope, practically never on a mountainside or cliff. Underground structures (strongholds, mineshafts, trial
     * chambers, ancient cities, trail ruins, buried treasure) are left alone.
     */
    private static boolean terra$siteAllowed(Structure self, Structure.GenerationContext context, BlockPos pos,
                                             boolean knownOcean) {
        if (self.step() != GenerationStep.Decoration.SURFACE_STRUCTURES) return true;
        try {
            ChunkPos c = context.chunkPos();
            long salt = terra$salt(self, context);
            if (StructureSites.roll(context.seed(), c.x(), c.z(), salt) >= StructureSites.rarityKeep()) return false;
            if (!TerrainDiffusionConfig.structureLevelGround()) return true;
            boolean sea = knownOcean || StructureSites.isUnderSea(pos.getX(), pos.getZ());
            double steep = StructureSites.steepness(pos.getX(), pos.getZ(), sea);
            if (steep <= 0) return true;
            return StructureSites.roll(context.seed(), c.x(), c.z(), salt ^ 0x5851F42D4C957F2DL)
                    < StructureSites.groundKeep(steep);
        } catch (RuntimeException e) {
            return true;   // Never let this check break structure generation.
        }
    }

    /** A stable number per structure type (by its registry name), so each type is thinned independently. */
    private static long terra$salt(Structure self, Structure.GenerationContext context) {
        return String.valueOf(BuiltInRegistries.STRUCTURE_TYPE.getKey(self.type())).hashCode();
    }
}
