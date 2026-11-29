package com.github.ob_yekt.simpleskills.abyss;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

/** Keeps a per-player copy of each Crimson armor piece so deferred rendering cannot share poses. */
public final class CrimsonCrystalArmorPoser {
    private static final int MAX_CACHED_ENTITIES = 256;

    private static PlayerModel poser;
    private static final Map<Integer, EnumMap<CrimsonCrystalArmorModel.Piece, CrimsonCrystalArmorModel>> PER_ENTITY =
            new HashMap<>();
    private static final EnumMap<CrimsonCrystalArmorModel.Piece, CrimsonCrystalArmorModel> SHARED =
            new EnumMap<>(CrimsonCrystalArmorModel.Piece.class);

    private CrimsonCrystalArmorPoser() {}

    public static CrimsonCrystalArmorModel forPlayer(CrimsonCrystalArmorModel.Piece piece, AvatarRenderState state) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.getEntityModels() == null) return null;

        PlayerModel posed = poser(minecraft);
        resetPose(posed);
        posed.setupAnim(state);

        if (!PER_ENTITY.containsKey(state.id) && PER_ENTITY.size() >= MAX_CACHED_ENTITIES) {
            PER_ENTITY.clear();
        }
        EnumMap<CrimsonCrystalArmorModel.Piece, CrimsonCrystalArmorModel> pieces =
                PER_ENTITY.computeIfAbsent(state.id, id -> new EnumMap<>(CrimsonCrystalArmorModel.Piece.class));
        CrimsonCrystalArmorModel model = pieces.computeIfAbsent(piece, p -> bake(minecraft, p));
        if (model == null) return null;
        model.copyPoseFrom(posed);
        return model;
    }

    public static CrimsonCrystalArmorModel forHumanoid(CrimsonCrystalArmorModel.Piece piece,
                                                         HumanoidModel<?> humanoid) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.getEntityModels() == null) return null;

        CrimsonCrystalArmorModel model = SHARED.computeIfAbsent(piece, p -> bake(minecraft, p));
        if (model == null) return null;
        model.copyPoseFrom(humanoid);
        return model;
    }

    private static PlayerModel poser(Minecraft minecraft) {
        if (poser == null) {
            poser = new PlayerModel(minecraft.getEntityModels().bakeLayer(ModelLayers.PLAYER), false);
        }
        return poser;
    }

    private static CrimsonCrystalArmorModel bake(Minecraft minecraft, CrimsonCrystalArmorModel.Piece piece) {
        ModelPart root = minecraft.getEntityModels().bakeLayer(piece.layerLocation());
        return new CrimsonCrystalArmorModel(root);
    }

    private static void resetPose(PlayerModel model) {
        model.head.resetPose();
        model.body.resetPose();
        model.rightArm.resetPose();
        model.leftArm.resetPose();
        model.rightLeg.resetPose();
        model.leftLeg.resetPose();
    }
}
