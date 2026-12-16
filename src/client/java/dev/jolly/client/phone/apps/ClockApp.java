package dev.jolly.client.phone.apps;

import dev.jolly.client.phone.PhoneApp;
import dev.jolly.client.phone.PhoneScreen;
import dev.jolly.client.phone.PhoneState;
import dev.jolly.client.phone.Ui;
import dev.jolly.client.phone.Canvas;

import java.time.LocalTime;
import java.util.Locale;

/** Analog clock plus a stopwatch. */
public class ClockApp extends PhoneApp {
	private long start = -1, elapsed;

	public ClockApp() {
		super("Clock", "clock", 0xFF1C1C1E);
	}

	@Override
	public boolean lightStatusBar() {
		return true;
	}

	@Override
	public void draw(Canvas g, int w, int h, double mx, double my, float delta) {
		g.fill(0, 0, w, h, 0xFF000000);
		Ui.text(g, "Clock", 12, 30, 0xFFFFFFFF, 1.5F);
		int cx = w / 2, cy = 130, r = 62;
		Ui.circle(g, cx, cy, r, 0xFFF2F2F7);
		for (int i = 0; i < 12; i++) {
			double a = i * Math.PI / 6;
			int x = cx + (int) (Math.sin(a) * (r - 8)), y = cy - (int) (Math.cos(a) * (r - 8));
			g.fill(x - 1, y - 1, x + 1, y + 1, 0xFF000000);
		}
		LocalTime t = LocalTime.now();
		hand(g, cx, cy, (t.getHour() % 12 + t.getMinute() / 60.0) * Math.PI / 6, r * 0.5, 0xFF000000, 2);
		hand(g, cx, cy, (t.getMinute() + t.getSecond() / 60.0) * Math.PI / 30, r * 0.75, 0xFF000000, 2);
		hand(g, cx, cy, (t.getSecond() + t.getNano() / 1e9) * Math.PI / 30, r * 0.85, Ui.ORANGE, 1);
		Ui.circle(g, cx, cy, 3, Ui.ORANGE);
		Ui.centered(g, Ui.time(), w / 2F, cy + r + 8, 0xFFFFFFFF, 1.2F);

		long ms = elapsed + (start > 0 ? System.currentTimeMillis() - start : 0);
		String sw = String.format(Locale.ROOT, "%02d:%02d.%02d", ms / 60000, ms / 1000 % 60, ms / 10 % 100);
		Ui.centered(g, sw, w / 2F, 240, 0xFFFFFFFF, 2.6F);
		Ui.circle(g, 50, 300, 24, 0xFF333336);
		Ui.centered(g, start > 0 ? "Lap" : "Reset", 50, 296, 0xFFFFFFFF, 0.8F);
		Ui.circle(g, w - 50, 300, 24, start > 0 ? 0xFF4A1A17 : 0xFF0E3A1B);
		Ui.centered(g, start > 0 ? "Stop" : "Start", w - 50, 296, start > 0 ? Ui.RED : Ui.GREEN, 0.8F);
	}

	private static void hand(Canvas g, int cx, int cy, double a, double len, int color, int thick) {
		for (int i = 0; i < len; i++) {
			int x = cx + (int) Math.round(Math.sin(a) * i), y = cy - (int) Math.round(Math.cos(a) * i);
			g.fill(x, y, x + thick, y + thick, color);
		}
	}

	@Override
	public boolean click(double mx, double my, int button) {
		if (Ui.in(mx, my, PhoneScreen.W - 74, 276, 48, 48)) {
			if (start > 0) { elapsed += System.currentTimeMillis() - start; start = -1; }
			else start = System.currentTimeMillis();
			PhoneState.click();
		} else if (Ui.in(mx, my, 26, 276, 48, 48) && start < 0) {
			elapsed = 0;
			PhoneState.click();
		}
		return true;
	}
}
