package dev.jolly.client.phone.apps;

import dev.jolly.client.phone.Canvas;
import dev.jolly.client.phone.PhoneApp;
import dev.jolly.client.phone.PhoneScreen;
import dev.jolly.client.phone.PhoneState;
import dev.jolly.client.phone.Ui;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/** Jabba Bag: what each of your Jabbas wears, holds and carries. Only to look at. */
public class JabbaBagApp extends PhoneApp {
	private static final int ROW = 36, LIST = PhoneScreen.STATUS_H + 34, CELL = 20, LEFT = 10, GEAR = 6, GEAR_Y = 112, PACK_Y = 152;
	private @Nullable UUID shown;
	private int first;
	private long askedAt;

	public JabbaBagApp() {
		super("Jabba Bag", "jabbabag", 0xFF4E6B2C);
	}

	@Override
	public void close() {
		shown = null;
	}

	@Override
	public boolean back() {
		boolean was = shown != null;
		shown = null;
		return was;
	}

	@Override
	public boolean scroll(double mx, double my, double amount) {
		first -= (int) Math.signum(amount);
		return true;
	}

	private Net.@Nullable JabbaBagS2C bag() {
		var bag = PhoneState.jabbaBag;
		return shown != null && bag != null && bag.jabba().equals(shown) ? bag : null;
	}

	private static int x(int slot) {
		return LEFT + (slot < GEAR ? slot : (slot - GEAR) % 9) * CELL;
	}

	private static int y(int slot) {
		return slot < GEAR ? GEAR_Y : PACK_Y + (slot - GEAR) / 9 * CELL;
	}

	@Override
	public void draw(Canvas g, int w, int h, double mx, double my, float delta) {
		List<Net.JabbaEntry> jabbas = PhoneState.jabbas;
		if (shown != null) {
			long now = System.currentTimeMillis();
			if (now - askedAt > 500 && ClientPlayNetworking.canSend(Net.JabbaBagC2S.TYPE)) {
				askedAt = now;
				ClientPlayNetworking.send(new Net.JabbaBagC2S(shown));
			}
			Ui.text(g, "‹ Back", 8, 32, Ui.BLUE, 0.95F);
			for (Net.JabbaEntry j : jabbas) if (j.id().equals(shown)) {
				Ui.text(g, Ui.ellipsize(j.name(), w - 24, 1.2F), 12, 50, Ui.text(), 1.2F);
				Ui.text(g, j.doing() + " at " + j.x() + ", " + j.y() + ", " + j.z(), 12, 68, Ui.sub(), 0.65F);
			}
			var bag = bag();
			if (bag == null || !bag.problem().isEmpty()) {
				Ui.text(g, bag == null ? "Loading..." : bag.problem(), 12, 84, Ui.sub(), 0.75F);
				return;
			}
			Ui.text(g, "Health " + Math.round(bag.health()) + " / " + Math.round(bag.maxHealth()), 12, 80, Ui.text(), 0.75F);
			Ui.text(g, "Armor, weapon and tool", 12, GEAR_Y - 11, Ui.sub(), 0.65F);
			Ui.text(g, "Pack", 12, PACK_Y - 11, Ui.sub(), 0.65F);
			for (int i = 0; i < bag.items().size(); i++) {
				Ui.round(g, x(i), y(i), CELL - 2, CELL - 2, 4, Ui.card());
				ItemStack stack = bag.items().get(i);
				if (!stack.isEmpty() && Ui.in(mx, my, x(i), y(i), CELL, CELL)) Ui.text(g, Ui.ellipsize(stack.getCount() + " " + stack.getHoverName().getString(), w - 24, 0.8F), 12, PACK_Y + 3 * CELL + 8, Ui.text(), 0.8F);
			}
			return;
		}
		header(g, w, name, null);
		if (jabbas.isEmpty()) Ui.text(g, "You have no Jabba. Tame one with green apples.", 12, LIST, Ui.sub(), 0.65F);
		first = Math.max(0, Math.min(first, jabbas.size() - (h - LIST - 16) / ROW));
		int y = LIST;
		for (Net.JabbaEntry j : jabbas.subList(first, jabbas.size())) {
			if (y + ROW > h - 16) break;
			Ui.round(g, 10, y, w - 20, ROW - 4, 10, Ui.card());
			Ui.text(g, Ui.ellipsize(j.name(), w - 50, 0.85F), 18, y + 5, Ui.text(), 0.85F);
			Ui.text(g, j.doing(), 18, y + 18, Ui.sub(), 0.65F);
			Ui.text(g, "›", w - 24, y + 9, Ui.sub(), 1.2F);
			y += ROW;
		}
	}

	@Override
	public void drawGpu(GuiGraphicsExtractor g, int w, int h) {
		var bag = bag();
		if (bag == null) return;
		for (int i = 0; i < bag.items().size(); i++) {
			g.item(bag.items().get(i), x(i) + 1, y(i) + 1);
			g.itemDecorations(Minecraft.getInstance().font, bag.items().get(i), x(i) + 1, y(i) + 1);
		}
	}

	@Override
	public boolean click(double mx, double my, int button) {
		if (shown != null) {
			if (Ui.in(mx, my, 0, 26, 60, 22)) shown = null;
			return true;
		}
		int i = first + (int) Math.floor((my - LIST) / ROW);
		if (my >= LIST && my < PhoneScreen.H - 16 && i < PhoneState.jabbas.size()) {
			shown = PhoneState.jabbas.get(i).id();
			askedAt = 0;
			PhoneState.click();
		}
		return true;
	}
}
