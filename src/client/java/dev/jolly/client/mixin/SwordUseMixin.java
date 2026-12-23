package dev.jolly.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.jolly.feature.Parry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** What is in the second hand comes first, a shield or a torch; the sword blocks if that does nothing. */
@Mixin(Minecraft.class)
abstract class SwordUseMixin {
	@WrapOperation(method = "startUseItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;useItem(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"))
	private InteractionResult jolly$swordLast(MultiPlayerGameMode mode, Player player, InteractionHand hand, Operation<InteractionResult> use) {
		boolean both = Parry.sword(player.getMainHandItem()) && !player.getOffhandItem().isEmpty();
		if (both && hand == InteractionHand.MAIN_HAND) return InteractionResult.PASS;
		InteractionResult result = use.call(mode, player, hand);
		return both && !result.consumesAction() ? use.call(mode, player, InteractionHand.MAIN_HAND) : result;
	}
}
