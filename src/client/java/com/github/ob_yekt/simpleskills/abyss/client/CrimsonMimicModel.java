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
 * 3D crystalline arachnid model sculpted with two-tier pointed luminous crimson crystal prisms
 * matching red_crystal_cluster.png's bright faceted appearance. Folds tightly into a pointed
 * crystal cluster when camouflaged on a Red Crystal Block, then unfolds to pounce & chase.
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

        // Sleek faceted crystalline thorax (UV 32, 28: 7x5x6)
        PartDefinition body = root.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(32, 28).addBox(-3.5F, -3.0F, -3.0F, 7.0F, 5.0F, 6.0F),
                PartPose.offset(0.0F, 18.5F, 0.0F));

        // Angular faceted crystalline head (UV 32, 0: 6x5x6) + small pointed crest
        PartDefinition head = body.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(32, 0).addBox(-3.0F, -2.5F, -5.5F, 6.0F, 5.0F, 6.0F)
                        .texOffs(16, 0).addBox(-1.0F, -5.2F, -3.5F, 2.0F, 3.0F, 2.0F),
                PartPose.offset(0.0F, -0.5F, -3.0F));

        head.addOrReplaceChild("left_fang",
                CubeListBuilder.create().texOffs(0, 48).addBox(-0.8F, 0.0F, -1.0F, 1.6F, 3.8F, 1.6F),
                PartPose.offsetAndRotation(1.6F, 0.8F, -4.8F, -0.25F, 0.0F, 0.14F));
        head.addOrReplaceChild("right_fang",
                CubeListBuilder.create().texOffs(0, 48).addBox(-0.8F, 0.0F, -1.0F, 1.6F, 3.8F, 1.6F),
                PartPose.offsetAndRotation(-1.6F, 0.8F, -4.8F, -0.25F, 0.0F, -0.14F));

        // Crystalline abdomen core (UV 12, 14: 8x6x8) crowned with pointed two-tier crystal spires!
        PartDefinition abdomen = body.addOrReplaceChild("abdomen",
                CubeListBuilder.create()
                        .texOffs(12, 14).addBox(-4.0F, -4.0F, -1.0F, 8.0F, 6.0F, 8.0F),
                PartPose.offset(0.0F, -0.5F, 2.8F));

        // 7 pointed tapered crystal spires matching the iconic red_crystal_cluster crown silhouette
        addPointedSpire(abdomen, "spire_center", 0.0F, -3.5F, 3.0F, 4.0F, 9.5F, 0.0F, 0.785F, 0.0F, true);
        addPointedSpire(abdomen, "spire_left",   2.8F, -2.6F, 2.8F, 3.0F, 7.5F, 0.05F, 0.35F, 0.62F, false);
        addPointedSpire(abdomen, "spire_right", -2.8F, -2.6F, 2.8F, 3.0F, 7.5F, 0.05F, -0.35F, -0.62F, false);
        addPointedSpire(abdomen, "spire_front",  0.0F, -2.8F, 0.5F, 3.0F, 7.0F, 0.55F, 0.0F, 0.0F, false);
        addPointedSpire(abdomen, "spire_back",   0.0F, -2.6F, 5.5F, 3.0F, 7.6F, -0.58F, 0.40F, 0.0F, false);
        addPointedSpire(abdomen, "spire_bl",     2.2F, -2.2F, 5.0F, 2.4F, 5.6F, -0.45F, 0.25F, 0.50F, false);
        addPointedSpire(abdomen, "spire_br",    -2.2F, -2.2F, 5.0F, 2.4F, 5.6F, -0.45F, -0.25F, -0.50F, false);

        // 8 sleek faceted crystalline legs (UV 0,32 upper femur, UV 0,40 sharp lower crystal tibia)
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

    /** Builds a tapered two-stage pointed crystal prism (base shaft + sharp glowing crystal tip). */
    private static void addPointedSpire(PartDefinition parent, String name,
                                        float x, float y, float z,
                                        float w, float h,
                                        float rx, float ry, float rz, boolean primary) {
        float baseH = h * 0.72F;
        float tipW = w * 0.55F;
        float tipH = h * 0.34F;
        PartDefinition spire = parent.addOrReplaceChild(name,
                CubeListBuilder.create()
                        .texOffs(primary ? 0 : 0, primary ? 0 : 14)
                        .addBox(-w * 0.5F, -baseH, -w * 0.5F, w, baseH, w),
                PartPose.offsetAndRotation(x, y, z, rx, ry, rz));
        spire.addOrReplaceChild(name + "_tip",
                CubeListBuilder.create()
                        .texOffs(16, 0)
                        .addBox(-tipW * 0.5F, -tipH, -tipW * 0.5F, tipW, tipH, tipW),
                PartPose.offset(0.0F, -baseH + 0.4F, 0.0F));
    }

    @Override
    public void setupAnim(CrimsonMimicRenderState state) {
        super.setupAnim(state);

        float reveal = state.revealProgress;
        float cam = 1.0F - reveal;

        // Camouflaged: body sits flush on the crystal block, crystal abdomen centered, head & legs tucked like buds!
        this.body.y = Mth.lerp(reveal, 21.8F, 17.6F);
        this.body.z = Mth.lerp(reveal, -2.8F, 0.0F);
        this.body.xRot = state.mimicState == CrimsonMimicEntity.STATE_POUNCING ? -0.35F : 0.0F;

        if (state.mimicState == CrimsonMimicEntity.STATE_PREPARING) {
            this.body.zRot = Mth.sin(state.ageInTicks * 2.4F) * 0.06F;
        } else {
            this.body.zRot = 0.0F;
        }

        this.abdomen.xRot = Mth.lerp(reveal, 0.04F, 0.14F);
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

                // Camouflaged: sleek crystalline legs fold tightly along the crystal cluster like side crystal shards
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
