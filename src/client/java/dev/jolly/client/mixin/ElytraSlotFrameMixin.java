package dev.jolly.client.mixin;

import dev.jolly.feature.BackElytra;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The inventory pictures have no box where the elytra slot is, so this draws one. */
@Mixin({InventoryScreen.class, CreativeModeInventoryScreen.class})
public abstract class ElytraSlotFrameMixin extends AbstractContainerScreen<AbstractContainerMenu> {
	private ElytraSlotFrameMixin(AbstractContainerMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
	}

	@Inject(method = "extractBackground", at = @At("TAIL"))
	private void jolly$frame(GuiGraphicsExtractor g, int mouseX, int mouseY, float a, CallbackInfo ci) {
		for (Slot slot : menu.slots) {
			if (!(slot.container instanceof BackElytra.Box)) continue;
			int x = leftPos + slot.x - 1, y = topPos + slot.y - 1;
			g.fill(x, y, x + 18, y + 18, 0xFFFFFFFF);
			g.fill(x, y, x + 17, y + 17, 0xFF373737);
			g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF8B8B8B);
		}
	}
}
