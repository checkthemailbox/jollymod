package dev.jolly.client.mixin;

import dev.jolly.feature.Parry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** As in 1.7, a blocking sword keeps hitting the block you look at while you hold attack. It is only for show: nothing breaks. */
@Mixin(Minecraft.class)
abstract class BlockHitMixin {
	@Shadow public LocalPlayer player;
	@Shadow public ClientLevel level;
	@Shadow public HitResult hitResult;

	@Inject(method = "continueAttack", at = @At("HEAD"))
	private void jolly$hitWhileBlocking(boolean down, CallbackInfo ci) {
		if (!down || !player.isUsingItem() || player.getUsedItemHand() != InteractionHand.MAIN_HAND || !Parry.sword(player.getUseItem())) return;
		if (!(hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
		level.addBreakingBlockEffects(hit.getBlockPos(), hit.getDirection(), player.tickCount % 4 == 0);
		// only a new swing is sent, for the others to see
		if (player.swing(InteractionHand.MAIN_HAND, player.getUseItem().getAttackAnimation(), false)) player.connection.send(ServerboundPunchPacket.INSTANCE);
	}
}
