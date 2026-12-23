package dev.jolly.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.jolly.feature.Alpha;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Bows shoot with the click in the Alpha world. */
@Mixin(BowItem.class)
abstract class BowItemMixin {
	@WrapOperation(method = "use", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;startUsingItem(Lnet/minecraft/world/InteractionHand;)V"))
	private void jolly$atOnce(Player player, InteractionHand hand, Operation<Void> draw) {
		if (!Alpha.in(player.level())) {
			draw.call(player, hand);
			return;
		}
		ItemStack bow = player.getItemInHand(hand);
		bow.releaseUsing(player.level(), player, bow.getUseDuration(player) - 17);
	}
}
