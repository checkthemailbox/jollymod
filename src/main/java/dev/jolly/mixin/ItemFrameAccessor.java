package dev.jolly.mixin;

import net.minecraft.world.entity.decoration.ItemFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ItemFrame.class)
public interface ItemFrameAccessor {
	/** A fixed frame can't be turned, emptied or broken (except in creative), and stays up without the block behind it. */
	@Accessor("fixed")
	void jolly$setFixed(boolean fixed);
}
