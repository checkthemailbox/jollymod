package dev.jolly.client.phone.apps;

import dev.jolly.client.phone.Canvas;
import dev.jolly.client.phone.PhoneApp;
import dev.jolly.client.phone.PhoneScreen;
import dev.jolly.client.phone.Ui;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Steve: he comes and opens the way home. Only there on the phone while you are in the Alpha world. */
public class HomeApp extends PhoneApp {
	private static final int BUTTON = 52;
	private int button;

	public HomeApp() {
		super("Steve", "steve", 0xFF1B1B1B);
	}

	@Override
	public void draw(Canvas g, int w, int h, double mx, double my, float delta) {
		int y = header(g, w, "Steve", null);
		Ui.round(g, 10, y, w - 20, 118, 12, Ui.card());
		Ui.icon(g, glyph, color, w / 2F - 24, y + 10, 48);
		Ui.centered(g, "Steve", w / 2F, y + 64, Ui.text(), 1.2F);
		Ui.centered(g, "last seen 2010", w / 2F, y + 82, Ui.sub(), 0.6F);
		Ui.centered(g, "1 contact nearby", w / 2F, y + 96, Ui.sub(), 0.6F);
		button = y + 134;
		Ui.round(g, 10, button, w - 20, BUTTON, 16, 0xFF3C7A3C);
		Ui.centered(g, "Take me home", w / 2F, button + 21, 0xFFFFFFFF, 0.95F);
		Ui.centered(g, "He walks. Give him a moment.", w / 2F, button + BUTTON + 12, Ui.sub(), 0.55F);
	}

	@Override
	public boolean click(double x, double y, int mouse) {
		if (!Ui.in(x, y, 10, button, PhoneScreen.W - 20, BUTTON) || !ClientPlayNetworking.canSend(Net.HomeC2S.TYPE)) return false;
		ClientPlayNetworking.send(new Net.HomeC2S());
		phone.closePhone();
		return true;
	}
}
