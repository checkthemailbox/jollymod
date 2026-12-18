package dev.jolly.mixin;

import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerPlayerConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Set;

@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public interface TrackedEntityAccessor {
	@Accessor("seenBy")
	Set<ServerPlayerConnection> jolly$seenBy();

	@Accessor("serverEntity")
	ServerEntity jolly$serverEntity();

	@Invoker("getEffectiveRange")
	int jolly$getEffectiveRange();

	@Invoker("updatePlayer")
	void jolly$updatePlayer(ServerPlayer player);
}
