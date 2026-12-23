package dev.jolly.client.mixin;

import dev.jolly.client.ParryFlash;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** No time passes in the freeze frame after a parry, and none is made up for later. */
@Mixin(DeltaTracker.Timer.class)
abstract class TimerMixin {
	@Shadow private long lastMs;
	@Shadow private float deltaTicks;

	@Inject(method = "advanceGameTime", at = @At("HEAD"), cancellable = true)
	private void jolly$freeze(long now, CallbackInfoReturnable<Integer> cir) {
		if (!ParryFlash.frozen()) return;
		lastMs = now;
		deltaTicks = 0;
		cir.setReturnValue(0);
	}
}
