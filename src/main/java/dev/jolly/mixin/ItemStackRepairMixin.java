package dev.jolly.mixin;

import dev.jolly.JollyRegistry;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The duck's graphics card repairs any damageable item in an anvil (25% per card, like other repair materials). */
@Mixin(ItemStack.class)
abstract class ItemStackRepairMixin {
	@Inject(method = "isValidRepairItem", at = @At("HEAD"), cancellable = true)
	private void jollymod$gpuRepairsAnything(ItemStack repairItem, CallbackInfoReturnable<Boolean> cir) {
		if (repairItem.is(JollyRegistry.GPU) && ((ItemStack) (Object) this).isDamageableItem()) cir.setReturnValue(true);
	}
}
