package dev.jolly.mixin;

import dev.jolly.feature.AntiSnoop;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Anti-vanish: tab-list removals for players who are still online never leave the server. */
@Mixin(ServerCommonPacketListenerImpl.class)
public class ServerCommonPacketListenerMixin {
	@Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V", at = @At("HEAD"), cancellable = true)
	private void jolly$dropVanish(Packet<?> packet, @Nullable ChannelFutureListener listener, CallbackInfo ci) {
		if (AntiSnoop.filterOutgoing(packet) == null) ci.cancel();
	}

	@ModifyVariable(method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V", at = @At("HEAD"), argsOnly = true)
	private Packet<?> jolly$filterVanish(Packet<?> packet) {
		Packet<?> filtered = AntiSnoop.filterOutgoing(packet);
		return filtered == null ? packet : filtered;
	}
}
