package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.prayer.GrimoireClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.ScrollWheelHandler;
import org.joml.Vector2i;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Rodinha do mouse com o Grimório na mão: passa as páginas (magias) em vez de trocar o item da hotbar. */
@Mixin(MouseHandler.class)
public abstract class GrimoireMouseScrollMixin {
    @Shadow @Final private ScrollWheelHandler scrollWheelHandler;

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void simpleskills$grimoirePages(long handle, double xoffset, double yoffset, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (handle == 0L || handle != mc.getWindow().handle() || mc.gui.overlay() != null) return;
        boolean staff = com.github.ob_yekt.simpleskills.summoning.ShadowStaffClient.isActive();
        if (!staff && !GrimoireClient.isActive()) return;
        mc.getFramerateLimitTracker().onInputReceived();
        boolean discrete = mc.options.discreteMouseScroll().get();
        double sensitivity = mc.options.mouseWheelSensitivity().get();
        double scaledX = (discrete ? Math.signum(xoffset) : xoffset) * sensitivity;
        double scaledY = (discrete ? Math.signum(yoffset) : yoffset) * sensitivity;
        Vector2i wheel = this.scrollWheelHandler.onMouseScroll(scaledX, scaledY);
        int amount = wheel.y == 0 ? -wheel.x : wheel.y;
        if (amount != 0) {
            if (staff) com.github.ob_yekt.simpleskills.summoning.ShadowStaffClient.onScroll(amount);
            else GrimoireClient.onScroll(amount);
        }
        ci.cancel();
    }
}
