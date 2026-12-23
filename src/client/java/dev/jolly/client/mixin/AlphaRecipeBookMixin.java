package dev.jolly.client.mixin;

import dev.jolly.feature.Alpha;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** No recipe book in the Alpha world: people had to know. */
@Mixin(AbstractRecipeBookScreen.class)
abstract class AlphaRecipeBookMixin {
	@Shadow @Final private RecipeBookComponent<?> recipeBookComponent;

	@Shadow
	private void initButton() {
		throw new AssertionError();
	}

	@Redirect(method = "init", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/AbstractRecipeBookScreen;initButton()V"))
	private void jolly$noBook(AbstractRecipeBookScreen<?> screen) {
		if (!Alpha.in(Minecraft.getInstance().level)) initButton();
	}

	@Redirect(method = "init", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/recipebook/RecipeBookComponent;init(IILnet/minecraft/client/Minecraft;Z)V"))
	private void jolly$closed(RecipeBookComponent<?> book, int width, int height, Minecraft mc, boolean narrow) {
		book.init(width, height, mc, narrow);
		if (Alpha.in(mc.level) && book.isVisible()) book.toggleVisibility();
	}
}
