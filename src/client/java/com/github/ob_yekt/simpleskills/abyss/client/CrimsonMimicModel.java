package com.github.ob_yekt.simpleskills.abyss.client;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.abyss.entity.CrimsonMimicEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * 3D crystalline arachnid sculpted directly after large_red_crystal_bud.png:
 * one dominant tapered central crystal spire flanked by 4 clean outward-angled side crystal buds,
 * with sleek crystalline legs tucked seamlessly into the bud base while camouflaged.
 */
public final class CrimsonMimicModel extends EntityModel<CrimsonMimicRenderState> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "crimson_mimic"), "main");

    private final ModelPart body;
    private final ModelPart abdomen;
    private final ModelPart head;
    private final ModelPart[] legs = new ModelPart[8];
    private final ModelPart[] shins = new ModelPart[8];

    public CrimsonMimicModel(ModelPart root) {
        super(root);
        this.body = root.getChild("body");
        this.abdomen = this.body.getChild("abdomen");
        this.head = this.body.getChild("head");
        for (int i = 0; i < 8; i++) {
            this.legs[i] = this.body.getChild("leg_" + i);
            this.shins[i] = this.legs[i].getChild("shin_" + i);
        }
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // Sleek crystalline thorax (UV 32, 28: 7x5x6)
        PartDefinition body = root.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(32, 28).addBox(-3.5F, -3.0F, -3.0F, 7.0F, 5.0F, 6.0F),
                PartPose.offset(0.0F, 18.5F, 0.0F));

        // Faceted crystalline head (UV 32, 0: 6x5x6) + small crystal crest + fangs
        PartDefinition head = body.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(32, 0).addBox(-3.0F, -2.5F, -5.5F, 6.0F, 5.0F, 6.0F)
                        .texOffs(20, 0).addBox(-1.5F, -5.2F, -4.0F, 3.0F, 3.0F, 3.0F),
                PartPose.offset(0.0F, -0.5F, -3.0F));

        head.addOrReplaceChild("left_fang",
                CubeListBuilder.create().texOffs(0, 48).addBox(-0.8F, 0.0F, -1.0F, 1.6F, 3.8F, 1.6F),
                PartPose.offsetAndRotation(1.6F, 0.8F, -4.8F, -0.25F, 0.0F, 0.14F));
        head.addOrReplaceChild("right_fang",
                CubeListBuilder.create().texOffs(0, 48).addBox(-0.8F, 0.0F, -1.0F, 1.6F, 3.8F, 1.6F),
                PartPose.offsetAndRotation(-1.6F, 0.8F, -4.8F, -0.25F, 0.0F, -0.14F));

        // Crystalline abdomen root (UV 12, 14: 8x5x8) matching the ruby base of large_red_crystal_bud.png
        PartDefinition abdomen = body.addOrReplaceChild("abdomen",
                CubeListBuilder.create()
                        .texOffs(12, 14).addBox(-4.0F, -3.5F, -1.0F, 8.0F, 5.0F, 8.0F),
                PartPose.offset(0.0F, -0.2F, 2.8F));

        // Dominant central stepped-pyramid crystal (UV 0,0 shaft + UV 20,0 pointed crown — mirrors large_red_crystal_bud!)
        PartDefinition mainSpire = abdomen.addOrReplaceChild("main_spire",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-2.5F, -9.0F, -2.5F, 5.0F, 9.0F, 5.0F),
                PartPose.offsetAndRotation(0.0F, -3.0F, 3.0F, 0.0F, 0.785F, 0.0F));
        PartDefinition mainMid = mainSpire.addOrReplaceChild("main_spire_mid",
                CubeListBuilder.create()
                        .texOffs(20, 0).addBox(-1.5F, -4.0F, -1.5F, 3.0F, 4.0F, 3.0F),
                PartPose.offset(0.0F, -8.6F, 0.0F));
        mainMid.addOrReplaceChild("main_spire_apex",
                CubeListBuilder.create()
                        .texOffs(20, 0).addBox(-0.8F, -2.4F, -0.8F, 1.6F, 2.4F, 1.6F),
                PartPose.offset(0.0F, -3.6F, 0.0F));

        // 4 clean symmetric outward-angled side buds (just like the twin side buds on large_red_crystal_bud.png!)
        addSideBud(abdomen, "bud_left",  3.2F, -1.8F, 3.0F,  0.0F,  0.0F,  0.52F);
        addSideBud(abdomen, "bud_right", -3.2F, -1.8F, 3.0F, 0.0F,  0.0F, -0.52F);
        addSideBud(abdomen, "bud_front", 0.0F, -1.8F, 0.0F,  0.52F, 0.0F,  0.0F);
        addSideBud(abdomen, "bud_back",  0.0F, -1.8F, 6.0F, -0.52F, 0.0F,  0.0F);

        // 8 sleek faceted crystalline legs (UV 0,32 upper femur, UV 0,40 sharp lower tibia)
        float[] zOffsets = {-2.2F, -0.6F, 1.0F, 2.6F};
        for (int side = 0; side < 2; side++) {
            float sign = side == 0 ? -1.0F : 1.0F;
            for (int j = 0; j < 4; j++) {
                int idx = side * 4 + j;
                PartDefinition upper = body.addOrReplaceChild("leg_" + idx,
                        CubeListBuilder.create()
                                .texOffs(0, 32).addBox(side == 0 ? -8.0F : 0.0F, -1.0F, -1.0F, 8.0F, 2.0F, 2.0F),
                        PartPose.offset(sign * 3.2F, 0.0F, zOffsets[j]));
                upper.addOrReplaceChild("shin_" + idx,
                        CubeListBuilder.create()
                                .texOffs(0, 40).addBox(side == 0 ? -9.0F : 0.0F, -0.9F, -0.9F, 9.0F, 1.8F, 1.8F),
                        PartPose.offset(side == 0 ? -7.8F : 7.8F, 0.0F, 0.0F));
            }
        }

        return LayerDefinition.create(mesh, 64, 64);
    }

    private static void addSideBud(PartDefinition parent, String name,
                                   float x, float y, float z,
                                   float rx, float ry, float rz) {
        PartDefinition bud = parent.addOrReplaceChild(name,
                CubeListBuilder.create()
                        .texOffs(0, 14).addBox(-1.5F, -7.0F, -1.5F, 3.0F, 7.0F, 3.0F),
                PartPose.offsetAndRotation(x, y, z, rx, ry, rz));
        bud.addOrReplaceChild(name + "_tip",
                CubeListBuilder.create()
                        .texOffs(20, 0).addBox(-0.9F, -2.6F, -0.9F, 1.8F, 2.6F, 1.8F),
                PartPose.offset(0.0F, -6.6F, 0.0F));
    }

    @Override
    public void setupAnim(CrimsonMimicRenderState state) {
        super.setupAnim(state);

        float reveal = state.revealProgress;
        float cam = 1.0F - reveal;

        // Camouflaged: body sits flush on the Red Crystal Block, central crystal spire dead-center
        this.body.y = Mth.lerp(reveal, 22.0F, 17.6F);
        this.body.z = Mth.lerp(reveal, -2.8F, 0.0F);
        this.body.xRot = state.mimicState == CrimsonMimicEntity.STATE_POUNCING ? -0.35F : 0.0F;

        if (state.mimicState == CrimsonMimicEntity.STATE_PREPARING) {
            this.body.zRot = Mth.sin(state.ageInTicks * 2.4F) * 0.06F;
        } else {
            this.body.zRot = 0.0F;
        }

        this.abdomen.xRot = Mth.lerp(reveal, 0.02F, 0.14F);
        this.head.y = Mth.lerp(reveal, 1.6F, -0.5F);
        this.head.z = Mth.lerp(reveal, 0.4F, -3.0F);
        this.head.xRot = Mth.lerp(reveal, 0.60F, state.xRot * Mth.DEG_TO_RAD);
        this.head.yRot = reveal * (state.yRot * Mth.DEG_TO_RAD);

        float[] spreadY = {0.72F, 0.25F, -0.22F, -0.68F};
        float walkPos = state.walkAnimationPos;
        float walkSpeed = state.walkAnimationSpeed;

        for (int side = 0; side < 2; side++) {
            float sign = side == 0 ? -1.0F : 1.0F;
            for (int j = 0; j < 4; j++) {
                int idx = side * 4 + j;
                ModelPart upper = this.legs[idx];
                ModelPart shin = this.shins[idx];

                float gaitPhase = walkPos * 1.1F + (j * 1.6F) + (side * (float) Math.PI);
                float swingY = Mth.cos(gaitPhase) * 0.35F * walkSpeed * reveal;
                float liftZ = Math.abs(Mth.sin(gaitPhase)) * 0.32F * walkSpeed * reveal;

                // Camouflaged: fold crystal legs neatly inward so only the large_red_crystal_bud silhouette stands out
                float camUpperZ = sign * -1.36F;
                float camUpperY = sign * (j < 2 ? -1.08F : -0.68F);
                float camShinZ = sign * 2.22F;

                float revUpperZ = sign * (-0.50F - liftZ);
                float revUpperY = sign * spreadY[j] + swingY;
                float revShinZ = sign * 1.15F;

                if (state.mimicState == CrimsonMimicEntity.STATE_POUNCING && j < 2) {
                    revUpperZ = sign * -0.15F;
                    revUpperY = sign * 1.05F;
                    revShinZ = sign * 0.45F;
                }

                upper.zRot = Mth.lerp(reveal, camUpperZ, revUpperZ);
                upper.yRot = Mth.lerp(reveal, camUpperY, revUpperY);
                shin.zRot = Mth.lerp(reveal, camShinZ, revShinZ);
                upper.xRot = cam * 0.14F;
            }
        }
    }
}
