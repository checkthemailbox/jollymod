package dev.jolly.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.jolly.client.alpha.Glimpse;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** What is seen through Steve's hole has the light of its own world. */
@Mixin(GameRenderer.class)
abstract class LampMixin {
	@ModifyReturnValue(method = "lightmap", at = @At("RETURN"))
	private GpuTextureView jolly$lamp(GpuTextureView own) {
		return Glimpse.lamp(own);
	}
}
