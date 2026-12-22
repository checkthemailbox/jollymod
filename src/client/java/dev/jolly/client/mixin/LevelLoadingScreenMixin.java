package dev.jolly.client.mixin;

import dev.jolly.client.CityArrival;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Calora loads behind a picture of its own, and so does the world you go home to. */
@Mixin(LevelLoadingScreen.class)
abstract class LevelLoadingScreenMixin {
	@Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
	private void jolly$sunset(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a, CallbackInfo ci) {
		if (!CityArrival.loads()) return;
		CityArrival.picture(graphics);
		ci.cancel();
	}

	/** No text and no map of chunks; the narrator has spoken by then. */
	@Inject(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/LevelLoadTracker;statusView()Lnet/minecraft/server/level/progress/ChunkLoadStatusView;"), cancellable = true)
	private void jolly$quiet(CallbackInfo ci) {
		if (CityArrival.loads()) ci.cancel();
	}
}
