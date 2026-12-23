package dev.jolly.client.mixin;

import dev.jolly.feature.Alpha;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The Alpha world does not tell anybody what they have achieved. */
@Mixin(ToastManager.class)
abstract class AlphaToastMixin {
	@Inject(method = "addToast", at = @At("HEAD"), cancellable = true)
	private void jolly$quiet(Toast toast, CallbackInfo ci) {
		if (Alpha.in(Minecraft.getInstance().level) && (toast instanceof RecipeToast || toast instanceof AdvancementToast || toast instanceof TutorialToast)) ci.cancel();
	}
}
