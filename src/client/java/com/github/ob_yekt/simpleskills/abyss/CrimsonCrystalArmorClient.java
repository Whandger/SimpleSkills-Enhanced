package com.github.ob_yekt.simpleskills.abyss;

import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;

/** Registers the custom volumetric layers used by the Crimson Crystal armor renderer. */
public final class CrimsonCrystalArmorClient {
    private CrimsonCrystalArmorClient() {}

    public static void register() {
        for (CrimsonCrystalArmorModel.Piece piece : CrimsonCrystalArmorModel.Piece.values()) {
            ModelLayerRegistry.registerModelLayer(piece.layerLocation(), piece::createLayer);
        }
    }
}
