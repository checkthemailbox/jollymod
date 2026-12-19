package dev.jolly.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.jolly.feature.JabbaCam;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Looking through a Jabba's goggles: the land around him is sent. */
@Mixin(ChunkMap.class)
public class ChunkMapMixin {
	@ModifyExpressionValue(method = "updateChunkTracking", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;chunkPosition()Lnet/minecraft/world/level/ChunkPos;"))
	private ChunkPos jolly$jabbaCam(ChunkPos own, @Local(argsOnly = true) ServerPlayer player) {
		var jabba = JabbaCam.of(player);
		return jabba == null ? own : jabba.chunkPosition();
	}
}
