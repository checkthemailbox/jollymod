package dev.jolly.mixin;

import dev.jolly.feature.Alpha;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** There is no experience in the Alpha world. */
@Mixin(ExperienceOrb.class)
abstract class AlphaOrbMixin {
	@Inject(method = "awardWithDirection", at = @At("HEAD"), cancellable = true)
	private static void jolly$none(ServerLevel level, Vec3 pos, Vec3 way, int amount, CallbackInfo ci) {
		if (Alpha.in(level)) ci.cancel();
	}
}
