package dev.jolly.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.jolly.feature.Alpha;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.food.FoodProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** In the Alpha world food heals, instead of filling the stomach. */
@Mixin(FoodProperties.class)
abstract class FoodPropertiesMixin {
	@WrapOperation(method = "onConsume", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/food/FoodData;eat(Lnet/minecraft/world/food/FoodProperties;)V"))
	private void jolly$alpha(FoodData data, FoodProperties food, Operation<Void> eat, @Local(argsOnly = true) LivingEntity user) {
		if (Alpha.in(user.level())) user.heal(food.nutrition());
		else eat.call(data, food);
	}
}
