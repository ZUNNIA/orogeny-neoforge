package com.github.xandergos.terraindiffusionmc.neoforge;

import com.github.xandergos.terraindiffusionmc.TerrainDiffusionMc;
import com.github.xandergos.terraindiffusionmc.world.InlandFish;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.neoforged.neoforge.common.world.BiomeGenerationSettingsBuilder;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;
import net.neoforged.neoforge.common.world.MobSpawnSettingsBuilder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.Optional;

/**
 * NeoForge equivalents of the biome changes Fabric API applied at mod initialization: axolotls in alpine lakes, inland
 * fish and mountain ores. Data-driven biome modifiers select the overworld biome tag; the Java side keeps the exact
 * selection and spawn rules of the Fabric version.
 */
public final class OrogenyBiomeModifiers {
    public static final DeferredRegister<MapCodec<? extends BiomeModifier>> SERIALIZERS =
            DeferredRegister.create(NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, TerrainDiffusionMc.MOD_ID);

    static {
        SERIALIZERS.register("axolotl_spawns", () -> AxolotlSpawns.CODEC);
        SERIALIZERS.register("inland_fish", () -> InlandFishSpawns.CODEC);
        SERIALIZERS.register("mountain_ores", () -> MountainOres.CODEC);
    }

    private OrogenyBiomeModifiers() {
    }

    /** Adds axolotl groups (1-3) to every overworld biome except lush caves, which keep vanilla's spawn list. */
    private record AxolotlSpawns(HolderSet<Biome> biomes) implements BiomeModifier {
        static final MapCodec<AxolotlSpawns> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Biome.LIST_CODEC.fieldOf("biomes").forGetter(AxolotlSpawns::biomes)
        ).apply(instance, AxolotlSpawns::new));

        @Override
        public void modify(RegistryAccess registries, Holder<Biome> biome, Phase phase,
                           ModifiableBiomeInfo.BiomeInfo.Builder builder) {
            if (phase != Phase.ADD || !biomes.contains(biome) || biome.is(Biomes.LUSH_CAVES)) return;
            builder.getMobSpawnSettings().addSpawn(EntityTypes.AXOLOTL, 1, new UniformInt(1, 3));
        }

        @Override
        public MapCodec<? extends BiomeModifier> codec() {
            return CODEC;
        }
    }

    /** Adds salmon, cod and tropical fish to the water-ambient spawn lists of overworld land biomes. */
    private record InlandFishSpawns(HolderSet<Biome> biomes) implements BiomeModifier {
        static final MapCodec<InlandFishSpawns> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Biome.LIST_CODEC.fieldOf("biomes").forGetter(InlandFishSpawns::biomes)
        ).apply(instance, InlandFishSpawns::new));

        @Override
        public void modify(RegistryAccess registries, Holder<Biome> biome, Phase phase,
                           ModifiableBiomeInfo.BiomeInfo.Builder builder) {
            if (phase != Phase.ADD || !biomes.contains(biome)) return;
            if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER)) return;
            Optional<ResourceKey<Biome>> key = biome.unwrapKey();
            if (key.isEmpty()) return;
            String path = key.get().identifier().getPath();
            MobSpawnSettingsBuilder spawns = builder.getMobSpawnSettings();
            if (InlandFish.isCold(path)) {
                spawns.addSpawn(EntityTypes.SALMON, 5, new UniformInt(1, 4));
            }
            if (!InlandFish.isWarm(path)) {
                spawns.addSpawn(EntityTypes.COD, 3, new UniformInt(1, 3));
            }
            if (InlandFish.isWarm(path)) {
                spawns.addSpawn(EntityTypes.TROPICAL_FISH, 5, new UniformInt(2, 5));
            }
        }

        @Override
        public MapCodec<? extends BiomeModifier> codec() {
            return CODEC;
        }
    }

    /**
     * Extends vanilla's ore features through Orogeny's tall mountains, adding each mountain feature to the biomes that
     * already have the vanilla feature it extends.
     */
    private record MountainOres(HolderSet<Biome> biomes) implements BiomeModifier {
        static final MapCodec<MountainOres> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Biome.LIST_CODEC.fieldOf("biomes").forGetter(MountainOres::biomes)
        ).apply(instance, MountainOres::new));

        @Override
        public void modify(RegistryAccess registries, Holder<Biome> biome, Phase phase,
                           ModifiableBiomeInfo.BiomeInfo.Builder builder) {
            if (phase != Phase.ADD || !biomes.contains(biome)) return;
            BiomeGenerationSettings original = biome.value().getGenerationSettings();
            BiomeGenerationSettingsBuilder modified = builder.getGenerationSettings();
            addIfPresent(registries, original, modified, "ore_coal_upper", "mountain_ore_coal");
            addIfPresent(registries, original, modified, "ore_iron_upper", "mountain_ore_iron");
            addIfPresent(registries, original, modified, "ore_emerald", "mountain_ore_emerald");
            addIfPresent(registries, original, modified, "ore_gold_extra", "mountain_ore_gold");
            addIfPresent(registries, original, modified, "ore_diamond", "mountain_ore_diamond");
        }

        private static void addIfPresent(RegistryAccess registries, BiomeGenerationSettings original,
                                         BiomeGenerationSettingsBuilder modified, String vanillaPath, String ourPath) {
            var placedFeatures = registries.lookupOrThrow(Registries.PLACED_FEATURE);
            PlacedFeature vanilla = placedFeatures.getOrThrow(placedFeature("minecraft", vanillaPath)).value();
            if (!original.hasFeature(vanilla)) return;
            Holder<PlacedFeature> feature = placedFeatures.getOrThrow(placedFeature("orogeny", ourPath));
            modified.addFeature(GenerationStep.Decoration.UNDERGROUND_ORES, feature);
        }

        private static ResourceKey<PlacedFeature> placedFeature(String namespace, String path) {
            return ResourceKey.create(Registries.PLACED_FEATURE, Identifier.fromNamespaceAndPath(namespace, path));
        }

        @Override
        public MapCodec<? extends BiomeModifier> codec() {
            return CODEC;
        }
    }
}
