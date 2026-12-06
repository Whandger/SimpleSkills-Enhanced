package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.managers.EquipmentLevelManager;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Applies under-level armor penalties to the actual Armor and Armor Toughness attribute
 * values. Since the HUD reads the same Armor attribute, the visible armor icons now match
 * the player's reduced protection instead of showing the item's full vanilla value.
 */
@Mixin(LivingEntity.class)
public abstract class EquipmentArmorAttributeMixin {
    @ModifyReturnValue(method = "getAttributeValue(Lnet/minecraft/core/Holder;)D", at = @At("RETURN"))
    private double simpleskills$applyEquipmentLevelArmorPenalty(double original, Holder<Attribute> attribute) {
        if (!attribute.equals(Attributes.ARMOR) && !attribute.equals(Attributes.ARMOR_TOUGHNESS)) {
            return original;
        }

        double adjustment = EquipmentLevelManager.getArmorAttributeAdjustment(
                (LivingEntity) (Object) this, attribute);
        return Math.max(0.0D, original + adjustment);
    }
}
