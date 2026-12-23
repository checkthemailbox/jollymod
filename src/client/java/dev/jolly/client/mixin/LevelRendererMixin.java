package dev.jolly.client.mixin;

import com.mojang.renderpearl.api.commands.RenderPass;
import dev.jolly.client.render.CarGpu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.sugar.Local;

/** Draws the cars (see CarGpu) with the level. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	@org.spongepowered.asm.mixin.Shadow @org.spongepowered.asm.mixin.Final private net.minecraft.client.renderer.state.level.LevelRenderState levelRenderState;

	/** Before the level hands in its own creatures: the renderers can only do one after the other. */
	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;submitFeatures(Lnet/minecraft/client/renderer/state/level/LevelRenderState;Lnet/minecraft/client/renderer/SubmitNodeCollector;Z)V"))
	private void jolly$glimpse(CallbackInfo ci) {
		dev.jolly.client.alpha.Glimpse.prepare(levelRenderState.cameraRenderState);
	}

	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;execute(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder$Inspector;)V", shift = At.Shift.AFTER))
	private void jolly$through(CallbackInfo ci) {
		dev.jolly.client.alpha.Glimpse.cover();
	}

	@Inject(method = "submitFeatures", at = @At("HEAD"))
	private void jolly$newFrame(CallbackInfo ci, @Local(argsOnly = true) net.minecraft.client.renderer.state.level.LevelRenderState state, @Local(argsOnly = true) net.minecraft.client.renderer.SubmitNodeCollector collector) {
		CarGpu.begin();
		dev.jolly.client.Scenes.submit(collector, state.cameraRenderState.pos);
		dev.jolly.client.Visit.submit(collector, state.cameraRenderState.pos);
		dev.jolly.client.alpha.Glimpse.out(collector, state.cameraRenderState);
		dev.jolly.client.CityClient.bullets(collector, state.cameraRenderState.pos);
	}

	@Inject(method = "executeSolid", at = @At("TAIL"))
	private void jolly$cars(CallbackInfo ci, @Local(argsOnly = true) RenderPass pass) {
		CarGpu.drawSolid(pass);
		dev.jolly.client.alpha.Glimpse.drawHole(pass, levelRenderState.cameraRenderState);
		// shortcut: with improved transparency the glass isn't sorted among the other clear things, until it gets its own OIT shader
		if (Minecraft.getInstance().gameRenderer.useImprovedTransparency()) CarGpu.drawGlass(pass);
	}

	/** After the people in the cars, who would hide behind the glass otherwise. */
	@Inject(method = "executeClassicTransparency", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;executeTranslucent(Lcom/mojang/renderpearl/api/commands/RenderPass;)V", shift = At.Shift.AFTER))
	private void jolly$glass(CallbackInfo ci, @Local(argsOnly = true) RenderPass pass) {
		CarGpu.drawGlass(pass);
	}
}
