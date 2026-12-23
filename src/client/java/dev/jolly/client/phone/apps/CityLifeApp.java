package dev.jolly.client.phone.apps;

import dev.jolly.client.phone.Canvas;
import dev.jolly.client.phone.PhoneApp;
import dev.jolly.client.phone.PhoneScreen;
import dev.jolly.client.phone.PhoneState;
import dev.jolly.client.phone.Ui;
import dev.jolly.feature.CityLife;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

/** City Life: jobs, flats and heists in Calora (see feature.CityLife). The server says what there is, line by line. */
public class CityLifeApp extends PhoneApp {
	private static final String[] LISTS = {"JOBS", "FLATS", "HEISTS"};
	private static final int[] COLOURS = {0xFF30B0C7, 0xFFFF5FB8, 0xFFFF9F0A};
	private static final int ROW = 31, BUTTON_W = 42, BUTTON_H = 17;
	private int ticks, scrolled, tall;

	public CityLifeApp() {
		super("City Life", "city", 0xFF2B1B4E);
	}

	/** Takes the phone out with this app open. */
	public static void show(Minecraft mc) {
		PhoneScreen phone = new PhoneScreen();
		mc.gui.setScreen(phone);
		phone.launch(phone.find(CityLifeApp.class));
	}

	private static void send(int action, String what) {
		if (ClientPlayNetworking.canSend(Net.CityLifeC2S.TYPE)) ClientPlayNetworking.send(new Net.CityLifeC2S(action, what));
	}

	@Override
	public void open() {
		send(CityLife.REFRESH, "");
	}

	@Override
	public void tick() {
		if (++ticks % 40 == 0) send(CityLife.REFRESH, "");
	}

	private interface Row {
		/** A line and where it is; the task that is on is line null. True to stop. */
		boolean at(Net.CityLine line, int y);
	}

	/** Goes through the rows as they are on the screen. */
	private boolean rows(Net.CityLifeS2C s, Row row, java.util.function.ObjIntConsumer<Integer> title) {
		int y = PhoneScreen.STATUS_H + 52 - scrolled, list = -1;
		if (!s.task().isEmpty()) {
			if (row.at(null, y)) return true;
			y += ROW + 4;
		}
		for (Net.CityLine line : s.lines()) {
			if (line.list() != list) {
				list = line.list();
				title.accept(list, y + 2);
				y += 14;
			}
			if (row.at(line, y)) return true;
			y += ROW + 3;
		}
		tall = y + scrolled;
		return false;
	}

	@Override
	public void draw(Canvas g, int w, int h, double mx, double my, float delta) {
		var s = PhoneState.cityLife;
		if (s == null) {
			header(g, w, "City Life", null);
			Ui.centered(g, "Loading", w / 2F, h / 2F, Ui.sub(), 0.8F);
			return;
		}
		rows(s, (line, y) -> {
			if (y < PhoneScreen.STATUS_H + 20 || y > h) return false;
			Ui.round(g, 8, y, w - 16, ROW, 9, line == null ? 0xFFFF5FB8 : Ui.card());
			String title = line == null ? s.task() : line.title(), text = line == null ? "Follow the pink ! on the radar" : line.text(), button = line == null ? "Stop" : line.button();
			int room = w - 30 - (button.isEmpty() ? 0 : BUTTON_W + 4);
			Ui.text(g, Ui.ellipsize(title, room, 0.78F), 15, y + 6, line == null ? 0xFFFFFFFF : Ui.text(), 0.78F);
			Ui.text(g, Ui.ellipsize(text, room, 0.55F), 15, y + 19, line == null ? 0xFFFFE3F2 : Ui.sub(), 0.55F);
			if (button.isEmpty()) return false;
			int bx = w - 12 - BUTTON_W, by = y + (ROW - BUTTON_H) / 2;
			Ui.round(g, bx, by, BUTTON_W, BUTTON_H, 8, line == null ? 0xFFFFFFFF : COLOURS[line.list() % 3]);
			Ui.centered(g, button, bx + BUTTON_W / 2F, by + 5, line == null ? 0xFFD02A80 : 0xFFFFFFFF, 0.65F);
			return false;
		}, (list, y) -> {
			if (y > PhoneScreen.STATUS_H + 30 && y < h) Ui.text(g, LISTS[list % 3], 14, y, Ui.sub(), 0.6F);
		});
		g.fill(0, 0, w, PhoneScreen.STATUS_H + 44, Ui.bg()); // what is scrolled up goes under the title
		header(g, w, "City Life", null);
		String money = s.emeralds() + " em";
		Ui.text(g, money, w - 14 - Ui.width(money, 0.8F), PhoneScreen.STATUS_H + 22, 0xFF30D158, 0.8F);
	}

	@Override
	public boolean click(double x, double y, int mouse) {
		var s = PhoneState.cityLife;
		if (s == null || y < PhoneScreen.STATUS_H + 44) return false;
		return rows(s, (line, at) -> {
			if (line != null && line.button().isEmpty() || !Ui.in(x, y, PhoneScreen.W - 12 - BUTTON_W, at + (ROW - BUTTON_H) / 2, BUTTON_W, BUTTON_H)) return false;
			send(line == null ? CityLife.STOP : line.action(), line == null ? "" : line.id());
			if (line != null && line.action() != CityLife.BUY) phone.closePhone(); // off you go
			return true;
		}, (list, at) -> {});
	}

	@Override
	public boolean scroll(double mx, double my, double amount) {
		scrolled = Math.clamp((int) (scrolled - amount * 16), 0, Math.max(0, tall - PhoneScreen.H + 24));
		return true;
	}
}
