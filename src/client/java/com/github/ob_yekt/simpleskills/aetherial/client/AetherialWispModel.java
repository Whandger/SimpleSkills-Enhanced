package com.github.ob_yekt.simpleskills.aetherial.client;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.aetherial.entity.AetherialWispEntity;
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
 * Elemental Wisp 3D model (64x64 UV sheet):
 * Translucent crystalline outer cube + pulsing luminous inner core cube + flapping pixelated wings +
 * top/bottom halos (Holy variant) or 6 orbiting elemental motes/cubes (Fire, Ice, Storm variants).
 */
public final class AetherialWispModel extends EntityModel<AetherialWispRenderState> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "aetherial_wisp"), "main");

    private final ModelPart root;
    private final ModelPart outerShell;
    private final ModelPart innerCore;
    private final ModelPart rightWing;
    private final ModelPart leftWing;
    private final ModelPart haloTop;
    private final ModelPart haloBottom;
    private final ModelPart[] motes = new ModelPart[6];

    public AetherialWispModel(ModelPart root) {
        super(root);
        this.root = root;
        this.outerShell = root.getChild("outer_shell");
        this.innerCore = this.outerShell.getChild("inner_core");
        this.rightWing = this.outerShell.getChild("right_wing");
        this.leftWing = this.outerShell.getChild("left_wing");
        this.haloTop = this.outerShell.getChild("halo_top");
        this.haloBottom = this.outerShell.getChild("halo_bottom");
        for (int i = 0; i < 6; i++) {
            this.motes[i] = this.outerShell.getChild("mote_" + i);
        }
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // Translucent glowing crystalline cube shell
        PartDefinition shell = root.addOrReplaceChild("outer_shell",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-5.0F, -5.0F, -5.0F, 10.0F, 10.0F, 10.0F),
                PartPose.offset(0.0F, 16.0F, 0.0F));

        // Bright pulsing elemental heart cube inside
        shell.addOrReplaceChild("inner_core",
                CubeListBuilder.create()
                        .texOffs(0, 20).addBox(-2.8F, -2.8F, -2.8F, 5.6F, 5.6F, 5.6F),
                PartPose.ZERO);

        // Stepped pixelated elemental wings
        shell.addOrReplaceChild("right_wing",
                CubeListBuilder.create()
                        .texOffs(0, 34).addBox(-8.5F, -4.0F, -0.5F, 8.5F, 7.0F, 1.0F),
                PartPose.offset(-5.0F, -0.5F, 1.0F));

        shell.addOrReplaceChild("left_wing",
                CubeListBuilder.create()
                        .texOffs(0, 34).mirror().addBox(0.0F, -4.0F, -0.5F, 8.5F, 7.0F, 1.0F),
                PartPose.offset(5.0F, -0.5F, 1.0F));

        // Holy variant square halos (top & bottom)
        shell.addOrReplaceChild("halo_top",
                CubeListBuilder.create()
                        .texOffs(24, 20).addBox(-4.2F, -0.7F, -4.2F, 8.4F, 1.2F, 1.2F)
                        .texOffs(24, 20).addBox(-4.2F, -0.7F, 3.0F, 8.4F, 1.2F, 1.2F)
                        .texOffs(24, 24).addBox(-4.2F, -0.7F, -3.0F, 1.2F, 1.2F, 6.0F)
                        .texOffs(24, 24).addBox(3.0F, -0.7F, -3.0F, 1.2F, 1.2F, 6.0F),
                PartPose.offset(0.0F, -7.8F, 0.0F));

        shell.addOrReplaceChild("halo_bottom",
                CubeListBuilder.create()
                        .texOffs(24, 20).addBox(-4.2F, -0.7F, -4.2F, 8.4F, 1.2F, 1.2F)
                        .texOffs(24, 20).addBox(-4.2F, -0.7F, 3.0F, 8.4F, 1.2F, 1.2F)
                        .texOffs(24, 24).addBox(-4.2F, -0.7F, -3.0F, 1.2F, 1.2F, 6.0F)
                        .texOffs(24, 24).addBox(3.0F, -0.7F, -3.0F, 1.2F, 1.2F, 6.0F),
                PartPose.offset(0.0F, 7.8F, 0.0F));

        // 6 orbiting elemental cubes/flames/crystals for Fire, Ice & Storm variants
        for (int i = 0; i < 6; i++) {
            shell.addOrReplaceChild("mote_" + i,
                    CubeListBuilder.create()
                            .texOffs(24, 34).addBox(-1.2F, -1.2F, -1.2F, 2.4F, 2.4F, 2.4F),
                    PartPose.ZERO);
        }

        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(AetherialWispRenderState state) {
        super.setupAnim(state);
        float t = state.ageInTicks;
        boolean holy = state.variant == AetherialWispEntity.VARIANT_HOLY;

        // Floating hover bob + slight tilt
        this.outerShell.y = 15.5F + Mth.sin(t * 0.18F) * 1.6F;
        this.outerShell.yRot = state.yRot * Mth.DEG_TO_RAD * 0.5F + Mth.sin(t * 0.09F) * 0.14F;
        this.outerShell.zRot = Mth.cos(t * 0.11F) * 0.08F;

        // Inner core spins briskly and pulses when casting
        float pulse = state.castTicks > 0 ? 1.25F : (1.0F + Mth.sin(t * 0.28F) * 0.10F);
        this.innerCore.xScale = pulse;
        this.innerCore.yScale = pulse;
        this.innerCore.zScale = pulse;
        this.innerCore.yRot = t * 0.10F;
        this.innerCore.xRot = t * 0.07F;

        // Lively fluttering elemental wings
        float flap = Mth.sin(t * (state.castTicks > 0 ? 0.75F : 0.48F)) * 0.52F;
        this.rightWing.yRot = 0.35F + flap;
        this.rightWing.zRot = -0.18F + flap * 0.35F;
        this.leftWing.yRot = -0.35F - flap;
        this.leftWing.zRot = 0.18F - flap * 0.35F;

        // Variant-specific accents
        this.haloTop.visible = holy;
        this.haloBottom.visible = holy;
        if (holy) {
            this.haloTop.yRot = t * 0.07F;
            this.haloBottom.yRot = -t * 0.07F;
            this.haloTop.y = -7.8F + Mth.sin(t * 0.20F) * 0.5F;
            this.haloBottom.y = 7.8F - Mth.sin(t * 0.20F) * 0.5F;
        }

        for (int i = 0; i < 6; i++) {
            ModelPart mote = this.motes[i];
            mote.visible = !holy;
            if (!holy) {
                float ang = t * 0.09F + i * (Mth.TWO_PI / 6.0F);
                float r = 7.6F + Mth.sin(t * 0.16F + i) * 0.9F;
                mote.x = Mth.cos(ang) * r;
                mote.z = Mth.sin(ang) * r;
                mote.y = Mth.sin(t * 0.22F + i * 1.4F) * 4.5F;
                mote.yRot = ang;
                mote.xRot = t * 0.12F + i;
            }
        }
    }
}
