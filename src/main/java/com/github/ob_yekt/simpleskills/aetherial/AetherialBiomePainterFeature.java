package com.github.ob_yekt.simpleskills.aetherial;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;

/** Assigns the no-rain sanctuary biome to the island cluster's sky volume. */
public record AetherialBiomePainterFeature() implements Feature {
    public static final MapCodec<AetherialBiomePainterFeature> CODEC =
            MapCodec.unit(new AetherialBiomePainterFeature());

    public static void registerType() {
        Registry.register(BuiltInRegistries.FEATURE_TYPE,
                Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "aetherial_biome_painter"), CODEC);
    }

    @Override
    public MapCodec<? extends Feature> codec() { return CODEC; }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        if (!AetherialWorldgen.isOverworld(level) || !AetherialWorldgen.isSkyY(origin.getY())) return false;
        ChunkAccess chunk = level.getChunk(origin.getX() >> 4, origin.getZ() >> 4);
        var registry = level.registryAccess().lookupOrThrow(Registries.BIOME);
        Holder<Biome> sanctuary = registry.getOrThrow(AetherialWorldgen.AETHERIAL_SANCTUARY_BIOME);
        var chunkPos = chunk.getPos();
        int minQuartX = chunkPos.getMinBlockX() >> 2;
        int minQuartZ = chunkPos.getMinBlockZ() >> 2;
        int minQuartY = chunk.getMinY() >> 2;
        int quartHeight = chunk.getHeight() >> 2;

        @SuppressWarnings("unchecked")
        Holder<Biome>[][][] original = (Holder<Biome>[][][]) new Holder<?>[quartHeight][4][4];
        for (int qy = 0; qy < quartHeight; qy++) {
            for (int qz = 0; qz < 4; qz++) {
                for (int qx = 0; qx < 4; qx++) {
                    original[qy][qz][qx] = chunk.getNoiseBiome(minQuartX + qx, minQuartY + qy, minQuartZ + qz);
                }
            }
        }

        long seed = level.getSeed();
        chunk.fillBiomesFromNoise((quartX, quartY, quartZ) -> {
            int localX = quartX - minQuartX;
            int localY = quartY - minQuartY;
            int localZ = quartZ - minQuartZ;
            if (localX < 0 || localX >= 4 || localZ < 0 || localZ >= 4
                    || localY < 0 || localY >= quartHeight) {
                return chunk.getNoiseBiome(quartX, quartY, quartZ);
            }
            int blockX = quartX * 4 + 2;
            int blockY = quartY * 4 + 2;
            int blockZ = quartZ * 4 + 2;
            return AetherialWorldgen.isSkyY(blockY)
                    && AetherialWorldgen.isIslandClusterXZ(blockX, blockZ, seed)
                    ? sanctuary : original[localY][localZ][localX];
        });
        return true;
    }
}
