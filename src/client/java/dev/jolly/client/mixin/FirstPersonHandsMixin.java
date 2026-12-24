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
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While the phone is out, your hands are drawn with it. A gun is held with both. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class FirstPersonHandsMixin {
	/** The snowball cannon kicks. */
	@com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method = "submitHandsWithItems")
	private void jolly$kick(float partialTicks, PoseStack pose, SubmitNodeCollector collector, PlayerRenderState playerState,
		FirstPersonHandsAndItemsRenderState state, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
		pose.pushPose();
		if (Minecraft.getInstance().player != null) dev.jolly.client.CannonKick.apply(Minecraft.getInstance().player, pose, partialTicks);
		original.call(partialTicks, pose, collector, playerState, state);
		pose.popPose();
	}

	/** Vivecraft draws each hand by itself, where the controller is. */
	@com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method = "submitArmWithItem")
	private void jolly$gunInVr(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, float partialTicks, float pitch, net.minecraft.world.InteractionHand hand, float attack,
		net.minecraft.world.item.ItemStack stack, float down, PoseStack pose, SubmitNodeCollector collector, int light, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
		var player = Minecraft.getInstance().player;
		var gun = player == null || hand != net.minecraft.world.InteractionHand.MAIN_HAND || !(stack.getItem() instanceof dev.jolly.feature.Guns.GunItem) || !dev.jolly.client.VrPlayers.on() ? null : dev.jolly.client.CityClient.pose(player, partialTicks);
		original.call(playerState, state, partialTicks, pitch, hand, attack, gun == null ? stack : net.minecraft.world.item.ItemStack.EMPTY, down, pose, collector, light);
		if (gun != null) gun.submitHand(pose, collector, light);
	}

	@Inject(method = "submitHandsWithItems", at = @At("HEAD"), cancellable = true)
	private void jolly$holdPhone(float partialTicks, PoseStack pose, SubmitNodeCollector collector, PlayerRenderState playerState,
		FirstPersonHandsAndItemsRenderState state, CallbackInfo ci) {
		var player = Minecraft.getInstance().player;
		if (player != null && dev.jolly.client.render.DriverArms.firstPerson(player)) { // they are on the steering wheel (see DriverArms)
			ci.cancel();
			return;
		}
		if (!(Minecraft.getInstance().gui.screen() instanceof PhoneScreen)) {
			var gun = player == null || player.getMainArm() != HumanoidArm.RIGHT ? null : dev.jolly.client.CityClient.pose(player, partialTicks);
			if (gun == null || state.handRenderSelection == null || playerState.avatarRenderState == null || playerState.avatarRenderState.isInvisible) return;
			dev.jolly.client.CityClient.handHeight = state.mainHandHeight;
			ci.cancel(); // both arms and the gun in them (see GunPose)
			pose.pushPose();
			pose.rotateDegrees(Axis.XP, (state.viewXRot - state.xBob) * 0.1F);
			pose.rotateDegrees(Axis.YP, (state.viewYRot - state.yBob) * 0.1F);
			gun.submitView(player, pose, collector, playerState.avatarRenderState.lightCoords, dev.jolly.client.CityClient.aim(partialTicks),
				1 - net.minecraft.util.Mth.lerp(partialTicks, state.oldMainHandHeight, state.mainHandHeight));
			pose.popPose();
			return;
		}
		ci.cancel(); // they are drawn with the phone (see PhoneHands)
	}
}
