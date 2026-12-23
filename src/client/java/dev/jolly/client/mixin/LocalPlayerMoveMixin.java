package dev.jolly.client.mixin;

import dev.jolly.client.alpha.Glimpse;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Just through Steve's hole the land is not there yet, only the copy of it: that has to stop the player at walls. */
@Mixin(LocalPlayer.class)
abstract class LocalPlayerMoveMixin {
	@ModifyVariable(method = "move", at = @At("HEAD"), argsOnly = true)
	private Vec3 jolly$walls(Vec3 step) {
		return Glimpse.walls((LocalPlayer) (Object) this, step);
	}
}
