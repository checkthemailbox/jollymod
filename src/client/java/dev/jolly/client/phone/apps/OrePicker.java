package dev.jolly.client.phone.apps;

import dev.jolly.client.phone.Canvas;
import dev.jolly.client.phone.PhoneScreen;
import dev.jolly.client.phone.Ui;
import dev.jolly.feature.Ores;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** A row with the ores you have on you, to pay or bet with. Tap one to take it; the wheel shows more. */
final class OrePicker {
	private static final int CELL = 26, SHOWN = 7, LEFT = 9;
	private @Nullable Item picked;
	private int first;

	private static List<Item> held() {
		var me = Minecraft.getInstance().player;
		return me == null ? List.of() : Ores.held(me);
	}

	/** The ore to pay with, or null if there is none. */
	@Nullable Item ore() {
		List<Item> held = held();
		if (picked == null || !held.contains(picked)) picked = held.isEmpty() ? null : held.getFirst();
		return picked;
	}

	private List<Item> shown() {
		List<Item> held = held();
		first = Math.clamp(first, 0, Math.max(0, held.size() - SHOWN));
		return held.subList(first, Math.min(held.size(), first + SHOWN));
	}

	void draw(Canvas g, int y) {
		Item on = ore();
		List<Item> shown = shown();
		if (shown.isEmpty()) Ui.text(g, "You have no ores with you.", 14, y + 8, Ui.sub(), 0.65F);
		for (int i = 0; i < shown.size(); i++) Ui.round(g, LEFT + i * CELL, y, CELL - 3, CELL - 3, 6, shown.get(i) == on ? 0xFF30D158 : Ui.card());
	}

	void drawItems(GuiGraphicsExtractor g, int y) {
		List<Item> shown = shown();
		for (int i = 0; i < shown.size(); i++) {
			ItemStack stack = new ItemStack(shown.get(i), Math.min(999, Ores.count(Minecraft.getInstance().player, shown.get(i))));
			g.item(stack, LEFT + i * CELL + 3, y + 3);
			g.itemDecorations(Minecraft.getInstance().font, stack, LEFT + i * CELL + 3, y + 3);
		}
	}

	boolean click(double x, double y, int at) {
		int i = (int) Math.floor((x - LEFT) / CELL);
		if (!Ui.in(x, y, LEFT, at, PhoneScreen.W - LEFT * 2, CELL) || i < 0 || i >= shown().size()) return false;
		picked = shown().get(i);
		return true;
	}

	void scroll(double amount) {
		first -= (int) Math.signum(amount);
	}
}
