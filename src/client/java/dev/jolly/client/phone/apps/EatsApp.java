package dev.jolly.client.phone.apps;

import dev.jolly.client.phone.Canvas;
import dev.jolly.client.phone.PhoneApp;
import dev.jolly.client.phone.PhoneScreen;
import dev.jolly.client.phone.Ui;
import dev.jolly.feature.JollyEats;
import dev.jolly.feature.Ores;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Jolly Eats: pick an ore to pay with, tap a dish, and an elf brings it. */
public class EatsApp extends PhoneApp {
	private static final int RED = 0xFFE8442E, ORES = PhoneScreen.STATUS_H + 54, LIST = ORES + 40, ROW = 42, BUTTON = 48;
	private final OrePicker ores = new OrePicker();

	public EatsApp() {
		super("Jolly Eats", "eats", RED);
	}

	@Override
	public void draw(Canvas g, int w, int h, double mx, double my, float delta) {
		header(g, w, "Jolly Eats", null);
		Ui.text(g, "PAY WITH", 14, ORES - 11, Ui.sub(), 0.6F);
		ores.draw(g, ORES);
		Item ore = ores.ore();
		Ui.text(g, "MENU", 14, LIST - 11, Ui.sub(), 0.6F);
		for (int i = 0; i < JollyEats.MENU.size(); i++) {
			var meal = JollyEats.MENU.get(i);
			int y = LIST + i * ROW, price = ore == null ? 0 : Ores.price(ore, meal.worth());
			boolean can = ore != null && Ores.count(Minecraft.getInstance().player, ore) >= price;
			Ui.round(g, 8, y, w - 16, ROW - 4, 10, Ui.card());
			Ui.text(g, Ui.ellipsize(meal.name(), w - 60 - BUTTON, 0.78F), 38, y + 8, Ui.text(), 0.78F);
			Ui.text(g, Ui.ellipsize(meal.text(), w - 60 - BUTTON, 0.55F), 38, y + 22, Ui.sub(), 0.55F);
			Ui.round(g, w - 14 - BUTTON, y + 9, BUTTON, 20, 9, can ? RED : Ui.sep());
			Ui.centered(g, ore == null ? "-" : price + " x", w - 24 - BUTTON / 2F, y + 15, can ? 0xFFFFFFFF : Ui.sub(), 0.68F);
		}
	}

	@Override
	public void drawGpu(GuiGraphicsExtractor g, int w, int h) {
		ores.drawItems(g, ORES);
		Item ore = ores.ore();
		for (int i = 0; i < JollyEats.MENU.size(); i++) {
			g.item(JollyEats.MENU.get(i).food().get().getFirst().copyWithCount(1), 15, LIST + i * ROW + 11);
			if (ore != null) g.item(new ItemStack(ore), w - 36, LIST + i * ROW + 11);
		}
	}

	@Override
	public boolean click(double x, double y, int mouse) {
		if (ores.click(x, y, ORES)) return true;
		int i = Math.floorDiv((int) y - LIST, ROW);
		Item ore = ores.ore();
		if (ore == null || i < 0 || i >= JollyEats.MENU.size() || !Ui.in(x, y, PhoneScreen.W - 14 - BUTTON, LIST + i * ROW + 9, BUTTON, 20)
			|| Ores.count(Minecraft.getInstance().player, ore) < Ores.price(ore, JollyEats.MENU.get(i).worth()) || !ClientPlayNetworking.canSend(Net.EatsC2S.TYPE)) return false;
		ClientPlayNetworking.send(new Net.EatsC2S(i, Ores.id(ore)));
		phone.closePhone(); // to see the elf come
		return true;
	}

	@Override
	public boolean scroll(double mx, double my, double amount) {
		ores.scroll(amount);
		return true;
	}
}
