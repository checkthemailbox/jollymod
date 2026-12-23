package dev.jolly.client.mixin;

import net.minecraft.client.entity.ClientAvatarState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Where somebody is in their step, by which the view bobs. */
@Mixin(ClientAvatarState.class)
public interface StepAccessor {
	@Accessor("walkDist") float jolly$walkDist();
	@Accessor("walkDist") void jolly$walkDist(float value);

	@Accessor("walkDistO") float jolly$walkDistO();
	@Accessor("walkDistO") void jolly$walkDistO(float value);

	@Accessor("bob") float jolly$bob();
	@Accessor("bob") void jolly$bob(float value);

	@Accessor("bobO") float jolly$bobO();
	@Accessor("bobO") void jolly$bobO(float value);
}
