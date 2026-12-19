package com.github.xandergos.terraindiffusionmc.mixin;

import com.github.xandergos.terraindiffusionmc.pipeline.TerraPerf;
import com.github.xandergos.terraindiffusionmc.world.DryCaves;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.ChunkTerrainBuilder;
import net.minecraft.world.level.levelgen.NoiseChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.4 builds a chunk's blocks from the density, its surface and its carved caves in one pass. Terra has no aquifers,
 * so vanilla would fill everything open below sea level with water: its noise caves and every ravine and cave mouth
 * on low land. Use {@link DryCaves}' aquifer instead (caves under and right beside the sea stay flooded). Only for
 * chunks of Orogeny's generator ({@link NoiseBasedChunkGeneratorMixin} marks them on this thread).
 */
@Mixin(ChunkTerrainBuilder.class)
public abstract class ChunkTerrainBuilderMixin {

    @Inject(method = "fillChunk", at = @At("HEAD"))
    private void terra$fillStart(ChunkAccess chunk, NoiseChunk noiseChunk, CarvingMask carvingMask, CallbackInfo ci) {
        DryCaves.FILL.set(new Object[]{chunk, null, TerraPerf.start()});
    }

    /** The carvers' aquifer (the noise caves' comes through NoiseChunkMixin; both are the same wrap). */
    @Redirect(method = "fillChunk",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/NoiseChunk;aquifer()Lnet/minecraft/world/level/levelgen/Aquifer;"))
    private Aquifer terra$dryCaves(NoiseChunk noiseChunk) {
        return DryCaves.aquiferFor(noiseChunk.aquifer());
    }

    @Inject(method = "fillChunk", at = @At("RETURN"))
    private void terra$fillEnd(ChunkAccess chunk, NoiseChunk noiseChunk, CarvingMask carvingMask, CallbackInfo ci) {
        Object[] fill = DryCaves.FILL.get();
        DryCaves.FILL.remove();
        if (fill != null && DryCaves.BUILDING_SEA_LEVEL.get() != null) TerraPerf.end("chunk.fill (density, surface and carvers)", (Long) fill[2]);
    }
}
