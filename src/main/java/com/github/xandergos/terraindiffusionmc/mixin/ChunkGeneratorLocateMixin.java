package com.github.xandergos.terraindiffusionmc.mixin;

import com.github.xandergos.terraindiffusionmc.world.StructureSpread;
import com.github.xandergos.terraindiffusionmc.world.TerrainDiffusionBiomeSource;
import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Locating a structure ({@code /locate}, explorer maps, dolphins) reads candidate chunks straight from the placement,
 * without the generator's structure state. Flag the thread while an Orogeny generator locates, so the placement uses
 * Orogeny's wider spread there too ({@link StructureSpread}).
 */
@Mixin(ChunkGenerator.class)
public abstract class ChunkGeneratorLocateMixin {

    @Inject(method = "findNearestMapStructure", at = @At("HEAD"))
    private void orogeny$locateStart(ServerLevel level, HolderSet<Structure> structures, BlockPos pos, int radius,
                                     boolean skipKnown, CallbackInfoReturnable<Pair<BlockPos, Holder<Structure>>> cir) {
        StructureSpread.LOCATING_OROGENY.set(((ChunkGenerator) (Object) this).getBiomeSource() instanceof TerrainDiffusionBiomeSource);
    }

    @Inject(method = "findNearestMapStructure", at = @At("RETURN"))
    private void orogeny$locateEnd(ServerLevel level, HolderSet<Structure> structures, BlockPos pos, int radius,
                                   boolean skipKnown, CallbackInfoReturnable<Pair<BlockPos, Holder<Structure>>> cir) {
        StructureSpread.LOCATING_OROGENY.set(Boolean.FALSE);
    }
}
