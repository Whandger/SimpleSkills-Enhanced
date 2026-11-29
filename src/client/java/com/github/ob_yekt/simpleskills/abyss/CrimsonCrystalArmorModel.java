package com.github.ob_yekt.simpleskills.abyss;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;

/**
 * Modelo 3D volumétrico da armadura Crimson Crystal.
 *
 * O elmo tem uma camada base com inflação 0.5F e uma casca externa 1.0F,
 * além de chifres, viseira, laterais e proteção de queixo como cubos reais.
 * Peitoral, braços, perneiras e botas usam deformação para não parecerem planos.
 */
public final class CrimsonCrystalArmorModel extends EntityModel<HumanoidRenderState> {
    public enum Piece {
        HELMET("crimson_crystal_helmet", "textures/entity/equipment/humanoid/crimson_crystal.png"),
        CHESTPLATE("crimson_crystal_chestplate", "textures/entity/equipment/humanoid/crimson_crystal.png"),
        LEGGINGS("crimson_crystal_leggings", "textures/entity/equipment/humanoid_leggings/crimson_crystal.png"),
        BOOTS("crimson_crystal_boots", "textures/entity/equipment/humanoid/crimson_crystal.png");

        private final String layerName;
        private final String texturePath;

        Piece(String layerName, String texturePath) {
            this.layerName = layerName;
            this.texturePath = texturePath;
        }

        public ModelLayerLocation layerLocation() {
            return new ModelLayerLocation(
                    Identifier.fromNamespaceAndPath("simpleskills", layerName), "main");
        }

        public Identifier texture() {
            return Identifier.fromNamespaceAndPath("simpleskills", texturePath);
        }

        public LayerDefinition createLayer() {
            return switch (this) {
                case HELMET -> createHelmetLayer();
                case CHESTPLATE -> createChestplateLayer();
                case LEGGINGS -> createLeggingsLayer();
                case BOOTS -> createBootsLayer();
            };
        }
    }

    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;

    public CrimsonCrystalArmorModel(ModelPart root) {
        super(root);
        this.head = optional(root, "head");
        this.body = optional(root, "body");
        this.rightArm = optional(root, "right_arm");
        this.leftArm = optional(root, "left_arm");
        this.rightLeg = optional(root, "right_leg");
        this.leftLeg = optional(root, "left_leg");
    }

    private static ModelPart optional(ModelPart root, String name) {
        return root.hasChild(name) ? root.getChild(name) : null;
    }

    public void copyPoseFrom(HumanoidModel<?> source) {
        copyTransform(source.head, head);
        copyTransform(source.body, body);
        copyTransform(source.rightArm, rightArm);
        copyTransform(source.leftArm, leftArm);
        copyTransform(source.rightLeg, rightLeg);
        copyTransform(source.leftLeg, leftLeg);
    }

    private static void copyTransform(ModelPart source, ModelPart target) {
        if (source == null || target == null) return;
        target.x = source.x;
        target.y = source.y;
        target.z = source.z;
        target.xRot = source.xRot;
        target.yRot = source.yRot;
        target.zRot = source.zRot;
    }

    @Override
    public void setupAnim(HumanoidRenderState state) {
        // A pose já calculada pelo PlayerModel/HumanoidModel é copiada pelo poser.
    }

    public static LayerDefinition createHelmetLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeDeformation base = new CubeDeformation(0.5F);
        CubeDeformation shell = new CubeDeformation(1.0F);

        root.addOrReplaceChild("head", CubeListBuilder.create()
                // Base do elmo envolvendo o crânio.
                .texOffs(0, 0).addBox("helmet_base", -4.0F, -8.0F, -4.0F,
                        8.0F, 8.0F, 8.0F, base)
                // Casca externa/overlay 3D, projetada para fora da base.
                .texOffs(32, 0).addBox("helmet_outer_shell", -4.0F, -8.0F, -4.0F,
                        8.0F, 8.0F, 8.0F, shell)
                // Viseira frontal e proteção inferior do rosto.
                .texOffs(40, 0).addBox("raised_visor", -4.5F, -5.4F, -5.05F,
                        9.0F, 2.0F, 1.0F, new CubeDeformation(0.15F))
                .texOffs(16, 0).addBox("chin_guard", -3.5F, -1.2F, -4.55F,
                        7.0F, 2.0F, 1.0F, new CubeDeformation(0.15F))
                // Laterais reforçadas que envolvem as bochechas.
                .texOffs(0, 16).addBox("left_cheek_guard", 3.55F, -4.5F, -3.5F,
                        1.0F, 4.5F, 5.0F, new CubeDeformation(0.12F))
                .texOffs(0, 16).addBox("right_cheek_guard", -4.55F, -4.5F, -3.5F,
                        1.0F, 4.5F, 5.0F, new CubeDeformation(0.12F))
                // Chifres físicos, destacados para fora do topo do elmo.
                .texOffs(32, 0).addBox("left_horn", 3.5F, -10.5F, -3.0F,
                        1.0F, 3.0F, 2.0F, new CubeDeformation(0.1F))
                .texOffs(32, 0).addBox("right_horn", -4.5F, -10.5F, -3.0F,
                        1.0F, 3.0F, 2.0F, new CubeDeformation(0.1F)),
                PartPose.ZERO);

        return LayerDefinition.create(mesh, 64, 32);
    }

    public static LayerDefinition createChestplateLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeDeformation heavy = new CubeDeformation(0.5F);

        root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(16, 16).addBox("chestplate_shell", -4.0F, 0.0F, -2.0F,
                        8.0F, 12.0F, 4.0F, heavy)
                .texOffs(19, 19).addBox("raised_breastplate", -3.5F, 1.0F, -2.65F,
                        7.0F, 6.0F, 1.0F, new CubeDeformation(0.2F)),
                PartPose.ZERO);

        // Ombreiras e braçadeiras mais espessas que o modelo vanilla.
        root.addOrReplaceChild("right_arm", CubeListBuilder.create()
                .texOffs(40, 16).addBox("right_arm_armor", -3.0F, -2.0F, -2.0F,
                        4.0F, 12.0F, 4.0F, new CubeDeformation(0.45F))
                .texOffs(0, 21).addBox("right_pauldron", -3.2F, -2.6F, -2.5F,
                        4.4F, 3.0F, 5.0F, new CubeDeformation(0.65F)),
                PartPose.offset(-5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create()
                .texOffs(40, 16).mirror().addBox("left_arm_armor", -1.0F, -2.0F, -2.0F,
                        4.0F, 12.0F, 4.0F, new CubeDeformation(0.45F))
                .texOffs(0, 21).mirror().addBox("left_pauldron", -1.2F, -2.6F, -2.5F,
                        4.4F, 3.0F, 5.0F, new CubeDeformation(0.65F)),
                PartPose.offset(5.0F, 2.0F, 0.0F));

        return LayerDefinition.create(mesh, 64, 32);
    }

    public static LayerDefinition createLeggingsLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeDeformation heavy = new CubeDeformation(0.5F);

        // A faixa superior da calça cobre somente a cintura (metade inferior do torso).
        // Y=0 colocava esse cubo na altura do peito e fazia a calça parecer um peitoral.
        root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(16, 16).addBox("waist_armor", -4.0F, 6.0F, -2.0F,
                        8.0F, 6.0F, 4.0F, heavy),
                PartPose.ZERO);
        // Keep the base cube at the vanilla 4x12x4 dimensions so the 64x32
        // leggings atlas UVs line up with every face (front, back and sides).
        // CubeDeformation(0.5F) still expands the rendered armor to a chunky 5x13x5.
        root.addOrReplaceChild("right_leg", CubeListBuilder.create()
                .texOffs(0, 16).addBox("right_leg_armor", -2.0F, 0.0F, -2.0F,
                        4.0F, 12.0F, 4.0F, heavy),
                PartPose.offset(-1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create()
                .texOffs(0, 16).mirror().addBox("left_leg_armor", -2.0F, 0.0F, -2.0F,
                        4.0F, 12.0F, 4.0F, heavy),
                PartPose.offset(1.9F, 12.0F, 0.0F));

        return LayerDefinition.create(mesh, 64, 32);
    }

    public static LayerDefinition createBootsLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeDeformation heavy = new CubeDeformation(0.5F);

        root.addOrReplaceChild("right_leg", CubeListBuilder.create()
                .texOffs(0, 21).addBox("right_boot", -2.5F, 6.0F, -2.5F,
                        5.0F, 6.0F, 5.0F, heavy)
                .texOffs(0, 26).addBox("right_boot_front_guard", -2.8F, 7.0F, -2.85F,
                        5.6F, 3.0F, 1.0F, new CubeDeformation(0.15F)),
                PartPose.offset(-1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create()
                .texOffs(0, 21).mirror().addBox("left_boot", -2.5F, 6.0F, -2.5F,
                        5.0F, 6.0F, 5.0F, heavy)
                .texOffs(0, 26).mirror().addBox("left_boot_front_guard", -2.8F, 7.0F, -2.85F,
                        5.6F, 3.0F, 1.0F, new CubeDeformation(0.15F)),
                PartPose.offset(1.9F, 12.0F, 0.0F));

        return LayerDefinition.create(mesh, 64, 32);
    }
}
