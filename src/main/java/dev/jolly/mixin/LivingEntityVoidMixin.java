package dev.jolly.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.jolly.feature.Alpha;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The void under the Overworld does not hurt players: they fall on, into the Alpha world. And there, totems and what newer gear does to them have no power. */
@Mixin(LivingEntity.class)
abstract class LivingEntityVoidMixin {
	@Inject(method = "onBelowWorld", at = @At("HEAD"), cancellable = true)
	private void jolly$alpha(CallbackInfo ci) {
		if ((Object) this instanceof ServerPlayer p && Alpha.above(p.level()) && p.level().getServer().getLevel(Alpha.LEVEL) != null) ci.cancel();
	}

	@Inject(method = "checkTotemDeathProtection", at = @At("HEAD"), cancellable = true)
	private void jolly$noTotem(CallbackInfoReturnable<Boolean> cir) {
		if (Alpha.in(((LivingEntity) (Object) this).level())) cir.setReturnValue(false);
	}

	@ModifyReturnValue(method = "getAttributeValue", at = @At("RETURN"))
	private double jolly$bare(double value, @Local(argsOnly = true) Holder<Attribute> attribute) {
		LivingEntity self = (LivingEntity) (Object) this;
		return Alpha.bare(self, attribute) ? self.getAttributeBaseValue(attribute) : value;
	}
}
