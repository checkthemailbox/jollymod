package dev.jolly.client.mixin;

import dev.jolly.client.phone.CameraFeed;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Grabs the finished world image for the phone camera, before the hand and HUD are drawn over it. */
@Mixin(GameRenderer.class)
public class GameRendererMixin {
	@Inject(method = "render3dHud", at = @At("HEAD"))
	private void jolly$cameraFeed(CallbackInfo ci) {
		CameraFeed.capture(((GameRenderer) (Object) this).mainRenderTarget());
	}
}
