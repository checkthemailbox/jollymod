package dev.jolly.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jolly.client.render.GunPose;
import dev.jolly.client.render.JollyAvatarData;
import dev.jolly.client.render.MotoristRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A gun is drawn where both hands hold it (see GunPose), not in the right hand like other items. */
@Mixin(ItemInHandLayer.class)
public class ItemInHandLayerMixin {
	@Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
	private void jolly$gun(ArmedEntityRenderState state, ItemStackRenderState item, ItemStack stack, HumanoidArm arm, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
		JollyAvatarData data = state.getData(JollyAvatarData.KEY);
		GunPose gun = data != null ? data.gun : state instanceof MotoristRenderer.State m ? m.gun : null;
		if (arm == HumanoidArm.RIGHT && gun != null && gun.submit(pose, collector, light)) ci.cancel();
	}
}
