package dev.jolly.client.phone.apps;

import dev.jolly.client.phone.Canvas;
import dev.jolly.client.phone.PhoneApp;
import dev.jolly.client.phone.PhoneScreen;
import dev.jolly.client.phone.Ui;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

/** Ride Home: Jensen fetches you from another dimension and drives you back to the Overworld. Only there on the phone while you are in one. */
public class RideApp extends PhoneApp {
	private static final int GREEN = 0xFF76B900, BUTTON = 52;
	private int button;

	public RideApp() {
		super("Ride Home", "ride", 0xFF111214);
	}

	@Override
	public void draw(Canvas g, int w, int h, double mx, double my, float delta) {
		var me = Minecraft.getInstance().player;
		if (me == null) return;
		int y = header(g, w, "Ride Home", null);
		Ui.round(g, 10, y, w - 20, 118, 12, Ui.card());
		Ui.icon(g, glyph, color, w / 2F - 24, y + 10, 48);
		Ui.centered(g, "Jensen", w / 2F, y + 64, Ui.text(), 1.2F);
		Ui.centered(g, "★ 5.0  ·  black RTX, green lights", w / 2F, y + 82, Ui.sub(), 0.6F);
		Ui.centered(g, "To the Overworld  ·  free", w / 2F, y + 96, Ui.sub(), 0.6F);
		button = y + 134;
		boolean ready = me.onGround() && !me.isPassenger();
		Ui.round(g, 10, button, w - 20, BUTTON, 16, ready ? GREEN : 0xFF6B6B70);
		Ui.centered(g, ready ? "Pick me up here" : "Get out and stand still", w / 2F, button + 21, 0xFFFFFFFF, 0.95F);
		Ui.centered(g, "The more open the street, the better.", w / 2F, button + BUTTON + 12, Ui.sub(), 0.55F);
	}

	@Override
	public boolean click(double x, double y, int mouse) {
		if (!Ui.in(x, y, 10, button, PhoneScreen.W - 20, BUTTON) || !ClientPlayNetworking.canSend(Net.RideC2S.TYPE)) return false;
		ClientPlayNetworking.send(new Net.RideC2S());
		phone.closePhone();
		return true;
	}
}
