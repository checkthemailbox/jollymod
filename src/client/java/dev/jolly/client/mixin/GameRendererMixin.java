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
	/** What the world is really drawn with: the sway of walking is in it, and mirrors would slide about without that. */
	@org.spongepowered.asm.mixin.injection.ModifyArg(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"))
	private org.joml.Matrix4f jolly$projection(org.joml.Matrix4f projection) {
		dev.jolly.client.render.CaloraLook.projection.set(projection);
		return projection;
	}

	/** The view over the shoulder in Calora does not sway with every step. */
	@Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
	private void jolly$steady(CallbackInfo ci) {
		if (dev.jolly.client.CityCamera.on()) ci.cancel();
	}

	/** In VR there is no such HUD, and the world is drawn once for each eye and for the camera. */
	@Inject(method = "renderLevel", at = @At("TAIL"))
	private void jolly$cameraFeedInVr(CallbackInfo ci) {
		if (dev.jolly.client.VrPlayers.on()) CameraFeed.capture(((GameRenderer) (Object) this).mainRenderTarget());
	}

	@Inject(method = "render3dHud", at = @At("HEAD"))
	private void jolly$cameraFeed(CallbackInfo ci) {
		dev.jolly.client.render.CaloraLook.apply(((GameRenderer) (Object) this).mainRenderTarget());
		CameraFeed.capture(((GameRenderer) (Object) this).mainRenderTarget());
	}
}
