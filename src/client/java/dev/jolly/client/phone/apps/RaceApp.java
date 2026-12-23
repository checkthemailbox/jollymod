package dev.jolly.client.phone.apps;

import dev.jolly.client.phone.Canvas;
import dev.jolly.client.phone.PhoneApp;
import dev.jolly.client.phone.PhoneScreen;
import dev.jolly.client.phone.PhoneState;
import dev.jolly.client.phone.Ui;
import dev.jolly.feature.Ores;
import dev.jolly.feature.Races;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Jabba Races: call the Jabbas, see who runs at what odds, bet any ore on one, start the race and follow it. */
public class RaceApp extends PhoneApp {
	private static final int GREEN = 0xFF2F9E5A, LIST = PhoneScreen.STATUS_H + 92, ROW = 27, ORES = LIST + 5 * ROW + 15, AMOUNT = ORES + 32, BET = AMOUNT + 28, START = BET + 33;
	private static final int[] STEPS = {-8, -1, 1, 8};
	private final OrePicker ores = new OrePicker();
	private int runner, amount = 1, ticks;

	public RaceApp() {
		super("Jabba Races", "race", 0xFF2F7D4F);
	}

	/** Takes the phone out with this app open. */
	public static void show(Minecraft mc) {
		PhoneScreen phone = new PhoneScreen();
		mc.gui.setScreen(phone);
		phone.launch(phone.find(RaceApp.class));
	}

	private static void send(int action, int runner, String ore, int amount) {
		if (ClientPlayNetworking.canSend(Net.RaceC2S.TYPE)) ClientPlayNetworking.send(new Net.RaceC2S(action, runner, ore, amount));
	}

	@Override
	public void open() {
		send(Races.REFRESH, 0, "", 0);
	}

	@Override
	public void tick() {
		if (++ticks % 10 == 0) send(Races.REFRESH, 0, "", 0);
	}

	/** How many there are to bet: no more than you have, or than is allowed. */
	private int amount() {
		Item ore = ores.ore();
		return ore == null ? 0 : Math.clamp(amount, 1, Math.min(Races.MOST, Ores.count(Minecraft.getInstance().player, ore)));
	}

	private static String odds(int tenths) {
		return tenths / 10 + "." + tenths % 10;
	}

	private static void button(Canvas g, int y, String text, boolean on) {
		Ui.round(g, 10, y, PhoneScreen.W - 20, 26, 12, on ? GREEN : Ui.sep());
		Ui.centered(g, Ui.ellipsize(text, PhoneScreen.W - 32, 0.75F), PhoneScreen.W / 2F, y + 9, on ? 0xFFFFFFFF : Ui.sub(), 0.75F);
	}

	@Override
	public void draw(Canvas g, int w, int h, double mx, double my, float delta) {
		header(g, w, "Jabba Races", null);
		var r = PhoneState.race;
		var me = Minecraft.getInstance().player;
		if (r == null || me == null) return;
		if (r.phase() == Races.NONE) {
			int y = PhoneScreen.STATUS_H + 60;
			for (String line : Ui.wrap("Five Jabbas, one track, any ore you like. Call them and they put up a race track on flat land near you.", w - 40, 0.75F)) {
				Ui.text(g, line, 20, y, Ui.text(), 0.75F);
				y += 13;
			}
			button(g, LIST + 60, "Call the Jabbas", true);
			return;
		}
		double dx = r.x() + 0.5 - me.getX(), dz = r.z() + 0.5 - me.getZ(), far = Math.hypot(dx, dz);
		Ui.round(g, 10, LIST - 38, w - 20, 32, 10, Ui.card());
		String what = switch (r.phase()) {
			case Races.BETTING -> far > 45 ? "The track is " + Math.round(far) + " m away" : "Place your bets";
			case Races.RUNNING -> "They're off!";
			default -> r.news().isEmpty() ? "The race is over" : r.news();
		};
		Ui.text(g, Ui.ellipsize(what, w - 60, 0.8F), 18, LIST - 32, Ui.text(), 0.8F);
		Ui.text(g, r.bet() < 0 ? "No bet yet" : "Your bet: " + r.amount() + " on " + r.racers().get(r.bet()).name(), 18, LIST - 19, r.bet() < 0 ? Ui.sub() : GREEN, 0.6F);
		if (far > 12) RoadsideApp.arrow(g, w - 28, LIST - 22, dx, dz, GREEN, delta);
		for (int i = 0; i < r.racers().size(); i++) {
			var one = r.racers().get(i);
			int y = LIST + i * ROW, colour = 0xFF000000 | Races.COLOURS[i];
			Ui.round(g, 10, y, w - 20, ROW - 4, 8, i == runner && r.phase() == Races.BETTING ? Ui.mix(Ui.card(), colour, 0.35F) : Ui.card());
			if (r.phase() != Races.BETTING) Ui.round(g, 10, y, Math.max(16, (w - 20) * one.way() / 100F), ROW - 4, 8, Ui.mix(Ui.card(), colour, 0.5F));
			Ui.round(g, 10, y, 6, ROW - 4, 3, colour);
			Ui.text(g, (i == r.bet() ? "★ " : "") + one.name(), 22, y + 8, Ui.text(), 0.78F);
			String odds = "x " + odds(one.odds());
			Ui.text(g, odds, w - 18 - Ui.width(odds, 0.78F), y + 8, Ui.text(), 0.78F);
		}
		if (r.phase() != Races.BETTING) return;
		ores.draw(g, ORES);
		int n = amount();
		for (int i = 0; i < 4; i++) {
			int x = 10 + (i < 2 ? i * 32 : w - 20 - (4 - i) * 32 + 3);
			Ui.round(g, x, AMOUNT, 29, 20, 8, Ui.card());
			Ui.centered(g, (STEPS[i] > 0 ? "+" : "") + STEPS[i], x + 14.5F, AMOUNT + 6, Ui.text(), 0.7F);
		}
		Ui.centered(g, "" + n, w / 2F, AMOUNT + 4, Ui.text(), 1.1F);
		button(g, BET, n == 0 ? "You have no ores with you" : "Bet " + n + " on " + r.racers().get(runner).name() + ", win " + n * r.racers().get(runner).odds() / 10, n > 0);
		button(g, START, far < 45 ? "Start the race" : "Come to the track to start", far < 45);
	}

	@Override
	public void drawGpu(GuiGraphicsExtractor g, int w, int h) {
		var r = PhoneState.race;
		if (r == null) return;
		if (r.phase() == Races.BETTING) ores.drawItems(g, ORES);
		Item bet = r.bet() < 0 ? null : Ores.of(r.ore());
		if (bet != null && r.phase() != Races.NONE) g.item(new ItemStack(bet), w - 70, LIST - 30);
	}

	@Override
	public boolean click(double x, double y, int mouse) {
		var r = PhoneState.race;
		int w = PhoneScreen.W;
		if (r == null) return false;
		if (r.phase() == Races.NONE) {
			if (!Ui.in(x, y, 10, LIST + 60, w - 20, 26)) return false;
			send(Races.CALL, 0, "", 0);
			return true;
		}
		if (r.phase() != Races.BETTING) return false;
		int row = Math.floorDiv((int) y - LIST, ROW);
		if (row >= 0 && row < r.racers().size()) {
			runner = row;
			return true;
		}
		if (ores.click(x, y, ORES)) return true;
		for (int i = 0; i < 4; i++) if (Ui.in(x, y, 10 + (i < 2 ? i * 32 : w - 20 - (4 - i) * 32 + 3), AMOUNT, 29, 20)) {
			amount = Math.max(1, amount() + STEPS[i]);
			return true;
		}
		if (Ui.in(x, y, 10, BET, w - 20, 26) && amount() > 0) {
			send(Races.BET, runner, Ores.id(ores.ore()), amount());
			return true;
		}
		if (!Ui.in(x, y, 10, START, w - 20, 26)) return false;
		send(Races.START, 0, "", 0);
		phone.closePhone(); // to watch it
		return true;
	}

	@Override
	public boolean scroll(double mx, double my, double amount) {
		ores.scroll(amount);
		return true;
	}
}
