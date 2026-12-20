package dev.jolly.client.mixin;

import dev.jolly.client.world.Stride;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Glides the view up after a step. */
@Mixin(Camera.class)
abstract class CameraMixin {
	@Shadow private Entity entity;
	@Shadow private net.minecraft.world.phys.Vec3 position;
	@Shadow protected abstract void setPosition(double x, double y, double z);

	@Inject(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setPosition(DDD)V", shift = At.Shift.AFTER))
	private void jolly$glide(float partialTicks, CallbackInfo ci) {
		double lag = Stride.lag(entity, partialTicks);
		if (lag != 0) setPosition(position.x, position.y + lag, position.z);
	}
}
