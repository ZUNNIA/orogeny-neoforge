package com.github.xandergos.terraindiffusionmc.world;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;

/**
 * Breaks up structure grids in Orogeny worlds (Dec 18, Calvin's screenshot of sea structures in a perfect square).
 *
 * <p>A random-spread structure set divides the world into square cells of {@code spacing} chunks and puts one candidate
 * in each, offset by up to {@code spacing - separation} chunks. Some mods set the separation close to the spacing, so
 * the offset is tiny: Dungeons and Taverns' trident trial monument uses spacing 200 and separation 190, an offset of at
 * most 10 chunks in a 200-chunk cell. In vanilla's small oceans most cells fall on land, which hides the lattice.
 * Orogeny's oceans fill whole cells, so every candidate builds and they line up in a near-perfect grid.
 *
 * <p>Where the separation is more than half the spacing, Orogeny's overworld uses a quarter of the spacing as the
 * separation, so the candidate can land anywhere in the outer three quarters of its cell. There is still one per
 * cell, so the number of structures is unchanged. Sets with a separation of half the spacing or less (every vanilla
 * set, and most mods') are left exactly as they are. Only the overworld of an Orogeny world is affected: the Nether
 * and End, and other world types, keep their placement.
 */
public final class StructureSpread {
    private StructureSpread() {
    }

    /** Set while a structure locate ({@code /locate}, maps) runs for an Orogeny generator on this thread. */
    public static final ThreadLocal<Boolean> LOCATING_OROGENY = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /** Whether a set with this spacing and separation is lattice-like and gets the wider spread. */
    public static boolean widens(int spacing, int separation) {
        return separation * 2 > spacing;
    }

    /**
     * The candidate chunk of the cell holding chunk (x, z), as vanilla's {@code getPotentialStructureChunk} computes
     * it (same random stream, same salt), but with the separation capped at a quarter of the spacing.
     */
    public static ChunkPos potentialChunk(long seed, int x, int z, int spacing, int separation, int salt,
                                          RandomSpreadType spreadType) {
        int cellX = Math.floorDiv(x, spacing), cellZ = Math.floorDiv(z, spacing);
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
        random.setLargeFeatureWithSalt(seed, cellX, cellZ, salt);
        int sep = Math.max(1, Math.min(separation, spacing / 4));
        int range = Math.max(1, spacing - sep);
        int ox = spreadType.evaluate(random, range), oz = spreadType.evaluate(random, range);
        return new ChunkPos(cellX * spacing + ox, cellZ * spacing + oz);
    }
}
