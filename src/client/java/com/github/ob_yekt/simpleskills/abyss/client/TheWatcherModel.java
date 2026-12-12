package com.github.ob_yekt.simpleskills.abyss.client;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.abyss.entity.TheWatcherEntity;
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
 * Tall (~1.5x Steve), severely hunched Abyssal humanoid model:
 * ultra-long two-segment arms almost touching the ground, deformed crouched legs,
 * jagged abyssal dorsal ridge, and small forward-tilted head that cocks sideways when stared at.
 */
public final class TheWatcherModel extends EntityModel<TheWatcherRenderState> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "the_watcher"), "main");

    private final ModelPart pelvis;
    private final ModelPart torso;
    private final ModelPart head;
    private final ModelPart rightArm;
    private final ModelPart rightForearm;
    private final ModelPart leftArm;
    private final ModelPart leftForearm;
    private final ModelPart rightThigh;
    private final ModelPart rightShin;
    private final ModelPart leftThigh;
    private final ModelPart leftShin;

    public TheWatcherModel(ModelPart root) {
        super(root);
        this.pelvis = root.getChild("pelvis");
        this.torso = this.pelvis.getChild("torso");
        this.head = this.torso.getChild("head");
        this.rightArm = this.torso.getChild("right_arm");
        this.rightForearm = this.rightArm.getChild("right_forearm");
        this.leftArm = this.torso.getChild("left_arm");
        this.leftForearm = this.leftArm.getChild("left_forearm");
        this.rightThigh = this.pelvis.getChild("right_thigh");
        this.rightShin = this.rightThigh.getChild("right_shin");
        this.leftThigh = this.pelvis.getChild("left_thigh");
        this.leftShin = this.leftThigh.getChild("left_shin");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // Pelvis at y = 0.0 -> legs extend 24 units down to ground (y = 24), torso rises ~20 units up -> ~44 units (~2.75 blocks!)
        PartDefinition pelvis = root.addOrReplaceChild("pelvis",
                CubeListBuilder.create()
                        .texOffs(0, 38).addBox(-4.5F, -3.0F, -3.0F, 9.0F, 5.0F, 6.0F),
                PartPose.offset(0.0F, 2.0F, 2.0F));

        // Severely hunched torso & jagged stone spine plates
        PartDefinition torso = pelvis.addOrReplaceChild("torso",
                CubeListBuilder.create()
                        .texOffs(0, 16).addBox(-5.0F, -18.0F, -3.5F, 10.0F, 16.0F, 7.0F)
                        // Hunched upper back hump
                        .texOffs(0, 22).addBox(-4.0F, -20.5F, -1.5F, 8.0F, 5.0F, 6.0F),
                PartPose.offsetAndRotation(0.0F, -2.5F, 0.0F, 0.42F, 0.0F, 0.0F));

        // Jagged dorsal abyssal rock ridges along spine
        torso.addOrReplaceChild("spine_1",
                CubeListBuilder.create().texOffs(18, 22).addBox(-1.5F, -22.5F, 2.5F, 3.0F, 4.0F, 3.0F),
                PartPose.rotation(-0.25F, 0.0F, 0.0F));
        torso.addOrReplaceChild("spine_2",
                CubeListBuilder.create().texOffs(18, 22).addBox(-1.2F, -17.0F, 3.0F, 2.4F, 4.0F, 2.5F),
                PartPose.rotation(-0.15F, 0.0F, 0.0F));
        torso.addOrReplaceChild("spine_3",
                CubeListBuilder.create().texOffs(18, 22).addBox(-1.0F, -11.5F, 2.8F, 2.0F, 3.5F, 2.2F),
                PartPose.rotation(-0.10F, 0.0F, 0.0F));

        // Small, gaunt, forward-inclined head
        torso.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-3.0F, -6.5F, -4.5F, 6.0F, 7.0F, 6.0F),
                PartPose.offset(0.0F, -17.5F, -3.2F));

        // Ultra-long arms nearly reaching the ground (15 + 17 = 32 units long!)
        PartDefinition rightArm = torso.addOrReplaceChild("right_arm",
                CubeListBuilder.create()
                        .texOffs(40, 0).addBox(-3.0F, -1.5F, -1.8F, 3.5F, 16.0F, 3.6F),
                PartPose.offset(-5.2F, -16.5F, -1.0F));
        PartDefinition rightForearm = rightArm.addOrReplaceChild("right_forearm",
                CubeListBuilder.create()
                        .texOffs(40, 12).addBox(-1.5F, 0.0F, -1.6F, 3.0F, 17.5F, 3.2F),
                PartPose.offset(-1.2F, 14.0F, 0.0F));
        addClaws(rightForearm, -0.8F);

        PartDefinition leftArm = torso.addOrReplaceChild("left_arm",
                CubeListBuilder.create()
                        .texOffs(40, 0).mirror().addBox(-0.5F, -1.5F, -1.8F, 3.5F, 16.0F, 3.6F),
                PartPose.offset(5.2F, -16.5F, -1.0F));
        PartDefinition leftForearm = leftArm.addOrReplaceChild("left_forearm",
                CubeListBuilder.create()
                        .texOffs(40, 12).mirror().addBox(-1.5F, 0.0F, -1.6F, 3.0F, 17.5F, 3.2F),
                PartPose.offset(1.2F, 14.0F, 0.0F));
        addClaws(leftForearm, 0.8F);

        // Deformed, permanently crouched two-segment legs
        PartDefinition rightThigh = pelvis.addOrReplaceChild("right_thigh",
                CubeListBuilder.create()
                        .texOffs(40, 32).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 13.0F, 4.0F),
                PartPose.offset(-3.4F, 1.0F, 0.0F));
        rightThigh.addOrReplaceChild("right_shin",
                CubeListBuilder.create()
                        .texOffs(40, 46).addBox(-1.7F, 0.0F, -1.8F, 3.4F, 14.0F, 3.6F)
                        .texOffs(40, 56).addBox(-2.0F, 12.2F, -4.2F, 4.0F, 2.0F, 5.5F),
                PartPose.offset(0.0F, 12.0F, 0.0F));

        PartDefinition leftThigh = pelvis.addOrReplaceChild("left_thigh",
                CubeListBuilder.create()
                        .texOffs(40, 32).mirror().addBox(-2.0F, 0.0F, -2.0F, 4.0F, 13.0F, 4.0F),
                PartPose.offset(3.4F, 1.0F, 0.0F));
        leftThigh.addOrReplaceChild("left_shin",
                CubeListBuilder.create()
                        .texOffs(40, 46).mirror().addBox(-1.7F, 0.0F, -1.8F, 3.4F, 14.0F, 3.6F)
                        .texOffs(40, 56).mirror().addBox(-2.0F, 12.2F, -4.2F, 4.0F, 2.0F, 5.5F),
                PartPose.offset(0.0F, 12.0F, 0.0F));

        return LayerDefinition.create(mesh, 64, 64);
    }

    private static void addClaws(PartDefinition forearm, float sideSign) {
        for (int i = -1; i <= 1; i++) {
            forearm.addOrReplaceChild("claw_" + (i + 1),
                    CubeListBuilder.create().texOffs(52, 24).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 4.5F, 1.0F),
                    PartPose.offsetAndRotation(i * 0.9F, 17.0F, -0.4F, 0.25F, 0.0F, sideSign * 0.08F));
        }
    }

    @Override
    public void setupAnim(TheWatcherRenderState state) {
        super.setupAnim(state);

        boolean hunting = state.watcherState == TheWatcherEntity.STATE_HUNTING;
        float walkPos = state.walkAnimationPos;
        float walkSpeed = state.walkAnimationSpeed;
        float age = state.ageInTicks;

        // Crouched hunch deepens aggressively during Stage 3 silent sprint!
        this.pelvis.y = hunting ? 4.8F : 2.2F;
        this.torso.xRot = hunting ? 0.92F : (0.48F + Mth.sin(age * 0.06F) * 0.02F);

        // Head looks at player; tilts unnaturally sideways if player stares at it for > 2.25s!
        float tiltProgress = Mth.clamp((state.stareTicks - 45.0F) / 55.0F, 0.0F, 1.0F);
        float eerieTilt = tiltProgress * 0.68F; // up to ~39 degrees unsettling head cock!
        this.head.xRot = -this.torso.xRot * 0.72F + (state.xRot * Mth.DEG_TO_RAD) * 0.5F;
        this.head.yRot = (state.yRot * Mth.DEG_TO_RAD) * 0.75F;
        this.head.zRot = eerieTilt;

        // Deformed crouched legs with lanky predatory stride
        float legSwing = Mth.cos(walkPos * 0.68F) * (hunting ? 0.95F : 0.45F) * walkSpeed;
        this.rightThigh.xRot = -0.52F + legSwing;
        this.rightShin.xRot = 0.82F - Math.max(0.0F, legSwing) * 0.45F;
        this.leftThigh.xRot = -0.52F - legSwing;
        this.leftShin.xRot = 0.82F - Math.max(0.0F, -legSwing) * 0.45F;

        // Ultra-long arms hanging near the floor, swinging rapidly during silent hunt sprint
        float attackSwing = state.attackTick > 0
                ? Mth.sin((state.attackTick / 12.0F) * (float) Math.PI) * 1.45F : 0.0F;
        if (hunting) {
            float armSwing = Mth.cos(walkPos * 0.68F + (float) Math.PI) * 1.05F * walkSpeed;
            this.rightArm.xRot = -0.68F + armSwing - attackSwing;
            this.rightForearm.xRot = -0.35F;
            this.leftArm.xRot = -0.68F - armSwing - attackSwing * 0.85F;
            this.leftForearm.xRot = -0.35F;
        } else {
            float sway = Mth.sin(age * 0.05F) * 0.04F;
            this.rightArm.xRot = -0.38F + sway - legSwing * 0.35F;
            this.rightForearm.xRot = -0.18F;
            this.leftArm.xRot = -0.38F - sway + legSwing * 0.35F;
            this.leftForearm.xRot = -0.18F;
        }
        this.rightArm.zRot = 0.08F;
        this.leftArm.zRot = -0.08F;
    }
}
