package dev.jolly.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.jolly.client.alpha.AlphaLook;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.resources.model.ModelManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The blocks of the Alpha world look old. */
@Mixin(ModelManager.class)
abstract class ModelManagerMixin {
	@ModifyReturnValue(method = "getBlockStateModelSet", at = @At("RETURN"))
	private BlockStateModelSet jolly$alpha(BlockStateModelSet models) {
		return AlphaLook.blocks(models);
	}

	@Inject(method = "apply", at = @At("TAIL"))
	private void jolly$loaded(CallbackInfo ci) {
		AlphaLook.reload();
	}
}
