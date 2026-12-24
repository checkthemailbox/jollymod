package dev.jolly.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.level.block.state.BlockBehaviour;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** What the Alpha world does with bedrock and with things that came later. */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockStateBaseMixin {
	@ModifyReturnValue(method = "getDestroyProgress", at = @At("RETURN"))
	private float jolly$bedrock(float progress, @Local(argsOnly = true) Player player, @Local(argsOnly = true) BlockPos pos) {
		return progress == 0 ? dev.jolly.feature.Alpha.dig((BlockState) (Object) this, player, pos) : progress;
	}

	/** To a block of the Alpha world, whatever came later is an empty hand. */
	@Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
	private void jolly$unknown(ItemStack stack, Level level, Player player, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
		if (dev.jolly.feature.Alpha.in(level) && !dev.jolly.feature.Alpha.knows(stack)) cir.setReturnValue(InteractionResult.TRY_WITH_EMPTY_HAND);
	}
}
