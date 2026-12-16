package dev.jolly.client.phone.apps;

import dev.jolly.client.phone.PhoneApp;
import dev.jolly.client.phone.PhoneScreen;
import dev.jolly.client.phone.PhoneState;
import dev.jolly.client.phone.Ui;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import dev.jolly.client.phone.Canvas;

/** Phone front-end for /tpa, /tpahere, /tpaccept, /tpdeny, /tpacancel. */
public class TeleportApp extends PhoneApp {
	public TeleportApp() {
		super("Teleport", "teleport", Ui.PURPLE);
	}

	@Override
	public int badge() {
		return PhoneState.pendingTpaFrom != null ? 1 : 0;
	}

	public static void send(int action, String target) {
		if (ClientPlayNetworking.canSend(Net.TpaC2S.TYPE)) ClientPlayNetworking.send(new Net.TpaC2S(action, target));
		if (action == Net.TPA_ACCEPT || action == Net.TPA_DENY) PhoneState.pendingTpaFrom = null;
		String what = switch (action) {
			case Net.TPA -> "Asked " + target + " if you can teleport to them";
			case Net.TPA_HERE -> "Asked " + target + " to teleport to you";
			case Net.TPA_ACCEPT -> "Accepted - hold still for 5 seconds";
			case Net.TPA_DENY -> "Declined";
			default -> "Cancelled";
		};
		PhoneState.notify("Teleport", "Teleport", what);
	}

	@Override
	public void draw(Canvas g, int w, int h, double mx, double my, float delta) {
		int y = header(g, w, "Teleport", null);
		if (PhoneState.pendingTpaFrom != null) {
			Ui.round(g, 10, y, w - 20, 84, 14, Ui.mix(Ui.card(), Ui.PURPLE, 0.2F));
			MessagesApp.avatar(g, PhoneState.pendingTpaFrom, 32, y + 24, 14);
			Ui.text(g, PhoneState.pendingTpaFrom, 52, y + 12, Ui.text(), 1F);
			Ui.text(g, PhoneState.pendingTpaHere ? "wants you to come to them" : "wants to teleport to you", 52, y + 25, Ui.sub(), 0.7F);
			Ui.round(g, 18, y + 48, (w - 46) / 2, 26, 13, Ui.RED);
			Ui.centered(g, "Decline", 18 + (w - 46) / 4F, y + 57, 0xFFFFFFFF, 0.85F);
			Ui.round(g, 28 + (w - 46) / 2, y + 48, (w - 46) / 2, 26, 13, Ui.GREEN);
			Ui.centered(g, "Accept", 28 + (w - 46) * 3 / 4F, y + 57, 0xFFFFFFFF, 0.85F);
			y += 94;
		}
		Ui.text(g, "PLAYERS", 14, y, Ui.sub(), 0.65F);
		y += 10;
		for (Net.RosterEntry e : PhoneState.roster) {
			if (e.name().equals(PhoneState.myName())) continue;
			Ui.round(g, 10, y, w - 20, 30, 9, Ui.card());
			MessagesApp.avatar(g, e.name(), 26, y + 15, 9);
			Ui.text(g, Ui.ellipsize(e.name(), 70, 0.8F), 40, y + 11, Ui.text(), 0.8F);
			Ui.round(g, w - 98, y + 6, 40, 18, 9, Ui.PURPLE);
			Ui.centered(g, "Go to", w - 78, y + 11, 0xFFFFFFFF, 0.65F);
			Ui.round(g, w - 54, y + 6, 40, 18, 9, Ui.TEAL);
			Ui.centered(g, "Bring", w - 34, y + 11, 0xFFFFFFFF, 0.65F);
			y += 34;
		}
		if (PhoneState.roster.size() <= 1) Ui.centered(g, "Nobody else is online", w / 2F, y + 10, Ui.sub(), 0.75F);
		Ui.round(g, 10, h - 44, w - 20, 24, 12, Ui.card());
		Ui.centered(g, "Cancel my requests", w / 2F, h - 36, Ui.RED, 0.8F);
	}

	@Override
	public boolean click(double mx, double my, int button) {
		int w = PhoneScreen.W, h = PhoneScreen.H;
		int y = PhoneScreen.STATUS_H + 34;
		PhoneState.click();
		if (PhoneState.pendingTpaFrom != null) {
			if (my >= y + 48 && my < y + 74) {
				send(mx < w / 2 ? Net.TPA_DENY : Net.TPA_ACCEPT, PhoneState.pendingTpaFrom);
				return true;
			}
			y += 94;
		}
		y += 10;
		for (Net.RosterEntry e : PhoneState.roster) {
			if (e.name().equals(PhoneState.myName())) continue;
			if (my >= y + 6 && my < y + 24) {
				if (Ui.in(mx, my, w - 98, y + 6, 40, 18)) send(Net.TPA, e.name());
				else if (Ui.in(mx, my, w - 54, y + 6, 40, 18)) send(Net.TPA_HERE, e.name());
			}
			y += 34;
		}
		if (my >= h - 44 && my < h - 20) send(Net.TPA_CANCEL, "");
		return true;
	}
}
