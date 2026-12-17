package dev.jolly.mixin;

import dev.jolly.feature.AntiXray;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Anti-xray: each section remembers its disguised copy; any block change in it throws that away. */
@Mixin(LevelChunkSection.class)
public class LevelChunkSectionMixin implements AntiXray.SectionCache {
	@Unique private @Nullable Object jolly$disguise;

	@Override
	public @Nullable Object jolly$disguise() {
		return jolly$disguise;
	}

	@Override
	public void jolly$setDisguise(@Nullable Object value) {
		jolly$disguise = value;
	}

	@Inject(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("HEAD"))
	private void jolly$forgetDisguise(int x, int y, int z, BlockState state, boolean checkThreading, CallbackInfoReturnable<BlockState> cir) {
		jolly$disguise = null;
	}
}
