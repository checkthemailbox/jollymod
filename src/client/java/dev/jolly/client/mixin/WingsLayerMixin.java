package dev.jolly.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.jolly.client.render.JollyAvatarData;
import net.minecraft.client.renderer.entity.layers.WingsLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Draws the elytra from the extra slot, a little further back when there is a chestplate under it. */
@Mixin(WingsLayer.class)
public class WingsLayerMixin {
	private static final String SUBMIT = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/HumanoidRenderState;FF)V";

	@ModifyExpressionValue(method = SUBMIT, at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;chestEquipment:Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack jolly$elytra(ItemStack chest, @Local(argsOnly = true) HumanoidRenderState state) {
		return JollyAvatarData.elytra(state, chest);
	}

	@ModifyExpressionValue(method = SUBMIT, at = @At(value = "CONSTANT", args = "floatValue=0.125"))
	private float jolly$overChestplate(float back, @Local(argsOnly = true) HumanoidRenderState state) {
		return !state.chestEquipment.isEmpty() && JollyAvatarData.elytra(state, state.chestEquipment) != state.chestEquipment ? back + 0.0625F : back;
	}
}
