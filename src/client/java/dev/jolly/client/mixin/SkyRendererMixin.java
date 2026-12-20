package dev.jolly.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.commands.RenderPass;
import dev.jolly.client.world.WorldSky;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
abstract class SkyRendererMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"))
	private void jolly$loadSky(CallbackInfo ci, @Local(argsOnly = true) ClientLevel level) {
		WorldSky.prepare(level);
	}

	@Inject(method = "renderEndSky", at = @At("HEAD"), cancellable = true)
	private void jolly$ownSky(RenderPass pass, CallbackInfo ci) {
		if (WorldSky.render(pass)) ci.cancel();
	}
}
