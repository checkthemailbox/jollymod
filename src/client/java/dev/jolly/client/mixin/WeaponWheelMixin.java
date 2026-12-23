package dev.jolly.client.mixin;

import dev.jolly.client.WeaponWheel;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While the weapon wheel is open the mouse picks a gun instead of turning you. */
@Mixin(MouseHandler.class)
public class WeaponWheelMixin {
	@Shadow
	private double accumulatedDX, accumulatedDY;

	@Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
	private void jolly$pick(double time, CallbackInfo ci) {
		if (!WeaponWheel.open()) return;
		WeaponWheel.move(accumulatedDX, accumulatedDY);
		ci.cancel();
	}
}
