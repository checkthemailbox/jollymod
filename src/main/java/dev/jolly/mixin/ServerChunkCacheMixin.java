package dev.jolly.mixin;

import dev.jolly.feature.Guide;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whoever looks through Steve's hole sees what changes there. */
@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin {
	@Shadow @Final private ServerLevel level;

	@Inject(method = "blockChanged", at = @At("HEAD"))
	private void jolly$block(BlockPos pos, CallbackInfo ci) {
		Guide.changed(level, SectionPos.of(pos), true);
	}

	@Inject(method = "onLightUpdate", at = @At("HEAD"))
	private void jolly$light(LightLayer layer, SectionPos pos, CallbackInfo ci) {
		Guide.changed(level, pos, false);
	}
}
