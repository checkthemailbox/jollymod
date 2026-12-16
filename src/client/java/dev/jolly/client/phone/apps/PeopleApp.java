package dev.jolly.client.phone.apps;

import dev.jolly.client.phone.PhoneApp;
import dev.jolly.client.phone.PhoneScreen;
import dev.jolly.client.phone.PhoneState;
import dev.jolly.client.phone.Ui;
import dev.jolly.net.Net;
import dev.jolly.client.phone.Canvas;

/** Contacts = everyone really online (straight from the server, so vanish can't hide anyone). */
public class PeopleApp extends PhoneApp {
	private Net.RosterEntry selected;

	public PeopleApp() {
		super("Contacts", "people", 0xFF8E8E93);
	}

	@Override
	public boolean back() {
		if (selected == null) return false;
		selected = null;
		return true;
	}

	@Override
	public void draw(Canvas g, int w, int h, double mx, double my, float delta) {
		if (selected != null) {
			drawContact(g, w, mx, my);
			return;
		}
		int y = header(g, w, "Contacts", null);
		Ui.text(g, PhoneState.roster.size() + " online now (server verified)", 10, y - 4, Ui.sub(), 0.65F);
		y += 8;
		for (Net.RosterEntry e : PhoneState.roster) {
			if (Ui.in(mx, my, 0, y, w, 34)) g.fill(0, y, w, y + 34, Ui.alpha(Ui.sep(), 0.5F));
			MessagesApp.avatar(g, e.name(), 24, y + 17, 12);
			Ui.text(g, e.name() + (e.name().equals(PhoneState.myName()) ? " (me)" : ""), 44, y + 7, Ui.text(), 0.9F);
			Ui.text(g, prettyDim(e.dimension()) + " • " + e.ping() + " ms", 44, y + 19, Ui.sub(), 0.65F);
			if (e.hiddenFromTab()) Ui.text(g, "⚠ tried to vanish", w - 84, y + 13, Ui.ORANGE, 0.6F);
			g.fill(44, y + 33, w, y + 34, Ui.sep());
			y += 34;
		}
	}

	static String prettyDim(String dim) {
		return switch (dim) {
			case "overworld" -> "Overworld";
			case "the_nether" -> "Nether";
			case "the_end" -> "The End";
			default -> dim;
		};
	}

	private void drawContact(Canvas g, int w, double mx, double my) {
		Ui.text(g, "‹ Contacts", 8, PhoneScreen.STATUS_H + 4, Ui.BLUE, 0.9F);
		MessagesApp.avatar(g, selected.name(), w / 2, 80, 30);
		Ui.centered(g, selected.name(), w / 2F, 118, Ui.text(), 1.4F);
		Ui.centered(g, prettyDim(selected.dimension()) + " • ping " + selected.ping() + " ms", w / 2F, 136, Ui.sub(), 0.7F);
		String[] labels = {"message", "teleport", "bring here"};
		int[] colors = {Ui.BLUE, Ui.PURPLE, Ui.TEAL};
		for (int i = 0; i < 3; i++) {
			int x = 14 + i * ((w - 28) / 3);
			int bw = (w - 28) / 3 - 6;
			Ui.round(g, x, 152, bw, 44, 10, Ui.in(mx, my, x, 152, bw, 44) ? Ui.mix(Ui.card(), colors[i], 0.15F) : Ui.card());
			Ui.circle(g, x + bw / 2, 166, 8, colors[i]);
			Ui.centered(g, labels[i], x + bw / 2F, 180, colors[i], 0.65F);
		}
		Ui.round(g, 14, 206, w - 28, 50, 10, Ui.card());
		Ui.text(g, "Teleports ask them first and wait", 22, 216, Ui.sub(), 0.65F);
		Ui.text(g, "5 seconds. Don't move!", 22, 226, Ui.sub(), 0.65F);
	}

	@Override
	public boolean click(double mx, double my, int button) {
		int w = PhoneScreen.W;
		if (selected != null) {
			if (my < PhoneScreen.STATUS_H + 16) return back();
			if (my >= 152 && my < 196) {
				int i = (int) ((mx - 14) / ((w - 28) / 3));
				PhoneState.click();
				if (i == 0) {
					MessagesApp m = phone.find(MessagesApp.class);
					phone.launch(m);
					m.openChat(selected.name());
				} else if (i == 1 || i == 2) {
					TeleportApp.send(i == 1 ? Net.TPA : Net.TPA_HERE, selected.name());
				}
			}
			return true;
		}
		int top = PhoneScreen.STATUS_H + 34 + 8;
		int idx = (int) ((my - top) / 34);
		if (my >= top && idx >= 0 && idx < PhoneState.roster.size()) {
			selected = PhoneState.roster.get(idx);
			PhoneState.click();
		}
		return true;
	}
}
