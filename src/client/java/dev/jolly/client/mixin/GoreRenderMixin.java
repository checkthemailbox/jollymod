package dev.jolly.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.jolly.client.gore.Gibs;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Draws a gore piece with only its own model parts (head, body without head, top or bottom half). */
@Mixin(ModelFeatureRenderer.class)
abstract class GoreRenderMixin {
	@WrapOperation(method = "prepareModel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/Model;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
	private void jollymod$gorePieces(Model<?> model, PoseStack pose, VertexConsumer buffer, int light, int overlay, int color, Operation<Void> original,
									 @Local(argsOnly = true) ModelFeatureRenderer.Submit<?> submit) {
		Gibs.View view = submit.state() instanceof FabricRenderState s ? s.getData(Gibs.KEY) : null;
		if (view == null) {
			original.call(model, pose, buffer, light, overlay, color);
			return;
		}
		var hidden = Gibs.hide(model.root(), view.piece());
		try {
			original.call(model, pose, buffer, light, overlay, color);
		} finally {
			Gibs.restore(hidden);
		}
	}
}
