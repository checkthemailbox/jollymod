package dev.jolly.client.mixin;

import dev.jolly.client.alpha.AlphaLook;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Creatures, armour and cracks look old in the Alpha world. */
@Mixin(TextureManager.class)
abstract class TextureManagerMixin {
	@ModifyVariable(method = "getTexture", at = @At("HEAD"), argsOnly = true)
	private Identifier jolly$alpha(Identifier texture) {
		return AlphaLook.texture(texture);
	}
}
