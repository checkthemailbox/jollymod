package dev.jolly.mixin;

import dev.jolly.feature.Parry;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** When a sword is raised, and what it parries (see Parry). */
@Mixin(LivingEntity.class)
abstract class ParryMixin {
	@Inject(method = "startUsingItem", at = @At("HEAD"))
	private void jolly$raise(InteractionHand hand, CallbackInfo ci) {
		if ((Object) this instanceof ServerPlayer p && !p.isUsingItem()) Parry.raise(p, p.getItemInHand(hand));
	}

	@Inject(method = "applyItemBlocking", at = @At("HEAD"), cancellable = true)
	private void jolly$parry(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<Float> cir) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (damage <= 0 || !self.isUsingItem() || !Parry.sword(self.getUseItem())) return;
		if (source.is(DamageTypeTags.BYPASSES_SHIELD)) cir.setReturnValue(0F);
		else if (self instanceof ServerPlayer p && Parry.hit(p, source, damage)) cir.setReturnValue(damage);
	}
}
