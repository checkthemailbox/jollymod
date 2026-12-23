package dev.jolly.client.mixin;

import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ShieldItem;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Attack while a shield is up: a bash, or a throw while sneaking (see Shields). The game itself ignores the click. */
@Mixin(Minecraft.class)
abstract class ShieldAttackMixin {
	@Shadow public LocalPlayer player;
	@Shadow @Final public Options options;

	@Inject(method = "handleKeybinds", at = @At("HEAD"))
	private void jolly$shield(CallbackInfo ci) {
		if (!player.isUsingItem() || !(player.getUseItem().getItem() instanceof ShieldItem) || !options.keyAttack.consumeClick()) return;
		if (ClientPlayNetworking.canSend(Net.ShieldC2S.TYPE)) ClientPlayNetworking.send(new Net.ShieldC2S(player.isShiftKeyDown()));
	}
}
