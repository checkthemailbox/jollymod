package dev.jolly.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.jolly.client.phone.PhoneScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While the phone is out, both first-person hands come up and hold it, like holding a map with two hands. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class FirstPersonHandsMixin {
	@Shadow
	private void renderPlayerHand(PoseStack poseStack, SubmitNodeCollector collector, int light, HumanoidArm arm, PlayerRenderState playerState) {}

	/** A gun in your own view kicks back, and dips and tilts while it is reloaded. */
	@Inject(method = "applyItemArmTransform", at = @At("TAIL"))
	private void jolly$gun(PoseStack pose, HumanoidArm arm, float inverseArmHeight, CallbackInfo ci) {
		var mc = Minecraft.getInstance();
		if (mc.player == null || arm != mc.player.getMainArm()) return;
		var gun = dev.jolly.client.CityClient.pose(mc.player, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
		if (gun == null) return;
		float side = arm == HumanoidArm.RIGHT ? 1 : -1, kick = gun.since() < 5 ? 1 - gun.since() / 5 : 0;
		float dip = gun.reload() < 0 ? 0 : (float) Math.pow(Math.sin(gun.reload() * Math.PI), 0.5);
		pose.translate(-side * 0.3F * gun.up() * (1 - dip), 0.08F * gun.up() * (1 - dip) - dip * 0.22F, kick * 0.12F);
		pose.rotateDegrees(Axis.XP, kick * 5 + dip * 24);
		pose.rotateDegrees(Axis.ZP, side * dip * 28);
	}

	@Inject(method = "submitHandsWithItems", at = @At("HEAD"), cancellable = true)
	private void jolly$holdPhone(float partialTicks, PoseStack pose, SubmitNodeCollector collector, PlayerRenderState playerState,
		FirstPersonHandsAndItemsRenderState state, CallbackInfo ci) {
		var player = Minecraft.getInstance().player;
		if (player != null && dev.jolly.client.render.DriverArms.firstPerson(player)) { // they are on the steering wheel (see DriverArms)
			ci.cancel();
			return;
		}
		if (!(Minecraft.getInstance().gui.screen() instanceof PhoneScreen)) return;
		ci.cancel();
		if (playerState.avatarRenderState == null || playerState.avatarRenderState.isInvisible) return;
		int light = playerState.avatarRenderState.lightCoords;
		for (HumanoidArm arm : HumanoidArm.values()) {
			float invert = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
			pose.pushPose();
			// vanilla's empty-hand arm pose, pulled in and up so each hand grips a side of the phone
			pose.translate(invert * 0.36F, -0.48F, -0.72F);
			pose.rotateDegrees(Axis.YP, invert * 25.0F);
			pose.translate(invert * -1.0F, 3.6F, 3.5F);
			pose.rotateDegrees(Axis.ZP, invert * 120.0F);
			pose.rotateDegrees(Axis.XP, 200.0F);
			pose.rotateDegrees(Axis.YP, invert * -135.0F);
			pose.translate(invert * 5.6F, 0.0F, 0.0F);
			renderPlayerHand(pose, collector, light, arm, playerState);
			pose.popPose();
		}
	}
}
