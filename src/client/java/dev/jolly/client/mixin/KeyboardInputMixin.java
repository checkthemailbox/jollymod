package dev.jolly.client.mixin;

import dev.jolly.client.Scenes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** In an animation the keys do nothing; on the way to one you walk by yourself (see Scenes). */
@Mixin(KeyboardInput.class)
abstract class KeyboardInputMixin extends ClientInput {
	@Inject(method = "tick", at = @At("TAIL"))
	private void jolly$scene(CallbackInfo ci) {
		if (!Scenes.locked()) return;
		keyPresses = Input.EMPTY;
		moveVector = Scenes.steer(Minecraft.getInstance().player);
	}
}
