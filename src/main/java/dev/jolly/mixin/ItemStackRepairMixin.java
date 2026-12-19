package dev.jolly.mixin;

import dev.jolly.JollyRegistry;
import dev.jolly.entity.Jabba;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The duck's graphics card repairs any damageable item in an anvil (25% per card, like other repair materials). */
@Mixin(ItemStack.class)
abstract class ItemStackRepairMixin {
	@Inject(method = "isValidRepairItem", at = @At("HEAD"), cancellable = true)
	private void jollymod$gpuRepairsAnything(ItemStack repairItem, CallbackInfoReturnable<Boolean> cir) {
		if (repairItem.is(JollyRegistry.GPU) && ((ItemStack) (Object) this).isDamageableItem()) cir.setReturnValue(true);
	}

	/** What a Jabba wears and works with lasts 1.6 times as long. */
	@ModifyVariable(method = "hurtAndBreak(ILnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;)V", at = @At("HEAD"), argsOnly = true)
	private int jollymod$jabbaGearLasts(int amount, int same, LivingEntity owner, EquipmentSlot slot) {
		if (!(owner instanceof Jabba)) return amount;
		int wear = 0;
		for (int i = 0; i < amount; i++) if (owner.getRandom().nextFloat() < 1 / 1.6F) wear++;
		return wear;
	}
}
