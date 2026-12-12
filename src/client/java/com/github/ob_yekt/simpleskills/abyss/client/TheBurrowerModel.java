package com.github.ob_yekt.simpleskills.abyss.client;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.abyss.entity.TheBurrowerEntity;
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
 * Low, elongated subterranean quadruped model:
 * armored Abyssal rock carapace, jagged crimson dorsal crystals, flattened eyeless head,
 * wide hinged jaw lined with crystalline teeth, 4 heavy digging-clawed limbs, and segmented tail.
 */
public final class TheBurrowerModel extends EntityModel<TheBurrowerRenderState> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "the_burrower"), "main");

    private final ModelPart rootBody;
    private final ModelPart head;
    private final ModelPart lowerJaw;
    private final ModelPart tail1;
    private final ModelPart tail2;
    private final ModelPart frontRightLeg;
    private final ModelPart frontLeftLeg;
    private final ModelPart backRightLeg;
    private final ModelPart backLeftLeg;

    public TheBurrowerModel(ModelPart root) {
        super(root);
        this.rootBody = root.getChild("body");
        this.head = this.rootBody.getChild("head");
        this.lowerJaw = this.head.getChild("lower_jaw");
        this.tail1 = this.rootBody.getChild("tail_1");
        this.tail2 = this.tail1.getChild("tail_2");
        this.frontRightLeg = this.rootBody.getChild("front_right_leg");
        this.frontLeftLeg = this.rootBody.getChild("front_left_leg");
        this.backRightLeg = this.rootBody.getChild("back_right_leg");
        this.backLeftLeg = this.rootBody.getChild("back_left_leg");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // Low, elongated armored Abyssal rock body
        PartDefinition body = root.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-6.5F, -5.0F, -10.5F, 13.0F, 8.5F, 21.0F)
                        // Heavy armored shoulder ridge
                        .texOffs(0, 12).addBox(-7.5F, -6.0F, -9.5F, 15.0F, 5.5F, 9.0F),
                PartPose.offset(0.0F, 17.0F, 0.0F));

        // Embedded dorsal crimson crystals jutting along the spine & shoulders
        addCrystal(body, "dorsal_1", 0.0F, -5.8F, -5.5F, 3.2F, 8.5F, 3.2F, -0.22F, 0.15F, 0.0F);
        addCrystal(body, "dorsal_2", 0.0F, -5.2F, -0.5F, 3.8F, 10.5F, 3.8F, -0.30F, -0.20F, 0.0F);
        addCrystal(body, "dorsal_3", 0.0F, -4.8F, 4.5F, 3.0F, 7.8F, 3.0F, -0.35F, 0.25F, 0.0F);
        addCrystal(body, "dorsal_l1", 3.6F, -5.0F, -3.0F, 2.2F, 6.2F, 2.2F, -0.25F, 0.10F, 0.42F);
        addCrystal(body, "dorsal_r1", -3.6F, -5.0F, -3.0F, 2.2F, 6.2F, 2.2F, -0.25F, -0.10F, -0.42F);
        addCrystal(body, "dorsal_l2", 3.2F, -4.5F, 2.5F, 2.0F, 5.4F, 2.0F, -0.32F, 0.0F, 0.38F);
        addCrystal(body, "dorsal_r2", -3.2F, -4.5F, 2.5F, 2.0F, 5.4F, 2.0F, -0.32F, 0.0F, -0.38F);

        // Flattened, eyeless armored head with upper snout & crystalline upper fangs
        PartDefinition head = body.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(64, 0).addBox(-5.5F, -3.5F, -10.5F, 11.0F, 4.8F, 11.0F)
                        // Heavy armored brow plate (eyeless subterranean profile)
                        .texOffs(64, 16).addBox(-4.8F, -4.6F, -8.5F, 9.6F, 2.2F, 8.0F),
                PartPose.offset(0.0F, -1.5F, -10.5F));

        // Crystalline upper fangs lining the snout
        for (int i = -2; i <= 2; i++) {
            head.addOrReplaceChild("upper_tooth_" + (i + 2),
                    CubeListBuilder.create().texOffs(52, 40).addBox(-0.6F, 0.0F, -0.6F, 1.2F, 2.4F, 1.2F),
                    PartPose.offset(i * 2.0F, 0.8F, -9.5F + Math.abs(i) * 0.8F));
        }

        // Wide hinged lower jaw lined with crystalline lower teeth
        PartDefinition lowerJaw = head.addOrReplaceChild("lower_jaw",
                CubeListBuilder.create()
                        .texOffs(64, 22).addBox(-5.0F, 0.0F, -9.8F, 10.0F, 3.0F, 10.0F),
                PartPose.offset(0.0F, 1.2F, -0.8F));
        for (int i = -2; i <= 2; i++) {
            lowerJaw.addOrReplaceChild("lower_tooth_" + (i + 2),
                    CubeListBuilder.create().texOffs(56, 40).addBox(-0.55F, -2.0F, -0.55F, 1.1F, 2.2F, 1.1F),
                    PartPose.offset(i * 1.9F, 0.2F, -8.8F + Math.abs(i) * 0.8F));
        }

        // Segmented low armored tail
        PartDefinition tail1 = body.addOrReplaceChild("tail_1",
                CubeListBuilder.create()
                        .texOffs(0, 14).addBox(-4.0F, -2.8F, 0.0F, 8.0F, 5.5F, 10.0F),
                PartPose.offset(0.0F, -0.5F, 10.0F));
        tail1.addOrReplaceChild("tail_2",
                CubeListBuilder.create()
                        .texOffs(24, 16).addBox(-2.5F, -1.8F, 0.0F, 5.0F, 3.8F, 9.5F),
                PartPose.offset(0.0F, 0.5F, 9.5F));

        // 4 heavy splayed digging limbs with large bone-stone claws & forearm crimson spurs
        buildDiggingLeg(body, "front_right_leg", -7.5F, 0.0F, -7.0F, -1.0F, true);
        buildDiggingLeg(body, "front_left_leg", 7.5F, 0.0F, -7.0F, 1.0F, true);
        buildDiggingLeg(body, "back_right_leg", -6.8F, 0.5F, 7.0F, -1.0F, false);
        buildDiggingLeg(body, "back_left_leg", 6.8F, 0.5F, 7.0F, 1.0F, false);

        return LayerDefinition.create(mesh, 128, 64);
    }

    private static void addCrystal(PartDefinition parent, String name,
                                   float x, float y, float z,
                                   float w, float h, float d,
                                   float rx, float ry, float rz) {
        parent.addOrReplaceChild(name,
                CubeListBuilder.create().texOffs(50, 38).addBox(-w * 0.5F, -h, -d * 0.5F, w, h, d),
                PartPose.offsetAndRotation(x, y, z, rx, ry, rz));
    }

    private static void buildDiggingLeg(PartDefinition body, String name,
                                        float x, float y, float z, float sideSign, boolean front) {
        float w = front ? 4.8F : 4.2F;
        PartDefinition leg = body.addOrReplaceChild(name,
                CubeListBuilder.create()
                        .texOffs(0, 36).addBox(sideSign < 0 ? -w : 0.0F, -1.5F, -2.4F, w, 8.2F, 4.8F),
                PartPose.offset(x, y, z));

        // 3 massive curved subterranean digging claws
        float clawBaseX = sideSign < 0 ? -w * 0.55F : w * 0.55F;
        for (int c = -1; c <= 1; c++) {
            leg.addOrReplaceChild("claw_" + (c + 1),
                    CubeListBuilder.create()
                            .texOffs(34, 40).addBox(-0.7F, -0.7F, -4.8F, 1.4F, 1.8F, 5.2F),
                    PartPose.offsetAndRotation(clawBaseX + c * 1.4F, 6.2F, -1.6F, 0.20F, c * 0.14F, 0.0F));
        }

        if (front) {
            // Crimson crystal spur protruding from the forearm
            leg.addOrReplaceChild("spur",
                    CubeListBuilder.create()
                            .texOffs(54, 40).addBox(-1.0F, -4.5F, -1.0F, 2.0F, 5.0F, 2.0F),
                    PartPose.offsetAndRotation(sideSign * 3.8F, 1.5F, 1.2F, -0.35F, 0.0F, sideSign * 0.55F));
        }
    }

    @Override
    public void setupAnim(TheBurrowerRenderState state) {
        super.setupAnim(state);

        float depth = state.burrowDepth;
        float walkPos = state.walkAnimationPos;
        float walkSpeed = state.walkAnimationSpeed;
        float age = state.ageInTicks;

        // Sink body smoothly into the floor when burrowed / stalking / retreating!
        float tremor = state.burrowState == TheBurrowerEntity.STATE_STALKING
                ? Mth.sin(age * 1.8F) * 0.65F : 0.0F;
        this.rootBody.y = 17.0F + depth * 12.5F + tremor
                + (state.burrowState == TheBurrowerEntity.STATE_DASH_WINDUP ? 1.8F : 0.0F);
        this.rootBody.xRot = switch (state.burrowState) {
            case TheBurrowerEntity.STATE_EMERGING -> -0.35F;
            case TheBurrowerEntity.STATE_RETREATING -> 0.42F;
            case TheBurrowerEntity.STATE_DASH_WINDUP -> 0.22F;
            case TheBurrowerEntity.STATE_DASHING -> -0.14F;
            default -> 0.0F;
        };

        this.head.yRot = (state.yRot * Mth.DEG_TO_RAD) * 0.55F;
        this.head.xRot = (state.xRot * Mth.DEG_TO_RAD) * 0.45F;

        // Wide menacing jaw snap during ambush, dash, & melee attacks
        float jawOpen = 0.12F + Mth.sin(age * 0.12F) * 0.06F;
        if (state.burrowState == TheBurrowerEntity.STATE_EMERGING
                || state.burrowState == TheBurrowerEntity.STATE_DASH_WINDUP
                || state.burrowState == TheBurrowerEntity.STATE_DASHING) {
            jawOpen = 0.74F;
        } else if (state.attackTick > 0) {
            jawOpen = 0.15F + Mth.sin((state.attackTick / 14.0F) * (float) Math.PI) * 0.68F;
        }
        this.lowerJaw.xRot = jawOpen;

        // Tail sway
        this.tail1.yRot = Mth.sin(walkPos * 0.65F + age * 0.08F) * 0.25F;
        this.tail2.yRot = Mth.sin(walkPos * 0.65F + age * 0.08F - 0.8F) * 0.32F;

        // Heavy quadruped stride + violent front-claw swipe on attack
        float stride = Mth.cos(walkPos * 0.72F) * 0.65F * walkSpeed;
        float swipe = state.attackTick > 0
                ? Mth.sin((state.attackTick / 14.0F) * (float) Math.PI) * 1.15F : 0.0F;

        this.frontRightLeg.xRot = stride - swipe;
        this.frontLeftLeg.xRot = -stride - swipe * 0.85F;
        this.backRightLeg.xRot = -stride;
        this.backLeftLeg.xRot = stride;

        this.frontRightLeg.zRot = 0.22F;
        this.frontLeftLeg.zRot = -0.22F;
        this.backRightLeg.zRot = 0.18F;
        this.backLeftLeg.zRot = -0.18F;
    }
}
