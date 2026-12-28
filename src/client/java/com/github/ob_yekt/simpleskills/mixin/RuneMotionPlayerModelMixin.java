package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.imbuement.anim.RuneMotionClient;
import com.github.ob_yekt.simpleskills.imbuement.anim.RuneMotionLibrary;
import com.github.ob_yekt.simpleskills.imbuement.anim.RunePose;
import com.github.ob_yekt.simpleskills.imbuement.anim.ThirdPersonBlade;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Third person: while a player performs a rune technique, the twist of the body, the free arm and the stance
 * of the legs follow the technique's keyframes. The sword arm follows the technique's sweep (solved so the
 * drawn blade lies along it, see {@link ThirdPersonBlade}); stances without a sweep use keyframes.
 */
@Mixin(PlayerModel.class)
public abstract class RuneMotionPlayerModelMixin {
    @Inject(method = "setupAnim", at = @At("TAIL"))
    private void simpleskills$runeTechnique(AvatarRenderState state, CallbackInfo ci) {
        if (state == null) return;
        RuneMotionClient.Active active = RuneMotionClient.get(state.id);
        if (active == null) {
            ThirdPersonBlade.clearGrip(state.id);
            return;
        }
        float w = RuneMotionClient.weight(active);
        RunePose pose = RuneMotionClient.pose(active);
        PlayerModel model = (PlayerModel) (Object) this;

        // Keyframes are written for a right-handed caster; a left-handed one mirrors them.
        boolean right = active.rightHanded();
        float mirror = right ? 1.0F : -1.0F;
        ModelPart sword = right ? model.rightArm : model.leftArm;
        ModelPart support = right ? model.leftArm : model.rightArm;
        ModelPart swordLeg = right ? model.rightLeg : model.leftLeg;
        ModelPart supportLeg = right ? model.leftLeg : model.rightLeg;

        float body = rad(pose.bodyY()) * mirror;
        model.body.yRot = Mth.lerp(w, model.body.yRot, body);
        // The shoulders turn with the body, as in the vanilla swing.
        float twist = model.body.yRot;
        model.rightArm.z = Mth.sin(twist) * 5.0F;
        model.rightArm.x = -Mth.cos(twist) * 5.0F;
        model.leftArm.z = -Mth.sin(twist) * 5.0F;
        model.leftArm.x = Mth.cos(twist) * 5.0F;

        blend(support, w, rad(pose.lArmX()), rad(pose.lArmY()) * mirror + twist, rad(pose.lArmZ()) * mirror);
        // Legs keep their walk cycle; the stance is added on top.
        swordLeg.xRot += rad(pose.rLegX()) * w;
        supportLeg.xRot += rad(pose.lLegX()) * w;

        RuneMotionLibrary.Clip clip = RuneMotionLibrary.clip(active.motion());
        if (clip == null || clip.sweep() == null) {
            blend(sword, w, rad(pose.rArmX()), rad(pose.rArmY()) * mirror + twist, rad(pose.rArmZ()) * mirror);
            ThirdPersonBlade.clearGrip(state.id);
            return;
        }
        // The sword arm: from its normal pose into the sweep and back, the blade laid along the cut.
        Vector3f shoulder = new Vector3f(sword.x, sword.y, sword.z);
        RuneMotionLibrary.Phase phase = RuneMotionLibrary.phase(clip, active.age(), active.motion().duration());
        float restX = sword.xRot;
        float restY = sword.yRot;
        float restZ = sword.zRot;
        ThirdPersonBlade.Pose from = phase.from() == null ? null : ThirdPersonBlade.along(phase.from(), phase.fromU(), right, shoulder);
        ThirdPersonBlade.Pose to = phase.to() == null ? null : ThirdPersonBlade.along(phase.to(), phase.toU(), right, shoulder);
        float fx = from == null ? restX : from.xRot();
        float fy = from == null ? restY : from.yRot();
        float fz = from == null ? restZ : from.zRot();
        Quaternionf fg = from == null ? new Quaternionf() : from.grip();
        float tx = to == null ? restX : to.xRot();
        float ty = to == null ? restY : to.yRot();
        float tz = to == null ? restZ : to.zRot();
        Quaternionf tg = to == null ? new Quaternionf() : to.grip();
        float k = phase.k();
        sword.xRot = Mth.lerp(k, fx, tx);
        sword.yRot = fy + Mth.wrapDegrees((ty - fy) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD * k;
        sword.zRot = Mth.lerp(k, fz, tz);
        ThirdPersonBlade.setGrip(state.id, new Quaternionf(fg).slerp(tg, k));
    }

    private static void blend(ModelPart part, float w, float x, float y, float z) {
        part.xRot = Mth.lerp(w, part.xRot, x);
        part.yRot = Mth.lerp(w, part.yRot, y);
        part.zRot = Mth.lerp(w, part.zRot, z);
    }

    private static float rad(float degrees) {
        return degrees * Mth.DEG_TO_RAD;
    }
}
