package com.github.xandergos.terraindiffusionmc.mixin;

import net.minecraft.world.level.levelgen.structure.placement.AbstractSpreadingStructurePlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Access to a spreading placement's salt (protected in vanilla), for {@link RandomSpreadStructurePlacementMixin}. */
@Mixin(AbstractSpreadingStructurePlacement.class)
public interface AbstractSpreadingStructurePlacementInvoker {
    @Invoker("salt")
    int orogeny$salt();
}
