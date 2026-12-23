package dev.jolly.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jolly.client.render.CarTilt;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whoever sits in a car leans and rolls over with it. */
@Mixin(LivingEntityRenderer.class)
public class RiderLeanMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
	private void jolly$remember(LivingEntity entity, LivingEntityRenderState state, float partialTicks, CallbackInfo ci) {
		CarTilt.remember(entity, state, partialTicks);
		dev.jolly.client.Scenes.extract(entity, state, partialTicks);
	}

	@Inject(method = "setupRotations", at = @At("HEAD"))
	private void jolly$lean(LivingEntityRenderState state, PoseStack pose, float bodyRot, float scale, CallbackInfo ci) {
		if (state.getData(dev.jolly.client.render.Figure.KEY) != null) dev.jolly.client.render.Figure.turn(state, pose);
		else CarTilt.lean(state, pose);
	}
}
