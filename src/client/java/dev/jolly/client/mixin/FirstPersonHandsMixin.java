package dev.jolly.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jolly.client.phone.PhoneScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While the phone is out, your hands are drawn with it. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class FirstPersonHandsMixin {
	@Inject(method = "submitHandsWithItems", at = @At("HEAD"), cancellable = true)
	private void jolly$holdPhone(float partialTicks, PoseStack pose, SubmitNodeCollector collector, PlayerRenderState playerState,
		FirstPersonHandsAndItemsRenderState state, CallbackInfo ci) {
		var player = Minecraft.getInstance().player;
		if (player != null && dev.jolly.client.render.DriverArms.firstPerson(player)) { // they are on the steering wheel (see DriverArms)
			ci.cancel();
			return;
		}
		if (Minecraft.getInstance().gui.screen() instanceof PhoneScreen) ci.cancel(); // they are drawn with the phone (see PhoneHands)
	}
}
