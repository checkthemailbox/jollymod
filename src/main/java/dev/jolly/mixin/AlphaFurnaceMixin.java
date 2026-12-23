package dev.jolly.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.jolly.feature.Alpha;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Furnaces in the Alpha world make nothing that came later, like charcoal. */
@Mixin(AbstractFurnaceBlockEntity.class)
abstract class AlphaFurnaceMixin {
	@ModifyExpressionValue(method = "serverTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/crafting/AbstractCookingRecipe;assemble(Lnet/minecraft/world/item/crafting/SingleRecipeInput;)Lnet/minecraft/world/item/ItemStack;"))
	private static ItemStack jolly$known(ItemStack made, @Local(argsOnly = true) ServerLevel level) {
		return Alpha.in(level) && !Alpha.knows(made) ? ItemStack.EMPTY : made;
	}
}
