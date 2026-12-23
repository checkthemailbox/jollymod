package dev.jolly.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.jolly.feature.Parry;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The arm of who blocks with a sword points straight ahead, as in 1.7; with a shield it stays as it is today. */
@Mixin(HumanoidModel.class)
abstract class BlockArmMixin {
	@WrapOperation(method = {"poseRightArm", "poseLeftArm"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/HumanoidModel;poseBlockingArm(Lnet/minecraft/client/model/geom/ModelPart;Z)V"))
	private void jolly$old(HumanoidModel<?> model, ModelPart arm, boolean right, Operation<Void> pose, @Local(argsOnly = true) HumanoidRenderState state) {
		if (!Parry.sword(state.getUseItemStackForArm(right ? HumanoidArm.RIGHT : HumanoidArm.LEFT))) {
			pose.call(model, arm, right);
			return;
		}
		arm.xRot = arm.xRot * 0.5F - 0.9424779F;
		arm.yRot = 0;
	}
}
