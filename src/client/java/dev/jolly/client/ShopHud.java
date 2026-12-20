package dev.jolly.client;

import dev.jolly.feature.Shop;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Looking at a good on a gas station shelf: its price tag under the crosshair, and whether you can pay for it
 * (green: left-click to buy; red: how many emeralds you're short).
 */
public final class ShopHud {
	private ShopHud() {}

	public static void draw(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.gui.screen() != null || !(mc.hitResult instanceof EntityHitResult hit) || !(hit.getEntity() instanceof ItemFrame frame)) return;
		Shop.Good good = Shop.good(frame.getItem());
		if (good == null) return;
		var font = mc.font;
		String name = frame.getItem().getItem().getName(frame.getItem()).getString() + (good.count() > 1 ? " ×" + good.count() : "");
		int have = Shop.emeralds(mc.player);
		boolean afford = have >= good.price() || mc.player.isCreative();
		String price = Shop.price(good.price());
		String how = afford ? "Left-click to buy" : "Not enough emeralds (you have " + have + ")";
		int w = Math.max(font.width(name), Math.max(font.width(price), font.width(how))) + 12;
		int x = g.guiWidth() / 2 - w / 2, y = g.guiHeight() / 2 + 10;
		g.fill(x, y, x + w, y + 36, 0xC0101418);
		g.fill(x, y, x + w, y + 1, afford ? 0xFF3FAE49 : 0xFFE0312B);
		g.centeredText(font, name, g.guiWidth() / 2, y + 4, 0xFFFFFFFF);
		g.centeredText(font, price, g.guiWidth() / 2, y + 14, 0xFF5BE37D);
		g.centeredText(font, how, g.guiWidth() / 2, y + 25, afford ? 0xFFB0B0B8 : 0xFFFF6B5E);
	}
}
