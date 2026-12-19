package dev.jolly.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.jolly.client.render.JollyAvatarData;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** No cape over the elytra from the extra slot. */
@Mixin(CapeLayer.class)
public class CapeLayerMixin {
	@ModifyExpressionValue(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V",
		at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;chestEquipment:Lnet/minecraft/world/item/ItemStack;", ordinal = 0))
	private ItemStack jolly$elytra(ItemStack chest, @Local(argsOnly = true) AvatarRenderState state) {
		return JollyAvatarData.elytra(state, chest);
	}
}
