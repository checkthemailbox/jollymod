package dev.jolly.mixin;

import dev.jolly.feature.Alpha;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Things that came after Alpha do nothing in the Alpha world, and neither does what axes and shovels learned later: stripping logs, making paths. */
@Mixin(ItemStack.class)
abstract class AlphaItemMixin {
	@Inject(method = "use", at = @At("HEAD"), cancellable = true)
	private void jolly$use(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
		if (Alpha.in(level) && !Alpha.knows((ItemStack) (Object) this)) cir.setReturnValue(InteractionResult.PASS);
	}

	@Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
	private void jolly$useOn(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
		ItemStack self = (ItemStack) (Object) this;
		if (Alpha.in(context.getLevel()) && (!Alpha.knows(self) || Alpha.onlyDigs(self))) cir.setReturnValue(InteractionResult.PASS);
	}

	@Inject(method = "interactLivingEntity", at = @At("HEAD"), cancellable = true)
	private void jolly$useOnSomebody(Player player, LivingEntity target, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
		if (Alpha.in(player.level()) && !Alpha.knows((ItemStack) (Object) this)) cir.setReturnValue(InteractionResult.PASS);
	}
}
