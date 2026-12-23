package dev.jolly.client.mixin;

import dev.jolly.client.ParryFlash;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The view stands still in the freeze frame after a parry; how the mouse moved meanwhile counts right after it. */
@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
	@Inject(method = "handleAccumulatedMovement", at = @At("HEAD"), cancellable = true)
	private void jolly$freeze(CallbackInfo ci) {
		if (ParryFlash.frozen() && Minecraft.getInstance().gui.screen() == null) ci.cancel();
	}
}
