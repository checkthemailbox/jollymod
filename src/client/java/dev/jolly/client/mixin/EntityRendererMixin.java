package dev.jolly.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.jolly.client.Scenes;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Whoever is in an animation is drawn also when the place where the game has them is out of view. */
@Mixin(net.minecraft.client.renderer.entity.EntityRenderer.class)
abstract class EntityRendererMixin {
	@ModifyReturnValue(method = "shouldRender", at = @At("RETURN"))
	private boolean jolly$scene(boolean seen, Entity entity) {
		return seen || Scenes.covers(entity);
	}
}
