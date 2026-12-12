package com.github.ob_yekt.simpleskills.aetherial.client;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.aetherial.entity.AetherialHarpyEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * High-detail 3D angelic Harpy model (128x128 UV sheet):
 * floating golden halo, feathered hair & side wing crests, golden beak, white-and-gold tunic & pauldrons,
 * 3-segment articulated feathered wings with golden tips, fan tail, and golden avian talons.
 */
public final class AetherialHarpyModel extends EntityModel<AetherialHarpyRenderState> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "aetherial_harpy"), "main");

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart halo;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;
    private final ModelPart tail;
    private final ModelPart rightWingInner;
    private final ModelPart rightWingMid;
    private final ModelPart rightWingOuter;
    private final ModelPart leftWingInner;
    private final ModelPart leftWingMid;
    private final ModelPart leftWingOuter;

    public AetherialHarpyModel(ModelPart root) {
        super(root);
        this.root = root;
        this.body = root.getChild("body");
        this.head = this.body.getChild("head");
        this.halo = this.head.getChild("halo");
        this.rightArm = this.body.getChild("right_arm");
        this.leftArm = this.body.getChild("left_arm");
        this.rightLeg = this.body.getChild("right_leg");
        this.leftLeg = this.body.getChild("left_leg");
        this.tail = this.body.getChild("tail");
        this.rightWingInner = this.body.getChild("right_wing_inner");
        this.rightWingMid = this.rightWingInner.getChild("right_wing_mid");
        this.rightWingOuter = this.rightWingMid.getChild("right_wing_outer");
        this.leftWingInner = this.body.getChild("left_wing_inner");
        this.leftWingMid = this.leftWingInner.getChild("left_wing_mid");
        this.leftWingOuter = this.leftWingMid.getChild("left_wing_outer");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // Main armored tunic torso (pivot at shoulders/chest center)
        PartDefinition body = root.addOrReplaceChild("body",
                CubeListBuilder.create()
                        // Tunic torso
                        .texOffs(0, 20).addBox(-4.0F, 0.0F, -2.5F, 8.0F, 11.0F, 5.0F)
                        // Gilded chest emblem / sash overlay
                        .texOffs(0, 36).addBox(-4.5F, 0.5F, -3.0F, 9.0F, 6.0F, 6.0F, new CubeDeformation(-0.15F))
                        // Golden waist belt & feathered tassets
                        .texOffs(0, 48).addBox(-4.5F, 9.5F, -3.0F, 9.0F, 5.0F, 6.0F),
                PartPose.offset(0.0F, 2.0F, 0.0F));

        // Head with feathered hair, side wing-ear crests, and golden beak
        PartDefinition head = body.addOrReplaceChild("head",
                CubeListBuilder.create()
                        // Base face & skull
                        .texOffs(0, 0).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F)
                        // Feathered hair crown & flowing back locks
                        .texOffs(32, 0).addBox(-4.3F, -8.4F, -4.2F, 8.6F, 8.6F, 8.6F, new CubeDeformation(0.25F))
                        // Golden avian beak
                        .texOffs(24, 0).addBox(-1.2F, -3.4F, -5.8F, 2.4F, 2.2F, 2.2F)
                        // Left & right golden temple wing-crests
                        .texOffs(68, 0).addBox(-5.6F, -6.5F, -1.0F, 1.8F, 4.0F, 4.5F)
                        .texOffs(68, 0).mirror().addBox(3.8F, -6.5F, -1.0F, 1.8F, 4.0F, 4.5F),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        // Floating segmented golden square halo above the head
        head.addOrReplaceChild("halo",
                CubeListBuilder.create()
                        .texOffs(68, 12).addBox(-4.5F, -1.0F, -4.5F, 9.0F, 1.4F, 1.4F)
                        .texOffs(68, 12).addBox(-4.5F, -1.0F, 3.1F, 9.0F, 1.4F, 1.4F)
                        .texOffs(68, 16).addBox(-4.5F, -1.0F, -3.1F, 1.4F, 1.4F, 6.2F)
                        .texOffs(68, 16).addBox(3.1F, -1.0F, -3.1F, 1.4F, 1.4F, 6.2F),
                PartPose.offset(0.0F, -10.8F, 0.0F));

        // Right arm + gilded pauldron
        body.addOrReplaceChild("right_arm",
                CubeListBuilder.create()
                        .texOffs(32, 20).addBox(-3.5F, -1.0F, -2.0F, 3.5F, 10.5F, 4.0F)
                        // Gilded pauldron cap
                        .texOffs(48, 20).addBox(-4.4F, -1.8F, -2.6F, 4.8F, 4.4F, 5.2F),
                PartPose.offset(-4.0F, 1.0F, 0.0F));

        // Left arm + gilded pauldron
        body.addOrReplaceChild("left_arm",
                CubeListBuilder.create()
                        .texOffs(32, 20).mirror().addBox(0.0F, -1.0F, -2.0F, 3.5F, 10.5F, 4.0F)
                        .texOffs(48, 20).mirror().addBox(-0.4F, -1.8F, -2.6F, 4.8F, 4.4F, 5.2F),
                PartPose.offset(4.0F, 1.0F, 0.0F));

        // Avian legs with feathered thighs & golden curved talons
        body.addOrReplaceChild("right_leg",
                CubeListBuilder.create()
                        // Feathered thigh
                        .texOffs(32, 36).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 4.5F, 4.0F)
                        // Golden avian shin
                        .texOffs(48, 36).addBox(-1.1F, 4.5F, -1.1F, 2.2F, 5.0F, 2.2F)
                        // 3 golden talons (front-left, front-right, back)
                        .texOffs(48, 44).addBox(-1.8F, 9.0F, -3.2F, 1.2F, 1.4F, 2.8F)
                        .texOffs(48, 44).addBox(0.6F, 9.0F, -3.2F, 1.2F, 1.4F, 2.8F)
                        .texOffs(48, 44).addBox(-0.6F, 9.0F, 0.8F, 1.2F, 1.4F, 2.4F),
                PartPose.offset(-2.1F, 11.0F, 0.0F));

        body.addOrReplaceChild("left_leg",
                CubeListBuilder.create()
                        .texOffs(32, 36).mirror().addBox(-2.0F, 0.0F, -2.0F, 4.0F, 4.5F, 4.0F)
                        .texOffs(48, 36).mirror().addBox(-1.1F, 4.5F, -1.1F, 2.2F, 5.0F, 2.2F)
                        .texOffs(48, 44).addBox(-1.8F, 9.0F, -3.2F, 1.2F, 1.4F, 2.8F)
                        .texOffs(48, 44).addBox(0.6F, 9.0F, -3.2F, 1.2F, 1.4F, 2.8F)
                        .texOffs(48, 44).addBox(-0.6F, 9.0F, 0.8F, 1.2F, 1.4F, 2.4F),
                PartPose.offset(2.1F, 11.0F, 0.0F));

        // Feathered fan tail
        body.addOrReplaceChild("tail",
                CubeListBuilder.create()
                        .texOffs(0, 62).addBox(-4.5F, -0.5F, 0.0F, 9.0F, 1.5F, 10.0F),
                PartPose.offsetAndRotation(0.0F, 10.2F, 2.4F, -0.45F, 0.0F, 0.0F));

        // Right Wing (3 articulated feathered segments sweeping outward & upward)
        PartDefinition rInner = body.addOrReplaceChild("right_wing_inner",
                CubeListBuilder.create()
                        .texOffs(0, 76).addBox(-11.0F, -4.5F, -1.0F, 11.0F, 10.0F, 2.0F)
                        // Golden leading shoulder trim
                        .texOffs(28, 76).addBox(-11.0F, -5.4F, -1.2F, 11.0F, 1.6F, 2.4F),
                PartPose.offset(-3.5F, 2.5F, 2.4F));
        PartDefinition rMid = rInner.addOrReplaceChild("right_wing_mid",
                CubeListBuilder.create()
                        .texOffs(0, 90).addBox(-11.5F, -5.5F, -0.8F, 12.0F, 12.0F, 1.6F)
                        .texOffs(28, 90).addBox(-11.5F, -6.2F, -1.0F, 12.0F, 1.4F, 2.0F),
                PartPose.offset(-10.5F, -1.0F, 0.0F));
        rMid.addOrReplaceChild("right_wing_outer",
                CubeListBuilder.create()
                        .texOffs(0, 106).addBox(-11.0F, -6.5F, -0.6F, 11.5F, 13.0F, 1.2F),
                PartPose.offset(-11.0F, -0.8F, 0.0F));

        // Left Wing (mirrored 3 articulated segments)
        PartDefinition lInner = body.addOrReplaceChild("left_wing_inner",
                CubeListBuilder.create()
                        .texOffs(0, 76).mirror().addBox(0.0F, -4.5F, -1.0F, 11.0F, 10.0F, 2.0F)
                        .texOffs(28, 76).mirror().addBox(0.0F, -5.4F, -1.2F, 11.0F, 1.6F, 2.4F),
                PartPose.offset(3.5F, 2.5F, 2.4F));
        PartDefinition lMid = lInner.addOrReplaceChild("left_wing_mid",
                CubeListBuilder.create()
                        .texOffs(0, 90).mirror().addBox(-0.5F, -5.5F, -0.8F, 12.0F, 12.0F, 1.6F)
                        .texOffs(28, 90).mirror().addBox(-0.5F, -6.2F, -1.0F, 12.0F, 1.4F, 2.0F),
                PartPose.offset(10.5F, -1.0F, 0.0F));
        lMid.addOrReplaceChild("left_wing_outer",
                CubeListBuilder.create()
                        .texOffs(0, 106).mirror().addBox(-0.5F, -6.5F, -0.6F, 11.5F, 13.0F, 1.2F),
                PartPose.offset(11.0F, -0.8F, 0.0F));

        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(AetherialHarpyRenderState state) {
        super.setupAnim(state);
        float t = state.ageInTicks;

        boolean castingLaser = state.attackType == AetherialHarpyEntity.ATTACK_CONVERGING_LASER;
        boolean castingSpears = state.attackType == AetherialHarpyEntity.ATTACK_SPEARS_OF_LIGHT;
        boolean castingAny = state.attackType != AetherialHarpyEntity.ATTACK_NONE;

        // Graceful airborne hover bob & forward glide tilt
        this.body.y = 2.0F + Mth.sin(t * 0.14F) * 1.4F;
        this.body.xRot = castingAny ? 0.08F : 0.24F + Mth.sin(t * 0.14F) * 0.06F;

        // Head look & floating spinning golden halo
        this.head.yRot = state.yRot * Mth.DEG_TO_RAD;
        this.head.xRot = state.xRot * Mth.DEG_TO_RAD - this.body.xRot * 0.65F;
        this.halo.y = -10.8F + Mth.sin(t * 0.18F) * 0.65F;
        this.halo.yRot = t * 0.045F;

        // Multi-segment wave wingbeat (dramatically flared wide during Laser/Spears channeling!)
        float flapSpeed = castingAny ? 0.26F : 0.34F;
        float flapAmp = castingAny ? 0.24F : 0.52F;
        float baseSpread = castingAny ? -0.35F : -0.18F;
        float sweepBack = castingAny ? 0.25F : 0.42F;

        float w1 = Mth.sin(t * flapSpeed);
        float w2 = Mth.sin(t * flapSpeed - 0.55F);
        float w3 = Mth.sin(t * flapSpeed - 1.10F);

        this.rightWingInner.yRot = sweepBack + w1 * 0.22F;
        this.rightWingInner.zRot = -baseSpread - w1 * flapAmp;
        this.rightWingMid.yRot = 0.12F + w2 * 0.25F;
        this.rightWingMid.zRot = 0.10F - w2 * (flapAmp * 0.55F);
        this.rightWingOuter.yRot = 0.10F + w3 * 0.28F;
        this.rightWingOuter.zRot = 0.12F - w3 * (flapAmp * 0.45F);

        this.leftWingInner.yRot = -this.rightWingInner.yRot;
        this.leftWingInner.zRot = -this.rightWingInner.zRot;
        this.leftWingMid.yRot = -this.rightWingMid.yRot;
        this.leftWingMid.zRot = -this.rightWingMid.zRot;
        this.leftWingOuter.yRot = -this.rightWingOuter.yRot;
        this.leftWingOuter.zRot = -this.rightWingOuter.zRot;

        // Arms: raised outward during Spears of Light, thrust forward during Laser, gliding otherwise
        if (castingLaser) {
            this.rightArm.xRot = -1.35F;
            this.leftArm.xRot = -1.35F;
            this.rightArm.zRot = 0.18F;
            this.leftArm.zRot = -0.18F;
        } else if (castingSpears) {
            this.rightArm.xRot = -0.65F;
            this.leftArm.xRot = -0.65F;
            this.rightArm.zRot = 0.95F + Mth.sin(t * 0.3F) * 0.08F;
            this.leftArm.zRot = -0.95F - Mth.sin(t * 0.3F) * 0.08F;
        } else {
            this.rightArm.xRot = -0.15F + Mth.sin(t * 0.16F) * 0.08F;
            this.leftArm.xRot = -0.15F - Mth.sin(t * 0.16F) * 0.08F;
            this.rightArm.zRot = 0.38F + Mth.sin(t * 0.20F) * 0.06F;
            this.leftArm.zRot = -0.38F - Mth.sin(t * 0.20F) * 0.06F;
        }

        // Avian legs trailing slightly backward in flight
        float legSway = Mth.sin(t * 0.18F) * 0.08F;
        this.rightLeg.xRot = 0.38F + legSway;
        this.leftLeg.xRot = 0.44F - legSway;
        this.tail.xRot = -0.45F + Mth.sin(t * 0.22F) * 0.12F;
    }
}
