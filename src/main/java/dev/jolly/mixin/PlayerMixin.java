package dev.jolly.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.jolly.feature.Alpha;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** In the Alpha world every hit has full strength, however fast they come, but none is critical and none sweeps; nobody can sprint; and tools are only as good as they were. */
@Mixin(Player.class)
abstract class PlayerMixin {
	@ModifyReturnValue(method = "getCurrentItemAttackStrengthDelay", at = @At("RETURN"))
	private float jolly$noCooldown(float delay) {
		return Alpha.in(((Player) (Object) this).level()) ? 0.01F : delay;
	}

	@ModifyReturnValue(method = "hasEnoughFoodToDoExhaustiveManoeuvres", at = @At("RETURN"))
	private boolean jolly$noSprint(boolean can) {
		Player self = (Player) (Object) this;
		return can && (!Alpha.in(self.level()) || self.getAbilities().mayfly);
	}

	@ModifyReturnValue(method = {"canCriticalAttack", "isSweepAttack"}, at = @At("RETURN"))
	private boolean jolly$plainHit(boolean can) {
		return can && !Alpha.in(((Player) (Object) this).level());
	}

	@ModifyExpressionValue(method = {"getDestroySpeed", "hasCorrectToolForDrops"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;getSelectedItem()Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack jolly$tool(ItemStack tool) {
		return Alpha.in(((Player) (Object) this).level()) && !Alpha.knows(tool) ? ItemStack.EMPTY : tool;
	}

	@ModifyExpressionValue(method = "getDestroySpeed", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/attributes/AttributeInstance;getValue()D"))
	private double jolly$underWater(double speed) {
		Player self = (Player) (Object) this;
		return Alpha.in(self.level()) ? self.getAttributeBaseValue(Attributes.SUBMERGED_MINING_SPEED) : speed;
	}
}
