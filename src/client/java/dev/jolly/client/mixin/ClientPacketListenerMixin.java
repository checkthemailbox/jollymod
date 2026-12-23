package dev.jolly.client.mixin;

import dev.jolly.client.alpha.AlphaFall;
import dev.jolly.client.alpha.Glimpse;
import dev.jolly.feature.Alpha;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.client.player.LocalPlayer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No loading screen on the way into the Alpha world and out of it: the player goes on moving at once. */
@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
	@Shadow private @Nullable LevelLoadTracker levelLoadTracker;

	@Shadow
	private void notifyPlayerLoaded() {
		throw new AssertionError();
	}

	@Inject(method = "startWaitingForNewLevel", at = @At("HEAD"), cancellable = true)
	private void jolly$seamless(LocalPlayer player, ClientLevel level, LevelLoadingScreen.Reason reason, CallbackInfo ci) {
		LocalPlayer before = Minecraft.getInstance().player; // still the one in the old world
		if (before == null || !before.isAlive()) return;
		if (Alpha.in(level) && Alpha.above(before.level()) && before.getY() < before.level().getMinY()) AlphaFall.arrive();
		else if (!Alpha.in(before.level()) || !Glimpse.arrive(level, before)) return; // through Steve's hole
		levelLoadTracker = null;
		notifyPlayerLoaded();
		ci.cancel();
	}

	@Inject(method = "handleMovePlayer", at = @At("TAIL"))
	private void jolly$onward(CallbackInfo ci) {
		Glimpse.placed(Minecraft.getInstance().player);
	}
}
