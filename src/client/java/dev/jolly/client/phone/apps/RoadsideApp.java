package dev.jolly.client.phone.apps;

import dev.jolly.client.phone.Canvas;
import dev.jolly.client.phone.PhoneApp;
import dev.jolly.client.phone.PhoneScreen;
import dev.jolly.client.phone.PhoneState;
import dev.jolly.client.phone.Ui;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

/**
 * Roadside: how far the nearest Jolly Gas station, garage (mechanic) and tuning shop are, which way to go (an arrow that
 * turns as you do, and the compass direction) and where they are. Only ones that have been built count: explore new land
 * to find more. The button at the bottom calls the mechanic (see Tow).
 */
public class RoadsideApp extends PhoneApp {
	private static final int BUTTON = 30;
	private int button;

	public RoadsideApp() {
		super("Roadside", "roadside", 0xFF2E9E4F);
	}

	@Override
	public void draw(Canvas g, int w, int h, double mx, double my, float delta) {
		var me = Minecraft.getInstance().player;
		if (me == null) return;
		int y = header(g, w, "Roadside", null);
		var r = PhoneState.roadside;
		y = card(g, w, y, "JOLLY GAS STATION", "Free fuel, snacks and coal", 0xFF3FAE49, r != null && r.gas(), r == null ? 0 : r.gasX(), r == null ? 0 : r.gasZ(), delta);
		y = card(g, w, y + 6, "MECHANIC", "Free repairs, about 20 s", 0xFFF2C230, r != null && r.garage(), r == null ? 0 : r.garageX(), r == null ? 0 : r.garageZ(), delta);
		y = card(g, w, y + 6, "TUNING SHOP", "Engine, tyres, paint and neon", 0xFFFF5FB8, r != null && r.tuning(), r == null ? 0 : r.tuningX(), r == null ? 0 : r.tuningZ(), delta);
		Ui.text(g, "Only places found in new land count.", 14, y + 6, Ui.sub(), 0.55F);
		button = y + 18;
		Ui.round(g, 10, button, w - 20, BUTTON, 14, 0xFFF2C230);
		Ui.centered(g, "Call the mechanic", w / 2F, button + 9, 0xFF1C1C1E, 0.9F);
		Ui.centered(g, "He tows you and your damaged car", w / 2F, button + 21, 0xFF1C1C1E, 0.5F);
	}

	@Override
	public boolean click(double x, double y, int mouse) {
		if (!Ui.in(x, y, 10, button, PhoneScreen.W - 20, BUTTON) || !ClientPlayNetworking.canSend(Net.MechanicC2S.TYPE)) return false;
		ClientPlayNetworking.send(new Net.MechanicC2S());
		phone.closePhone();
		return true;
	}

	private static int card(Canvas g, int w, int y, String title, String what, int color, boolean found, int x, int z, float delta) {
		var me = Minecraft.getInstance().player;
		int ch = 80;
		Ui.round(g, 10, y, w - 20, ch, 12, Ui.card());
		Ui.round(g, 10, y, 6, ch, 3, color);
		Ui.text(g, title, 24, y + 8, Ui.sub(), 0.62F);
		Ui.text(g, what, 24, y + 19, Ui.sub(), 0.55F);
		if (!found) {
			Ui.text(g, me.level().dimension() == net.minecraft.world.level.Level.OVERWORLD ? "None found yet" : "Only in the Overworld", 24, y + 42, Ui.text(), 0.95F);
			return y + ch;
		}
		double dx = x + 0.5 - me.getX(), dz = z + 0.5 - me.getZ(), d = Math.hypot(dx, dz);
		String far = d < 1000 ? Math.round(d) + " m" : String.format(java.util.Locale.ROOT, "%.1f km", d / 1000);
		Ui.text(g, far, 24, y + 34, Ui.text(), 1.6F);
		Ui.text(g, compass(dx, dz) + " · " + x + ", " + z, 24, y + 64, Ui.sub(), 0.6F);
		arrow(g, w - 44, y + ch / 2F, dx, dz, color, delta);
		return y + ch;
	}

	/** An arrow in a circle towards dx, dz: straight up is the way you're looking. */
	static void arrow(Canvas g, float cx, float cy, double dx, double dz, int color, float delta) {
		Ui.circle(g, cx, cy, 22, Ui.dark() ? 0xFF2C2C2E : 0xFFF2F2F7);
		double a = Math.atan2(dz, dx) - Math.toRadians(Minecraft.getInstance().player.getYRot(delta) + 90);
		float sx = (float) Math.sin(a), sy = (float) -Math.cos(a);
		Ui.line(g, cx - sx * 13, cy - sy * 13, cx + sx * 13, cy + sy * 13, 3, color);
		float px = -sy, py = sx; // the arrowhead
		Ui.line(g, cx + sx * 13, cy + sy * 13, cx + sx * 5 + px * 7, cy + sy * 5 + py * 7, 3, color);
		Ui.line(g, cx + sx * 13, cy + sy * 13, cx + sx * 5 - px * 7, cy + sy * 5 - py * 7, 3, color);
	}

	/** The compass direction towards dx, dz (Minecraft: north is -z, east is +x). */
	static String compass(double dx, double dz) {
		String[] n = {"East", "South-East", "South", "South-West", "West", "North-West", "North", "North-East"};
		return n[Math.floorMod((int) Math.round(Math.atan2(dz, dx) / (Math.PI / 4)), 8)];
	}
}
