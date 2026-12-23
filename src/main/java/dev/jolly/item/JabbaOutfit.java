package dev.jolly.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.function.Consumer;

/** Something a tamed Jabba wears for fun (Jabba.outfit): a hat, or sunglasses. */
public class JabbaOutfit extends Item {
	public JabbaOutfit(Properties properties) {
		super(properties);
	}

	@Override
	@SuppressWarnings("deprecation")
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
		out.accept(Component.translatable("jollymod.outfit.how").withStyle(ChatFormatting.DARK_GRAY));
	}
}
