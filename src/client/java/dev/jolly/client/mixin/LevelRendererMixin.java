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
	@Inject(method = "submitFeatures", at = @At("HEAD"))
	private void jolly$newFrame(CallbackInfo ci) {
		CarGpu.begin();
	}

	@Inject(method = "executeSolid", at = @At("TAIL"))
	private void jolly$cars(CallbackInfo ci, @Local(argsOnly = true) RenderPass pass) {
		CarGpu.drawSolid(pass);
		// shortcut: with improved transparency the glass isn't sorted among the other clear things, until it gets its own OIT shader
		if (Minecraft.getInstance().gameRenderer.useImprovedTransparency()) CarGpu.drawGlass(pass);
	}

	/** After the people in the cars, who would hide behind the glass otherwise. */
	@Inject(method = "executeClassicTransparency", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;executeTranslucent(Lcom/mojang/renderpearl/api/commands/RenderPass;)V", shift = At.Shift.AFTER))
	private void jolly$glass(CallbackInfo ci, @Local(argsOnly = true) RenderPass pass) {
		CarGpu.drawGlass(pass);
	}
}
