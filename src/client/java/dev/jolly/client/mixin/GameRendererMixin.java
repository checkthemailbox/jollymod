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
	/** What the world is really drawn with: the sway of walking is in it, and what is seen through Steve's hole would slide about without that. */
	@org.spongepowered.asm.mixin.injection.ModifyArg(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"))
	private org.joml.Matrix4f jolly$projection(org.joml.Matrix4f projection) {
		dev.jolly.client.alpha.Glimpse.projection.set(projection);
		return projection;
	}

	/** In VR there is no such HUD, and the world is drawn once for each eye and for the camera. */
	@Inject(method = "renderLevel", at = @At("TAIL"))
	private void jolly$cameraFeedInVr(CallbackInfo ci) {
		if (dev.jolly.client.VrPlayers.on()) CameraFeed.capture(((GameRenderer) (Object) this).mainRenderTarget());
	}

	@Inject(method = "render3dHud", at = @At("HEAD"))
	private void jolly$cameraFeed(CallbackInfo ci) {
		CameraFeed.capture(((GameRenderer) (Object) this).mainRenderTarget());
	}
}
