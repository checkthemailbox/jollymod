package dev.jolly.mixin;

import dev.jolly.feature.Alpha;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No hunger in the Alpha world, and no wounds that close by themselves. */
@Mixin(FoodData.class)
abstract class FoodDataMixin {
	@Shadow private float exhaustionLevel;

	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void jolly$alpha(ServerPlayer player, CallbackInfo ci) {
		if (!Alpha.in(player.level())) return;
		exhaustionLevel = 0;
		ci.cancel();
	}
}
