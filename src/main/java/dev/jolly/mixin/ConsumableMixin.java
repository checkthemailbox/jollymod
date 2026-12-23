package dev.jolly.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.jolly.feature.Alpha;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Food goes down in one click in the Alpha world, hungry or not. */
@Mixin(Consumable.class)
abstract class ConsumableMixin {
	@ModifyExpressionValue(method = "startConsuming", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/component/Consumable;consumeTicks()I"))
	private int jolly$atOnce(int ticks, @Local(argsOnly = true) LivingEntity user, @Local(argsOnly = true) ItemStack stack) {
		return stack.has(DataComponents.FOOD) && Alpha.in(user.level()) ? 0 : ticks;
	}

	@ModifyReturnValue(method = "canConsume", at = @At("RETURN"))
	private boolean jolly$always(boolean can, @Local(argsOnly = true) LivingEntity user) {
		return can || Alpha.in(user.level());
	}
}
