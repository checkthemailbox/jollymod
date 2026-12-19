package dev.jolly.client.phone.apps;

import dev.jolly.client.phone.CameraFeed;
import dev.jolly.client.phone.Canvas;
import dev.jolly.client.phone.JabbaCam;
import dev.jolly.client.phone.PhoneApp;
import dev.jolly.client.phone.PhoneScreen;
import dev.jolly.client.phone.PhoneState;
import dev.jolly.client.phone.Ui;
import dev.jolly.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;
import java.util.UUID;

/** Jabba Cam: pick a Jabba that wears Jabba Goggles and see what he sees. */
public class JabbaCamApp extends PhoneApp {
	private static final int ROW = 36, LIST = PhoneScreen.STATUS_H + 34, TOP = 50, BOTTOM = 40;
	private UUID watching;
	private int first;

	public JabbaCamApp() {
		super("Jabba Cam", "jabbacam", 0xFF2B2B30);
	}

	private static List<Net.JabbaEntry> jabbas() {
		return PhoneState.jabbas.stream().filter(Net.JabbaEntry::goggles).toList();
	}

	@Override
	public boolean lightStatusBar() {
		return watching != null || super.lightStatusBar();
	}

	@Override
	public void close() {
		watching = null;
	}

	@Override
	public boolean back() {
		boolean was = watching != null;
		watching = null;
		return was;
	}

	@Override
	public boolean scroll(double mx, double my, double amount) {
		first -= (int) Math.signum(amount);
		return true;
	}

	@Override
	public void draw(Canvas g, int w, int h, double mx, double my, float delta) {
		var me = Minecraft.getInstance().player;
		if (me == null) return;
		if (watching != null && me.hurtTime > 0) {
			watching = null;
			PhoneState.notify(name, "Look out!", "Something is hurting you.");
		}
		List<Net.JabbaEntry> jabbas = jabbas();
		if (watching != null) {
			JabbaCam.keepAlive(watching);
			CameraFeed.keepAlive();
			g.fill(0, 0, w, h, 0xFF000000);
			Ui.text(g, "‹ Back", 8, 32, Ui.BLUE, 0.95F);
			if (!JabbaCam.live()) Ui.centered(g, JabbaCam.status(), w / 2F, h / 2F, 0xFFFFFFFF, 0.8F);
			for (Net.JabbaEntry j : jabbas) if (j.id().equals(watching)) {
				Ui.centered(g, Ui.ellipsize(j.name(), w - 20, 0.8F), w / 2F, h - BOTTOM + 6, 0xFFFFFFFF, 0.8F);
				Ui.centered(g, j.doing(), w / 2F, h - BOTTOM + 18, 0xFFB0B0B5, 0.65F);
			}
			return;
		}
		header(g, w, name, null);
		if (jabbas.isEmpty()) {
			Ui.text(g, "No Jabba of yours wears goggles.", 12, LIST, Ui.sub(), 0.65F);
			Ui.text(g, "Craft Jabba Goggles and use them on him.", 12, LIST + 11, Ui.sub(), 0.65F);
		}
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
		if (watching != null && JabbaCam.live()) CameraFeed.draw(g, 0, TOP, w, h - BOTTOM);
	}

	@Override
	public boolean click(double mx, double my, int button) {
		if (watching != null) {
			if (Ui.in(mx, my, 0, 26, 60, 22)) watching = null;
			return true;
		}
		int i = first + (int) Math.floor((my - LIST) / ROW);
		List<Net.JabbaEntry> jabbas = jabbas();
		if (my >= LIST && my < PhoneScreen.H - 16 && i < jabbas.size()) {
			watching = jabbas.get(i).id();
			PhoneState.click();
		}
		return true;
	}
}
