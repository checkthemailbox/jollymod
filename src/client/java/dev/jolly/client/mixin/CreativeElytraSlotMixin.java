package dev.jolly.client.mixin;

import dev.jolly.feature.BackElytra;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Puts the elytra slot beside the armor in the creative inventory, where it would land on the hotbar. */
@Mixin(CreativeModeInventoryScreen.class)
public class CreativeElytraSlotMixin {
	private static final String WRAPPER = "Lnet/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen$SlotWrapper;<init>(Lnet/minecraft/world/inventory/Slot;III)V";

	@ModifyArg(method = "selectTab", at = @At(value = "INVOKE", target = WRAPPER), index = 2)
	private int jolly$x(Slot target, int index, int x, int y) {
		return index == BackElytra.SLOT ? 127 : x;
	}

	@ModifyArg(method = "selectTab", at = @At(value = "INVOKE", target = WRAPPER), index = 3)
	private int jolly$y(Slot target, int index, int x, int y) {
		return index == BackElytra.SLOT ? 20 : y;
	}
}
