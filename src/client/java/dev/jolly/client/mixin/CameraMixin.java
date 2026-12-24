package dev.jolly.client.mixin;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leans the view with the car you sit in, and films the visits to the Christmas tree. */
@Mixin(Camera.class)
abstract class CameraMixin {
	@Shadow private Entity entity;
	@Shadow private net.minecraft.world.phys.Vec3 position;
	@Shadow @org.spongepowered.asm.mixin.Final private org.joml.Quaternionf rotation;
	@Shadow @org.spongepowered.asm.mixin.Final private org.joml.Vector3f forwards;
	@Shadow @org.spongepowered.asm.mixin.Final private org.joml.Vector3f up;
	@Shadow @org.spongepowered.asm.mixin.Final private org.joml.Vector3f left;
	@Shadow private int matrixPropertiesDirty;
	@Shadow protected abstract void setPosition(double x, double y, double z);
	@Shadow protected abstract void setRotation(float yRot, float xRot);
	@Shadow private float xRot;
	@Shadow private float yRot;

	/** Behind a car the view is farther away. */
	@com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Ljava/lang/Math;max(FF)F"))
	private float jolly$distance(float distance) {
		return entity.getVehicle() instanceof dev.jolly.entity.Car ? 7 : distance;
	}

	/** Of whoever sleeps while somebody comes to the Christmas tree. */
	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void jolly$visit(float partialTicks, CallbackInfo ci) {
		var mc = net.minecraft.client.Minecraft.getInstance();
		if ((Object) this != mc.gameRenderer.mainCamera() || entity != mc.player) return;
		var view = dev.jolly.client.Visit.view(partialTicks);
		if (view == null) return;
		setPosition(view.eye().x, view.eye().y, view.eye().z);
		setRotation(view.yaw(), view.pitch());
		var turn = new org.joml.Quaternionf().rotationAxis(view.roll() * net.minecraft.util.Mth.DEG_TO_RAD, forwards.x(), forwards.y(), forwards.z());
		rotation.premul(turn);
		turn.transform(up);
		turn.transform(left);
		matrixPropertiesDirty |= 3;
	}

	@com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "calculateFov", at = @At("RETURN"))
	private float jolly$zoom(float fov, float partialTicks) {
		return dev.jolly.client.Visit.fov(fov);
	}

	@Inject(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setPosition(DDD)V", shift = At.Shift.AFTER))
	private void jolly$lean(float partialTicks, CallbackInfo ci) {
		var tilt = net.minecraft.client.Minecraft.getInstance().options.getCameraType().isFirstPerson() ? dev.jolly.client.render.CarTilt.of(entity, partialTicks) : null;
		if (tilt == null) return;
		var turn = tilt.turn();
		rotation.premul(turn);
		turn.transform(forwards);
		turn.transform(up);
		turn.transform(left);
		matrixPropertiesDirty |= 3;
	}
}
