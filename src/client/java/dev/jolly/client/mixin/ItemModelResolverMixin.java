package dev.jolly.client.mixin;

import dev.jolly.client.alpha.AlphaLook;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Items look old in the Alpha world. */
@Mixin(ItemModelResolver.class)
abstract class ItemModelResolverMixin {
	@ModifyVariable(method = "appendItemLayers", at = @At("STORE"))
	private Identifier jolly$alpha(Identifier model) {
		return model == null ? null : AlphaLook.item(model);
	}
}
