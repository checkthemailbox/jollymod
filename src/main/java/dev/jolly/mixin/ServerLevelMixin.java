package dev.jolly.mixin;

import dev.jolly.feature.AntiXray;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Anti-xray: reveal disguised ores as soon as a neighbouring block opens up. */
@Mixin(ServerLevel.class)
public class ServerLevelMixin {
	@Inject(method = "sendBlockUpdated", at = @At("TAIL"))
	private void jolly$revealOres(BlockPos pos, BlockState old, BlockState current, int flags, CallbackInfo ci) {
		AntiXray.onBlockChanged((ServerLevel) (Object) this, pos, current);
	}
}
