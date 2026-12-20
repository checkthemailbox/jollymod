package dev.jolly.client.phone.apps;

import dev.jolly.client.phone.Canvas;
import dev.jolly.client.phone.PhoneApp;
import dev.jolly.client.phone.PhoneScreen;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import dev.jolly.client.phone.PhoneState;
import dev.jolly.client.phone.Ui;
import dev.jolly.net.Net;
import net.minecraft.client.Minecraft;

import java.util.List;

/** Jabba Tracker: where each of your Jabbas is, what he is doing, and which way to go. */
public class JabbaApp extends PhoneApp {
	private static final int ROW = 46;
	private int first;

	public JabbaApp() {
		super("Jabbas", "jabba", 0xFF6B8E3A);
	}

	/** The Bring button, top right: teleports every following Jabba to you. */
	private static final int BTN_W = 44, BTN_H = 18, BTN_Y = PhoneScreen.STATUS_H + 16;

	@Override
	public boolean click(double mx, double my, int button) {
		if (!Ui.in(mx, my, PhoneScreen.W - BTN_W - 10, BTN_Y, BTN_W, BTN_H)) return false;
		if (ClientPlayNetworking.canSend(Net.JabbaSummonC2S.TYPE)) ClientPlayNetworking.send(Net.JabbaSummonC2S.INSTANCE);
		PhoneState.click();
		return true;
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
		int y = header(g, w, "Jabbas", null);
		boolean hover = Ui.in(mx, my, w - BTN_W - 10, BTN_Y, BTN_W, BTN_H);
		Ui.round(g, w - BTN_W - 10, BTN_Y, BTN_W, BTN_H, 9, hover ? 0xFF3D8BFF : Ui.BLUE);
		Ui.centered(g, "Bring", w - BTN_W / 2 - 10, BTN_Y + 5, 0xFFFFFFFF, 0.7F);
		List<Net.JabbaEntry> jabbas = PhoneState.jabbas;
		if (jabbas.isEmpty()) Ui.text(g, "You have no Jabba. Tame one with green apples.", 12, y, Ui.sub(), 0.65F);
		first = Math.max(0, Math.min(first, jabbas.size() - (h - y - 20) / ROW));
		for (Net.JabbaEntry j : jabbas.subList(first, jabbas.size())) {
			if (y + ROW > h - 16) break;
			Ui.round(g, 10, y, w - 20, ROW - 4, 10, Ui.card());
			Ui.text(g, Ui.ellipsize(j.name(), 130, 0.85F), 18, y + 5, Ui.text(), 0.85F);
			Ui.text(g, j.doing(), 18, y + 17, Ui.sub(), 0.65F);
			Ui.text(g, j.x() + ", " + j.y() + ", " + j.z(), 18, y + 28, Ui.text(), 0.65F);
			int cx = w - 34;
			if (j.dimension().equals(me.level().dimension().identifier().getPath())) {
				double dx = j.x() + 0.5 - me.getX(), dz = j.z() + 0.5 - me.getZ();
				double a = Math.atan2(dz, dx) - Math.toRadians(me.getYRot(delta) + 90); // 0 is the way you face, to the right is more
				float sx = (float) Math.sin(a), sy = (float) -Math.cos(a), cy = y + 14;
				Ui.line(g, cx - sx * 8, cy - sy * 8, cx + sx * 8, cy + sy * 8, 2, Ui.BLUE);
				Ui.circle(g, cx + sx * 8, cy + sy * 8, 3, Ui.BLUE);
				Ui.centered(g, Math.round(Math.hypot(dx, dz)) + "m", cx, y + 28, Ui.text(), 0.65F);
			} else Ui.centered(g, PeopleApp.prettyDim(j.dimension()), cx, y + 17, Ui.sub(), 0.6F);
			y += ROW;
		}
	}
}
