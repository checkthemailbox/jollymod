package dev.jolly.client.mixin;

import dev.jolly.client.render.DriverArms;
import dev.jolly.client.render.JollyAvatarData;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Puts a driver's hands on the steering wheel, and both hands on a gun. */
@Mixin(PlayerModel.class)
public class PlayerModelMixin {
	@Shadow
	@Final
	private boolean slim;

	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
	private void jolly$drive(AvatarRenderState state, CallbackInfo ci) {
		JollyAvatarData data = state.getData(JollyAvatarData.KEY);
		if (data == null) return;
		PlayerModel model = (PlayerModel) (Object) this;
		if (data.gun != null && data.leftHand == null && !state.isFallFlying && state.swimAmount == 0) data.gun.apply(model);
		if (data.leftHand != null) DriverArms.reach(model.leftArm, data.leftHand, -1, slim);
		if (data.rightHand != null) DriverArms.reach(model.rightArm, data.rightHand, 1, slim);
	}
}
