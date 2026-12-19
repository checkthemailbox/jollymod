package dev.jolly.mixin;

import dev.jolly.feature.BackElytra;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adds the elytra slot above the off hand. */
@Mixin(InventoryMenu.class)
public abstract class InventoryMenuMixin extends AbstractContainerMenu {
	private InventoryMenuMixin(MenuType<?> type, int id) {
		super(type, id);
	}

	@Inject(method = "<init>", at = @At("TAIL"))
	private void jolly$addSlot(Inventory inventory, boolean active, Player owner, CallbackInfo ci) {
		addSlot(BackElytra.slot(owner));
	}

	@Inject(method = "quickMoveStack", at = @At("HEAD"), cancellable = true)
	private void jolly$quickMove(Player player, int index, CallbackInfoReturnable<ItemStack> cir) {
		if (index < 9 || index >= BackElytra.SLOT) return;
		Slot from = slots.get(index), to = slots.get(BackElytra.SLOT);
		if (!from.getItem().has(DataComponents.GLIDER) || to.hasItem()) return;
		to.setByPlayer(from.remove(1), ItemStack.EMPTY);
		cir.setReturnValue(ItemStack.EMPTY);
	}
}
