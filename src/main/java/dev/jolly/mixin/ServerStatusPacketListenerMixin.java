package dev.jolly.mixin;

import dev.jolly.feature.AntiSnoop;
import net.minecraft.network.protocol.status.ServerStatus;
import net.minecraft.server.network.ServerStatusPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Anti-vanish: the multiplayer server list always shows the real player count and names. */
@Mixin(ServerStatusPacketListenerImpl.class)
public class ServerStatusPacketListenerMixin {
	@ModifyArg(method = "handleStatusRequest", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/status/ClientboundStatusResponsePacket;<init>(Lnet/minecraft/network/protocol/status/ServerStatus;)V"))
	private ServerStatus jolly$trueStatus(ServerStatus status) {
		return AntiSnoop.fixStatus(status);
	}
}
