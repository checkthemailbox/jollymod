package dev.jolly.mixin;

import dev.jolly.feature.AntiSnoop;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Anti-invsee: a menu that exposes another player's items never gets its contents synced. */
@Mixin(ServerPlayer.class)
public class ServerPlayerMixin {
	@Inject(method = "initMenu", at = @At("HEAD"), cancellable = true)
	private void jolly$blockSnoopMenu(AbstractContainerMenu menu, CallbackInfo ci) {
		ServerPlayer self = (ServerPlayer) (Object) this;
		String victim = AntiSnoop.snoopVictim(self, menu);
		if (victim != null) {
			ci.cancel(); // no listener/synchronizer: nothing is ever sent; the tick sweep closes the screen
			AntiSnoop.blockSnoop(self, victim);
		}
	}
}
