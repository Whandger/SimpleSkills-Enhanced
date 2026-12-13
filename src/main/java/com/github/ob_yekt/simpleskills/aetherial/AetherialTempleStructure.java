package com.github.ob_yekt.simpleskills.aetherial;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

/**
 * Structure wrapper for {@link AetherialTemplePiece}, following the same Structure + StructurePiece
 * pattern used by {@code AbyssalCastleStructure}.
 *
 * <p>Anchors deterministically to the exact chunk containing the main Aetherial Sanctuary island's
 * acropolis center so the Colossal Temple always rises as the focal landmark of the biome.
 */
public final class AetherialTempleStructure extends Structure {
    public static final MapCodec<AetherialTempleStructure> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(settingsCodec(instance))
                    .apply(instance, AetherialTempleStructure::new));

    public static final StructureType<AetherialTempleStructure> TYPE = () -> CODEC;

    public AetherialTempleStructure(Structure.StructureSettings settings) {
        super(settings);
    }

    public static void register() {
        Identifier id = Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "aetherial_temple");
        Registry.register(BuiltInRegistries.STRUCTURE_TYPE, id, TYPE);
        Registry.register(BuiltInRegistries.STRUCTURE_PIECE, id, AetherialTemplePiece.TYPE);
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }

    @Override
    protected Optional<Structure.GenerationStub> findGenerationPoint(Structure.GenerationContext context) {
        long seed = context.seed();
        BlockPos templeCenter = AetherialWorldgen.templeCenter(seed);
        ChunkPos chunkPos = context.chunkPos();
        if (chunkPos.x() != (templeCenter.getX() >> 4) || chunkPos.z() != (templeCenter.getZ() >> 4)) {
            return Optional.empty();
        }

        AetherialTemplePiece piece = new AetherialTemplePiece(templeCenter, seed);
        Consumer<StructurePiecesBuilder> builder = pieces -> pieces.addPiece(piece);
        return Optional.of(new Structure.GenerationStub(
                templeCenter,
                Either.<Consumer<StructurePiecesBuilder>, StructurePiecesBuilder>left(builder)
        ));
    }
}
