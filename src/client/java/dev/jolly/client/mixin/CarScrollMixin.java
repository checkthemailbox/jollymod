package dev.jolly.client.mixin;

import dev.jolly.client.CarGears;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While you drive a car, the scroll wheel shifts its gears instead of changing the hotbar slot. */
@Mixin(MouseHandler.class)
public class CarScrollMixin {
	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void jolly$shiftGears(long window, double x, double y, CallbackInfo ci) {
		if (CarGears.onScroll(y)) ci.cancel();
	}
}
