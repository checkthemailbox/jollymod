package dev.jolly.client.phone.apps;

import dev.jolly.client.phone.PhoneApp;
import dev.jolly.client.phone.Ui;
import net.minecraft.client.Minecraft;
import dev.jolly.client.phone.Canvas;
import net.minecraft.world.entity.player.Player;

/** Compass + coordinates + a radar of players you can currently see. */
public class MapsApp extends PhoneApp {
	public MapsApp() {
		super("Maps", "maps", 0xFF34C759);
	}

	@Override
	public void draw(Canvas g, int w, int h, double mx, double my, float delta) {
		Minecraft mc = Minecraft.getInstance();
		Player me = mc.player;
		if (me == null || mc.level == null) return;
		int y = header(g, w, "Maps", null);
		Ui.round(g, 10, y, w - 20, 46, 12, Ui.card());
		Ui.text(g, "YOU ARE AT", 18, y + 7, Ui.sub(), 0.6F);
		Ui.text(g, me.getBlockX() + ", " + me.getBlockY() + ", " + me.getBlockZ(), 18, y + 19, Ui.text(), 1.2F);
		String dim = PeopleApp.prettyDim(mc.level.dimension().identifier().getPath());
		Ui.text(g, dim, w - 18 - Ui.width(dim, 0.7F), y + 8, Ui.sub(), 0.7F);

		int cx = w / 2, cy = y + 140, r = 80;
		Ui.circle(g, cx, cy, r, Ui.dark() ? 0xFF1E2B1E : 0xFFDDEFD5);
		Ui.circle(g, cx, cy, r - 1, Ui.dark() ? 0xFF243A24 : 0xFFE9F6E2);
		float yaw = me.getYRot(delta);
		String[] dirs = {"S", "W", "N", "E"};
		for (int i = 0; i < 4; i++) {
			double a = Math.toRadians(i * 90 - yaw) + Math.PI;
			Ui.centered(g, dirs[i], cx + (float) Math.sin(a) * (r - 10), cy - (float) Math.cos(a) * (r - 10) - 4, i == 2 ? Ui.RED : Ui.text(), 0.9F);
		}
		for (Player other : mc.level.players()) {
			if (other == me) continue;
			double dx = other.getX() - me.getX(), dz = other.getZ() - me.getZ();
			double dist = Math.sqrt(dx * dx + dz * dz);
			double ang = Math.atan2(dz, dx) - Math.toRadians(yaw + 90);
			double rr = Math.min(r - 18, dist);
			int px = cx + (int) (Math.sin(-ang) * rr), py = cy - (int) (Math.cos(-ang) * rr);
			MessagesApp.avatar(g, other.getGameProfile().name(), px, py, 5);
			Ui.centered(g, other.getGameProfile().name() + " " + Math.round(dist) + "m", px, py + 7, Ui.text(), 0.5F);
		}
		// me: arrow pointing up (the way you face)
		for (int i = 0; i < 7; i++) g.fill(cx - i / 2, cy - 4 + i, cx + i / 2 + 1, cy - 3 + i, Ui.BLUE);
		Ui.text(g, "Facing " + facing(yaw), 14, cy + r + 8, Ui.sub(), 0.75F);
	}

	private static String facing(float yaw) {
		String[] n = {"South", "South-West", "West", "North-West", "North", "North-East", "East", "South-East"};
		return n[Math.floorMod(Math.round(yaw / 45F), 8)];
	}
}
