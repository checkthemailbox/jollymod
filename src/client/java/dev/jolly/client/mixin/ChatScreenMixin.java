package dev.jolly.client.mixin;

import dev.jolly.client.Visit;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.InBedChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No button and no chat over a visit (Escape still gets you up). */
@Mixin(ChatScreen.class)
abstract class ChatScreenMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void jolly$visit(CallbackInfo ci) {
		if (Visit.on() && (Object) this instanceof InBedChatScreen) ci.cancel();
	}
}
