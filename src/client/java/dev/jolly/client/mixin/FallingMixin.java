package dev.jolly.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.jolly.client.alpha.AlphaFall;
import dev.jolly.client.alpha.Glimpse;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Somebody who falls into the Alpha world does not hang in the air until its land arrives. */
@Mixin(LivingEntity.class)
abstract class FallingMixin {
	@ModifyExpressionValue(method = "travelInAir", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;hasChunkAt(Lnet/minecraft/core/BlockPos;)Z"))
	private boolean jolly$fall(boolean there) {
		return there || (Object) this instanceof LocalPlayer p && (AlphaFall.falls() || Glimpse.waits(p));
	}

	@Inject(method = "travelInAir", at = @At("TAIL"))
	private void jolly$glide(CallbackInfo ci) {
		if (!((Object) this instanceof LocalPlayer p) || !AlphaFall.falls()) return;
		Vec3 v = p.getDeltaMovement();
		double fastest = AlphaFall.fastest(p);
		if (v.y < -fastest) p.setDeltaMovement(v.x, -fastest, v.z);
	}

	/** And somebody who comes home does not sink into the ground there before it arrives. */
	@ModifyExpressionValue(method = "travelInAir", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getEffectiveGravity()D"))
	private double jolly$stand(double gravity) {
		return (Object) this instanceof LocalPlayer p && Glimpse.waits(p) ? 0 : gravity;
	}
}
