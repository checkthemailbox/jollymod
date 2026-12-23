package dev.jolly.client.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** How long the hand has rested since the last hit and the last change of what it holds: it sinks at both. */
@Mixin(LivingEntity.class)
public interface HandAccessor {
	@Accessor("attackStrengthTicker") int jolly$attackStrength();
	@Accessor("attackStrengthTicker") void jolly$attackStrength(int ticks);

	@Accessor("itemSwapTicker") int jolly$itemSwap();
	@Accessor("itemSwapTicker") void jolly$itemSwap(int ticks);
}
