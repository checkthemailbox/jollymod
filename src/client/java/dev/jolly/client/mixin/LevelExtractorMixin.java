package dev.jolly.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.jolly.client.phone.JabbaCam;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The game hides you when the camera is somebody else; through a Jabba's goggles you see yourself. */
@Mixin(LevelExtractor.class)
public class LevelExtractorMixin {
	@ModifyExpressionValue(method = "extractVisibleEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;entity()Lnet/minecraft/world/entity/Entity;", ordinal = 3))
	private Entity jolly$showSelf(Entity camera) {
		return JabbaCam.live() ? Minecraft.getInstance().player : camera;
	}
}
