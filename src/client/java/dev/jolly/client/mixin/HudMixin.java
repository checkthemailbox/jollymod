package dev.jolly.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.jolly.feature.Alpha;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only hearts and armour in the Alpha world, side by side: neither hunger nor experience. */
@Mixin(Hud.class)
abstract class HudMixin {
	private static boolean jolly$alpha() {
		return Alpha.in(Minecraft.getInstance().level);
	}

	/** Nothing but the picture while somebody comes to the Christmas tree. */
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void jolly$visit(CallbackInfo ci, @Local(argsOnly = true) net.minecraft.client.gui.GuiGraphicsExtractor g) {
		if (!dev.jolly.client.Visit.on()) return;
		dev.jolly.client.Visit.draw(g);
		ci.cancel();
	}

	@Inject(method = "extractFood", at = @At("HEAD"), cancellable = true)
	private void jolly$noHunger(CallbackInfo ci) {
		if (jolly$alpha()) ci.cancel();
	}

	@ModifyExpressionValue(method = {"extractHotbarAndDecorations", "nextContextualInfoState"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;hasExperience()Z"))
	private boolean jolly$noExperience(boolean shown) {
		return shown && !jolly$alpha();
	}

	/** Where the hunger is elsewhere: right of the hearts and as low as they are. */
	@ModifyVariable(method = "extractArmor", at = @At("STORE"), name = "yLineArmor")
	private static int jolly$armourLow(int y, @Local(argsOnly = true, ordinal = 0) int hearts) {
		return jolly$alpha() ? hearts : y;
	}

	@ModifyVariable(method = "extractArmor", at = @At("HEAD"), argsOnly = true, ordinal = 3)
	private static int jolly$armourRight(int x) {
		return jolly$alpha() ? x + 101 : x;
	}
}
