package dev.jolly.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.jolly.feature.Alpha;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Animals can't be fed and bred in the Alpha world. */
@Mixin(Animal.class)
abstract class AlphaAnimalMixin {
	@ModifyExpressionValue(method = "mobInteract", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/animal/Animal;isFood(Lnet/minecraft/world/item/ItemStack;)Z"))
	private boolean jolly$hungry(boolean food) {
		return food && !Alpha.in(((Animal) (Object) this).level());
	}
}
