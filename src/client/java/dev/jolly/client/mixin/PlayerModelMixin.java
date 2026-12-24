package dev.jolly.client.mixin;

import dev.jolly.client.render.DriverArms;
import dev.jolly.client.render.JollyAvatarData;
import dev.jolly.client.render.VrPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Puts a driver's hands on the steering wheel and both hands on a gun, and has players in VR move like they do. */
@Mixin(PlayerModel.class)
public class PlayerModelMixin {
	@Shadow
	@Final
	private boolean slim;

	/** Arms in two halves as well, for players in VR. */
	@Inject(method = "createMesh", at = @At("RETURN"))
	private static void jolly$split(CubeDeformation grow, boolean slim, CallbackInfoReturnable<MeshDefinition> cir) {
		VrPose.split(cir.getReturnValue(), grow, slim);
	}

	@Inject(method = "createArmorMeshSet", at = @At("RETURN"))
	private static void jolly$splitArmor(CubeDeformation inner, CubeDeformation outer, CallbackInfoReturnable<ArmorModelSet<MeshDefinition>> cir) {
		VrPose.splitArmor(cir.getReturnValue().chest(), outer);
	}

	@Inject(method = "<init>", at = @At("TAIL"))
	private void jolly$whole(CallbackInfo ci) {
		VrPose.whole(((PlayerModel) (Object) this).root());
	}

	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
	private void jolly$drive(AvatarRenderState state, CallbackInfo ci) {
		VrPose.whole(((PlayerModel) (Object) this).root());
		var figure = state.getData(dev.jolly.client.render.Figure.KEY);
		if (figure != null) {
			figure.apply((PlayerModel) (Object) this);
			return;
		}
		JollyAvatarData data = state.getData(JollyAvatarData.KEY);
		if (data == null) return;
		PlayerModel model = (PlayerModel) (Object) this;
		if (data.vr != null) {
			data.vr.apply(model, slim);
			if (data.leftHand != null) DriverArms.reach(model.leftArm, data.leftHand, -1, slim);
			if (data.rightHand != null) DriverArms.reach(model.rightArm, data.rightHand, 1, slim);
			return;
		}
		if (data.gun != null && !state.isFallFlying && state.swimAmount == 0) data.gun.apply(model, slim, state.isPassenger);
		if (data.kick != null) {
			float up = data.kick.turn().getEulerAnglesXYZ(new org.joml.Vector3f()).x;
			model.rightArm.xRot -= up;
			model.leftArm.xRot -= up;
			model.rightArm.z += data.kick.at().z * 8;
			model.leftArm.z += data.kick.at().z * 8;
		}
		if (data.phone >= 0 && state.swimAmount == 0) {
			var phone = dev.jolly.feature.Clip.of("phone_body");
			var hand = phone.at("hand", data.phone);
			var arm = model.rightArm;
			float x = arm.x, y = arm.y, z = arm.z, rx = arm.xRot, ry = arm.yRot, rz = arm.zRot, w = hand.amount(), down = y - 2; // crouching lowers the shoulders
			DriverArms.reach(arm, new org.joml.Vector3f(-hand.at().x, 24 - hand.at().y + down, hand.at().z), 1, slim);
			arm.setPos(Mth.lerp(w, x, arm.x), Mth.lerp(w, y, arm.y), Mth.lerp(w, z, arm.z));
			arm.setRotation(Mth.lerp(w, rx, arm.xRot), Mth.rotLerpRad(w, ry, arm.yRot), Mth.lerp(w, rz, arm.zRot));
			var look = phone.at("head", data.phone).turn().getEulerAnglesXYZ(new org.joml.Vector3f());
			model.head.xRot = Mth.lerp(Math.min(1, look.x * 3), model.head.xRot, look.x);
			model.head.yRot -= look.y;
		}
		if (data.leftHand != null) DriverArms.reach(model.leftArm, data.leftHand, -1, slim);
		if (data.rightHand != null) DriverArms.reach(model.rightArm, data.rightHand, 1, slim);
	}
}
