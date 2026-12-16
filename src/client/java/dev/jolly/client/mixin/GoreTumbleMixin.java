package dev.jolly.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.jolly.client.gore.Gibs;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tags gore pieces' render states and makes them spin and fall over. */
@Mixin(LivingEntityRenderer.class)
abstract class GoreTumbleMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
	private void jollymod$tagGib(LivingEntity entity, LivingEntityRenderState state, float partialTicks, CallbackInfo ci) {
		state.setData(Gibs.KEY, Gibs.view(entity, partialTicks));
	}

	@Inject(method = "setupRotations", at = @At("TAIL"))
	private void jollymod$tumble(LivingEntityRenderState state, PoseStack pose, float bodyRot, float scale, CallbackInfo ci) {
		Gibs.View v = state.getData(Gibs.KEY);
		if (v == null) return;
		pose.rotateDegrees(Axis.YP, v.spin());
		pose.rotateDegrees(Axis.ZP, v.roll());
	}
}
