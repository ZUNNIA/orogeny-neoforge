package com.github.xandergos.terraindiffusionmc.mixin;

import com.github.xandergos.terraindiffusionmc.world.StructureSpread;
import com.github.xandergos.terraindiffusionmc.world.TerrainDiffusionBiomeSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * In Orogeny's overworld, structure sets whose separation is more than half their spacing get a wider spread, so they
 * don't line up in a grid ({@link StructureSpread}). Both ways the game asks are covered, so {@code /locate} and maps
 * agree with what generates: chunk generation asks {@code isPlacementChunk} with the generator's structure state, and
 * locating asks {@code getPotentialStructureChunk} directly (flagged by ChunkGeneratorLocateMixin).
 */
@Mixin(RandomSpreadStructurePlacement.class)
public abstract class RandomSpreadStructurePlacementMixin {

    @Shadow @Final private int spacing;
    @Shadow @Final private int separation;
    @Shadow @Final private RandomSpreadType spreadType;

    private int orogeny$salt() {
        return ((AbstractSpreadingStructurePlacementInvoker) (Object) this).orogeny$salt();
    }

    @Inject(method = "isPlacementChunk", at = @At("HEAD"), cancellable = true)
    private void orogeny$isPlacementChunk(ChunkGeneratorStructureState state, int x, int z,
                                          CallbackInfoReturnable<Boolean> cir) {
        if (!StructureSpread.widens(spacing, separation)) return;
        if (!(((ChunkGeneratorStructureStateAccessor) state).orogeny$biomeSource() instanceof TerrainDiffusionBiomeSource)) return;
        ChunkPos c = StructureSpread.potentialChunk(state.getLevelSeed(), x, z, spacing, separation, orogeny$salt(), spreadType);
        cir.setReturnValue(c.x() == x && c.z() == z);
    }

    @Inject(method = "getPotentialStructureChunk", at = @At("HEAD"), cancellable = true)
    private void orogeny$potentialChunk(long seed, int x, int z, CallbackInfoReturnable<ChunkPos> cir) {
        if (!StructureSpread.widens(spacing, separation) || !StructureSpread.LOCATING_OROGENY.get()) return;
        cir.setReturnValue(StructureSpread.potentialChunk(seed, x, z, spacing, separation, orogeny$salt(), spreadType));
    }
}
