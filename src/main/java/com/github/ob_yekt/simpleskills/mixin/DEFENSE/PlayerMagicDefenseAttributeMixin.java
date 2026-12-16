package com.github.ob_yekt.simpleskills.mixin.DEFENSE;

import com.github.ob_yekt.simpleskills.crafting.MagicDefense;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Gives every player the Magic Defense attribute so crafted armor modifiers have something to apply to. */
@Mixin(Player.class)
public abstract class PlayerMagicDefenseAttributeMixin {
    @Inject(method = "createAttributes", at = @At("RETURN"))
    private static void simpleskills$addMagicDefense(CallbackInfoReturnable<AttributeSupplier.Builder> cir) {
        cir.getReturnValue().add(MagicDefense.ATTRIBUTE);
    }
}
