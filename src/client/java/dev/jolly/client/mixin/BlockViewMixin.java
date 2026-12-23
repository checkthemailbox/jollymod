package dev.jolly.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.jolly.feature.Parry;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** In your own view a blocking sword swings, too: turned like any swing, but not moved, as in 1.7. A shield is pushed forwards. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class BlockViewMixin {
	@Shadow
	private void applyItemArmAttackTransform(PoseStack pose, HumanoidArm arm, float attack) {}

	/** The game only asks for the item where it is about to turn a blocking one that is no shield. */
	@Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getItem()Lnet/minecraft/world/item/Item;"))
	private void jolly$swing(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose, @Local(argsOnly = true) ItemStack stack, @Local HumanoidArm arm, @Local(argsOnly = true, ordinal = 2) float attack) {
		if (Parry.sword(stack)) applyItemArmAttackTransform(pose, arm, attack);
		else if (attack > 0) pose.translate(0, 0.1F * Mth.sin(attack * Mth.PI), -0.7F * Mth.sin(Mth.sqrt(attack) * Mth.PI)); // a bash
	}
}
