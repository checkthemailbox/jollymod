package dev.jolly.client.mixin;

import dev.jolly.client.alpha.AlphaFall;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whoever falls into the Alpha world does not see the moon under their feet before there is land. */
@Mixin(SkyRenderer.class)
abstract class SkyRendererMixin {
	@Inject(method = "renderSunMoonAndStars", at = @At("HEAD"), cancellable = true)
	private void jolly$fall(CallbackInfo ci) {
		if (AlphaFall.falls()) ci.cancel();
	}
}
