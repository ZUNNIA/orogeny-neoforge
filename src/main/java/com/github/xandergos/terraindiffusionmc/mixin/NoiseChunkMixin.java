package com.github.xandergos.terraindiffusionmc.mixin;

import com.github.xandergos.terraindiffusionmc.world.DryCaves;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * The noise caves' substance (Dec 19): 26.4's fill asks the noise chunk's own aquifer field in {@code prepareColumn}
 * what goes into the density's air, so Orogeny's dry-caves aquifer ({@link DryCaves#aquiferFor}) must answer there too;
 * otherwise vanilla's disabled aquifer puts sea water into every noise cave below sea level. Outside Orogeny's chunk
 * fill the field is returned as is.
 */
@Mixin(NoiseChunk.class)
public abstract class NoiseChunkMixin {

    @Shadow
    @Final
    private Aquifer aquifer;

    @Redirect(method = "prepareColumn",
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/level/levelgen/NoiseChunk;aquifer:Lnet/minecraft/world/level/levelgen/Aquifer;",
                    opcode = 180 /* GETFIELD */))
    private Aquifer terra$dryAquifer(NoiseChunk self) {
        return DryCaves.aquiferFor(this.aquifer);
    }
}
