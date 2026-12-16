package dev.jolly.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.jolly.feature.AntiXray;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Anti-xray: chunk packets carry disguised copies of sections with enclosed ores. The copy is made while sizing
 * the buffer and reused while writing it, so both always agree on the byte count.
 */
@Mixin(ClientboundLevelChunkPacketData.class)
public class ChunkPacketDataMixin {
	private static final ThreadLocal<Map<LevelChunkSection, LevelChunkSection>> JOLLY_DISGUISED = ThreadLocal.withInitial(IdentityHashMap::new);

	@WrapOperation(method = "calculateChunkSize", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;getSerializedSize()I"))
	private static int jolly$size(LevelChunkSection section, Operation<Integer> original, @Local(argsOnly = true) LevelChunk chunk) {
		LevelChunkSection disguised = AntiXray.obfuscate(chunk, section);
		if (disguised == null) return original.call(section);
		JOLLY_DISGUISED.get().put(section, disguised);
		return original.call(disguised);
	}

	@WrapOperation(method = "extractChunkData", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;write(Lnet/minecraft/network/FriendlyByteBuf;)V"))
	private static void jolly$write(LevelChunkSection section, FriendlyByteBuf buf, Operation<Void> original) {
		LevelChunkSection disguised = JOLLY_DISGUISED.get().remove(section);
		original.call(disguised != null ? disguised : section, buf);
	}
}
