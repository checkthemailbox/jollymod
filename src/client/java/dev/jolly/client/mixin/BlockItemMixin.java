package dev.jolly.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.jolly.feature.Parry;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Turns a blocking sword across the body, with the angles of 1.7, around the point where the hand held things then. */
@Mixin(ItemInHandLayer.class)
abstract class BlockItemMixin {
	@Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/ArmedModel;translateToHand(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;)V", shift = At.Shift.AFTER))
	private void jolly$across(CallbackInfo ci, @Local(argsOnly = true) ArmedEntityRenderState state, @Local(argsOnly = true) ItemStack stack, @Local(argsOnly = true) HumanoidArm arm, @Local(argsOnly = true) PoseStack pose) {
		if (state.getArmPose(arm) != HumanoidModel.ArmPose.BLOCK || !Parry.sword(stack)) return;
		int side = arm == HumanoidArm.RIGHT ? 1 : -1;
		pose.translate(side * (0.05F - 0.0625F), 0.4375F, 0.0625F - 0.1F);
		pose.rotateDegrees(Axis.YP, side * -50);
		pose.rotateDegrees(Axis.XP, -10);
		pose.rotateDegrees(Axis.ZP, side * -60);
		pose.translate(side * 0.0625F, -0.4375F, -0.0625F);
	}
}
