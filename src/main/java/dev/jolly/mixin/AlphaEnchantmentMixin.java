package dev.jolly.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import dev.jolly.feature.Alpha;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Enchantments sleep in the Alpha world. Their end (stopLocationBasedEffects) still counts, or what they did to somebody would stay. */
@Mixin(EnchantmentHelper.class)
abstract class AlphaEnchantmentMixin {
	@WrapWithCondition(method = {"processDurabilityChange", "processAmmoUse", "processBlockExperience", "modifyDamage", "modifyFallBasedDamage", "modifyArmorEffectiveness", "modifyKnockback",
		"processProjectileCount", "processProjectileSpread", "getPiercingCount", "getFishingLuckBonus", "getFishingTimeReduction"},
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;runIterationOnItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/enchantment/EnchantmentHelper$EnchantmentVisitor;)V"))
	private static boolean jolly$item(ItemStack stack, EnchantmentHelper.EnchantmentVisitor visitor, @Local(argsOnly = true) ServerLevel level) {
		return !Alpha.in(level);
	}

	@WrapWithCondition(method = {"doPostPiercingAttackEffects", "doPostAttackEffectsWithItemSourceOnBreak", "onHitBlock", "runLocationChangedEffects(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;)V"},
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;runIterationOnItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/enchantment/EnchantmentHelper$EnchantmentInSlotVisitor;)V"), require = 1)
	private static boolean jolly$held(ItemStack stack, EquipmentSlot slot, LivingEntity owner, EnchantmentHelper.EnchantmentInSlotVisitor visitor) {
		return !Alpha.in(owner.level());
	}

	@WrapWithCondition(method = {"processMobExperience", "isImmuneToDamage", "getDamageProtection", "doPostAttackEffectsWithItemSourceOnBreak", "runLocationChangedEffects(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V", "tickEffects", "processEquipmentDropChance"},
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;runIterationOnEquipment(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/enchantment/EnchantmentHelper$EnchantmentInSlotVisitor;)V"))
	private static boolean jolly$worn(LivingEntity owner, EnchantmentHelper.EnchantmentInSlotVisitor visitor) {
		return !Alpha.in(owner.level());
	}

	@ModifyReturnValue(method = "getEnchantmentLevel", at = @At("RETURN"))
	private static int jolly$level(int level, @Local(argsOnly = true) Holder<Enchantment> enchantment, @Local(argsOnly = true) LivingEntity owner) {
		return Alpha.in(owner.level()) ? 0 : level;
	}
}
