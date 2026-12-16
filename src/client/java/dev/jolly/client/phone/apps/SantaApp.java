package dev.jolly.client.phone.apps;

import dev.jolly.client.phone.PhoneApp;
import dev.jolly.client.phone.PhoneState;
import dev.jolly.client.phone.Ui;
import net.minecraft.client.Minecraft;
import dev.jolly.client.phone.Canvas;

import java.time.Duration;
import java.time.LocalDateTime;

/** Santa Tracker: Christmas countdown and a radar pointing at Santa while he flies. */
public class SantaApp extends PhoneApp {
	private static final String[] FACTS = {
		"Rudolph's nose glows brighter in snowstorms.",
		"Santa can only visit at night. Stay up!",
		"Sleep through the night and he leaves gifts by your bed.",
		"Unwrap presents by right-clicking them.",
		"Some presents contain coal. Be nice!",
		"Christmas lights grow on trees all by themselves here.",
	};

	public SantaApp() {
		super("Santa", "santa", 0xFFD62D3A);
	}

	@Override
	public boolean lightStatusBar() {
		return true;
	}

	@Override
	public void draw(Canvas g, int w, int h, double mx, double my, float delta) {
		g.fillGradient(0, 0, w, h, 0xFF0B1A3A, 0xFF1E3D6B);
		Ui.text(g, "Santa Tracker", 12, 30, 0xFFFFFFFF, 1.5F);
		LocalDateTime now = LocalDateTime.now();
		LocalDateTime xmas = LocalDateTime.of(now.getYear(), 12, 25, 0, 0);
		if (now.isAfter(xmas.plusDays(1))) xmas = xmas.plusYears(1);
		Duration d = Duration.between(now, xmas);
		String countdown = d.isNegative() ? "IT'S CHRISTMAS!" : d.toDays() + "d " + d.toHoursPart() + "h " + d.toMinutesPart() + "m " + d.toSecondsPart() + "s";
		Ui.round(g, 10, 52, w - 20, 44, 12, 0x40FFFFFF);
		Ui.text(g, "COUNTDOWN TO CHRISTMAS", 18, 58, 0xFFFFD0D0, 0.6F);
		Ui.text(g, countdown, 18, 70, 0xFFFFFFFF, 1.3F);

		String status = switch (PhoneState.santaState) {
			case 2 -> "Santa is flying over the server right now!";
			case 1 -> "Santa is coming tonight! Stay up late.";
			default -> "No sleigh sighted tonight... yet.";
		};
		Ui.round(g, 10, 104, w - 20, 26, 12, PhoneState.santaState > 0 ? 0xC0C8202E : 0x40FFFFFF);
		Ui.centered(g, status, w / 2F, 113, 0xFFFFFFFF, 0.65F);

		// radar
		int cx = w / 2, cy = 222, r = 70;
		for (int i = 3; i >= 1; i--) Ui.circle(g, cx, cy, r * i / 3, i == 3 ? 0x5030D158 : 0x3030D158);
		g.fill(cx - r, cy, cx + r, cy + 1, 0x6030D158);
		g.fill(cx, cy - r, cx + 1, cy + r, 0x6030D158);
		double sweep = (System.currentTimeMillis() / 600.0) % (Math.PI * 2);
		for (int k = 0; k < r; k += 2) g.fill(cx + (int) (Math.cos(sweep) * k), cy + (int) (Math.sin(sweep) * k), cx + (int) (Math.cos(sweep) * k) + 2, cy + (int) (Math.sin(sweep) * k) + 2, 0xA030D158);
		Ui.circle(g, cx, cy, 3, 0xFFFFFFFF);
		var player = Minecraft.getInstance().player;
		if (PhoneState.santaState == 2 && player != null) {
			double dx = PhoneState.santaX - player.getX(), dz = PhoneState.santaZ - player.getZ();
			double dist = Math.sqrt(dx * dx + dz * dz);
			double ang = Math.atan2(dz, dx) - Math.toRadians(player.getYRot() + 90) - Math.PI / 2;
			double rr = Math.min(r - 6, dist / 2);
			int sx = cx + (int) (Math.cos(ang) * rr), sy = cy + (int) (Math.sin(ang) * rr);
			Ui.circle(g, sx, sy, 5, 0xFFFF3030);
			Ui.circle(g, sx, sy, 2, 0xFFFFFFFF);
			Ui.centered(g, Math.round(dist) + " blocks away", w / 2F, cy + r + 8, 0xFFFFFFFF, 0.8F);
		} else {
			Ui.centered(g, "Radar shows Santa when he's in the sky", w / 2F, cy + r + 8, 0xB0FFFFFF, 0.6F);
		}
		String fact = FACTS[(int) ((System.currentTimeMillis() / 6000) % FACTS.length)];
		Ui.round(g, 10, h - 62, w - 20, 34, 12, 0x40FFFFFF);
		Ui.text(g, "❄ DID YOU KNOW", 18, h - 56, 0xFFBFD7FF, 0.55F);
		Ui.text(g, Ui.ellipsize(fact, w - 36, 0.65F), 18, h - 44, 0xFFFFFFFF, 0.65F);
	}
}
