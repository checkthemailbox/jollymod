package dev.jolly.client.mixin;

import dev.jolly.client.world.Stride;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Glides the view up after a step, and leans it with the car you sit in. */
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

	@Inject(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setPosition(DDD)V", shift = At.Shift.AFTER))
	private void jolly$glide(float partialTicks, CallbackInfo ci) {
		double lag = Stride.lag(entity, partialTicks);
		if (lag != 0) setPosition(position.x, position.y + lag, position.z);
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
