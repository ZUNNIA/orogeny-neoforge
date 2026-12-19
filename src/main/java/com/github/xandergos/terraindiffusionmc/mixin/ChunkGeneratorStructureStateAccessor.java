package com.github.xandergos.terraindiffusionmc.mixin;

import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The biome source a structure state belongs to: is this Orogeny's overworld? */
@Mixin(ChunkGeneratorStructureState.class)
public interface ChunkGeneratorStructureStateAccessor {
    @Accessor("biomeSource")
    BiomeSource orogeny$biomeSource();
}
