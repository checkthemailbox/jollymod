package dev.jolly.client.phone.apps;

import dev.jolly.client.phone.PhoneApp;
import dev.jolly.client.phone.PhoneScreen;
import dev.jolly.client.phone.PhoneSettings;
import dev.jolly.client.phone.PhoneState;
import dev.jolly.client.phone.Ui;
import dev.jolly.client.phone.Wallpapers;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import dev.jolly.client.phone.Canvas;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.util.Mth;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** iOS Settings: grouped rows with switches, sliders and sub pages. */
public class SettingsApp extends PhoneApp {
	private enum Page { MAIN, WALLPAPER, COLOR, ABOUT, DISPLAY, SOUNDS }

	/** A settings row. kind: toggle, slider, link, info. */
	private record Row(String label, int icon, String kind, Supplier<Object> value, Consumer<Object> set, Page link) {}

	private Page page = Page.MAIN;
	private double scroll;
	private int draggingSlider = -1;
	private final List<int[]> rowBoxes = new ArrayList<>(); // x, y, w, h, index
	private List<Row> rows = List.of();

	public SettingsApp() {
		super("Settings", "settings", 0xFF8E8E93);
	}

	private static PhoneSettings s() {
		return PhoneState.settings;
	}

	private static Row toggle(String label, int icon, Supplier<Object> get, Consumer<Object> set) {
		return new Row(label, icon, "toggle", get, set, null);
	}

	private static Row link(String label, int icon, Supplier<Object> value, Page page) {
		return new Row(label, icon, "link", value, null, page);
	}

	private static Row slider(String label, int icon, Supplier<Object> get, Consumer<Object> set) {
		return new Row(label, icon, "slider", get, set, null);
	}

	private static Row info(String label, Supplier<Object> value) {
		return new Row(label, 0, "info", value, null, null);
	}

	private static final Row GAP = new Row("", 0, "gap", () -> "", null, null);

	private List<Row> build() {
		return switch (page) {
			case MAIN -> List.of(
				toggle("Airplane Mode", Ui.ORANGE, () -> s().airplaneMode, v -> s().airplaneMode = (Boolean) v),
				new Row("Wi-Fi", Ui.BLUE, "info", SettingsApp::serverName, null, null),
				toggle("Notifications", Ui.RED, () -> s().notifications, v -> s().notifications = (Boolean) v),
				link("Sounds & Haptics", Ui.PINK, () -> "", Page.SOUNDS),
				toggle("Do Not Disturb", Ui.INDIGO, () -> s().doNotDisturb, v -> s().doNotDisturb = (Boolean) v),
				GAP,
				link("Display & Brightness", Ui.BLUE, () -> "", Page.DISPLAY),
				link("Wallpaper", Ui.TEAL, () -> Wallpapers.NAMES[Math.floorMod(s().wallpaper, Wallpapers.NAMES.length)], Page.WALLPAPER),
				link("Phone Color", 0xFFB4232F, () -> PhoneScreen.FRAME_NAMES[Math.floorMod(s().phoneColor, PhoneScreen.FRAME_NAMES.length)], Page.COLOR),
				toggle("Lock Screen", Ui.GRAY, () -> s().lockScreen, v -> s().lockScreen = (Boolean) v),
				toggle("Battery Percentage", Ui.GREEN, () -> s().batteryPercent, v -> s().batteryPercent = (Boolean) v),
				GAP,
				toggle("Show Pockets on HUD", 0xFFA2845E, () -> s().showPocketsHud, v -> s().showPocketsHud = (Boolean) v),
				link("General / About", Ui.GRAY, () -> "", Page.ABOUT));
			case DISPLAY -> List.of(
				toggle("Dark Mode", 0xFF1C1C1E, () -> s().darkMode, v -> s().darkMode = (Boolean) v),
				slider("Brightness", Ui.BLUE, () -> s().brightness, v -> s().brightness = Mth.clamp((Float) v, 0.3F, 1F)),
				slider("Phone Size", Ui.TEAL, () -> (s().phoneSize - 0.6F) / 0.6F, v -> s().phoneSize = 0.6F + 0.6F * (Float) v),
				toggle("24-Hour Time", Ui.ORANGE, () -> s().clock24h, v -> s().clock24h = (Boolean) v),
				toggle("Snow on Wallpaper", 0xFF7FB8FF, () -> s().snowOnWallpaper, v -> s().snowOnWallpaper = (Boolean) v));
			case SOUNDS -> List.of(
				toggle("Message Sounds", Ui.PINK, () -> s().sounds, v -> s().sounds = (Boolean) v),
				toggle("Keyboard Clicks", Ui.PURPLE, () -> s().haptics, v -> s().haptics = (Boolean) v));
			case ABOUT -> List.of(
				info("Name", () -> s().deviceName.isEmpty() ? PhoneState.myName() + "'s JollyPhone" : s().deviceName),
				info("Model", () -> "JollyPhone 17 Pro (Christmas Edition)"),
				info("Software", () -> "JollyOS " + FabricLoader.getInstance().getModContainer("jollymod").map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("?")),
				info("Minecraft", () -> SharedConstants.getCurrentVersion().name()),
				info("Server", SettingsApp::serverName),
				info("Players Online", () -> String.valueOf(PhoneState.roster.size())),
				info("Photos", () -> screenshotCount() + " screenshots"),
				info("Browser Engine", () -> BrowserApp.AVAILABLE ? "Chromium (MCEF Modern)" : "Not installed"),
				info("Battery", () -> Math.round(PhoneState.battery * 100) + "%"));
			default -> List.of();
		};
	}

	private static String serverName() {
		ServerData d = Minecraft.getInstance().getCurrentServer();
		if (d != null) return d.name;
		return Minecraft.getInstance().hasSingleplayerServer() ? "Singleplayer" : "Not connected";
	}

	private static int screenshotCount() {
		File[] f = new File(Minecraft.getInstance().gameDirectory, "screenshots").listFiles((dir, n) -> n.endsWith(".png"));
		return f == null ? 0 : f.length;
	}

	@Override
	public boolean back() {
		if (page == Page.MAIN) return false;
		page = Page.MAIN;
		scroll = 0;
		return true;
	}

	@Override
	public void draw(Canvas g, int w, int h, double mx, double my, float delta) {
		String title = switch (page) {
			case MAIN -> "Settings";
			case WALLPAPER -> "Wallpaper";
			case COLOR -> "Phone Color";
			case ABOUT -> "About";
			case DISPLAY -> "Display";
			case SOUNDS -> "Sounds & Haptics";
		};
		int top = header(g, w, title, page == Page.MAIN ? null : "Settings");
		g.enableScissor(0, top, w, h - 12);
		int y = top - (int) scroll;
		rowBoxes.clear();
		if (page == Page.MAIN) {
			// account card
			Ui.round(g, 8, y, w - 16, 46, 12, Ui.card());
			MessagesApp.avatar(g, PhoneState.myName(), 30, y + 23, 15);
			Ui.text(g, PhoneState.myName(), 52, y + 12, Ui.text(), 1F);
			Ui.text(g, "JollyID, Presents & Snow", 52, y + 26, Ui.sub(), 0.7F);
			y += 56;
		}
		if (page == Page.WALLPAPER) {
			drawWallpapers(g, w, y, mx, my);
		} else if (page == Page.COLOR) {
			drawColors(g, w, y, mx, my);
		} else {
			rows = build();
			int groupStart = y;
			for (int i = 0; i < rows.size(); i++) {
				Row r = rows.get(i);
				if (r.kind.equals("gap")) {
					y += 12;
					continue;
				}
				boolean first = i == 0 || rows.get(i - 1).kind.equals("gap");
				boolean last = i == rows.size() - 1 || rows.get(i + 1).kind.equals("gap");
				int rh = r.kind.equals("slider") ? 36 : 26;
				if (first) {
					// one rounded card per group, so no row paints over its neighbour
					int gh = 0;
					for (int j = i; j < rows.size() && !rows.get(j).kind.equals("gap"); j++) gh += rows.get(j).kind.equals("slider") ? 36 : 26;
					Ui.round(g, 8, y, w - 16, gh, 10, Ui.card());
				}
				int tx = 16;
				if (r.icon != 0) {
					Ui.round(g, 14, y + 5, 16, 16, 4, r.icon);
					tx = 36;
				}
				Ui.text(g, r.label, tx, y + 9, Ui.text(), 0.85F);
				switch (r.kind) {
					case "toggle" -> Ui.toggle(g, w - 40, y + 6, (Boolean) r.value.get());
					case "link" -> {
						String v = String.valueOf(r.value.get());
						Ui.text(g, "›", w - 20, y + 7, Ui.sub(), 1.1F);
						Ui.text(g, Ui.ellipsize(v, 70, 0.75F), w - 26 - Ui.width(Ui.ellipsize(v, 70, 0.75F), 0.75F), y + 10, Ui.sub(), 0.75F);
					}
					case "info" -> {
						String v = Ui.ellipsize(String.valueOf(r.value.get()), w - 110, 0.75F);
						Ui.text(g, v, w - 16 - Ui.width(v, 0.75F), y + 10, Ui.sub(), 0.75F);
					}
					case "slider" -> {
						float v = Mth.clamp((Float) r.value.get(), 0, 1);
						int sx = 36, sw = w - 60;
						Ui.round(g, sx, y + 24, sw, 4, 2, Ui.sep());
						Ui.round(g, sx, y + 24, (int) (sw * v), 4, 2, Ui.BLUE);
						Ui.circle(g, sx + (int) (sw * v), y + 26, 6, 0xFFFFFFFF);
					}
					default -> {}
				}
				if (!last) g.fill(tx, y + rh - 1, w - 8, y + rh, Ui.sep());
				rowBoxes.add(new int[]{8, y, w - 16, rh, i});
				y += rh;
			}
			if (page == Page.MAIN) Ui.centered(g, "❄ Merry Christmas from Jolly Mod ❄", w / 2F, y + 14, Ui.sub(), 0.65F);
		}
		g.disableScissor();
	}

	private void drawWallpapers(Canvas g, int w, int y, double mx, double my) {
		int tw = (w - 36) / 3, th = (int) (tw * 2.1);
		for (int i = 0; i < Wallpapers.NAMES.length; i++) {
			int x = 12 + (i % 3) * (tw + 6), ty = y + (i / 3) * (th + 20);
			g.enableScissor(x, ty, x + tw, ty + th);
			g.pose().pushMatrix();
			g.pose().translate(x, ty);
			g.pose().scale(tw / (float) PhoneScreen.W, th / (float) PhoneScreen.H);
			Wallpapers.draw(g, i, PhoneScreen.W, PhoneScreen.H, System.currentTimeMillis() / 50F);
			g.pose().popMatrix();
			g.disableScissor();
			if (i == s().wallpaper) {
				g.fill(x - 2, ty - 2, x + tw + 2, ty, Ui.BLUE);
				g.fill(x - 2, ty + th, x + tw + 2, ty + th + 2, Ui.BLUE);
				g.fill(x - 2, ty, x, ty + th, Ui.BLUE);
				g.fill(x + tw, ty, x + tw + 2, ty + th, Ui.BLUE);
			}
			Ui.centered(g, Wallpapers.NAMES[i], x + tw / 2F, ty + th + 5, Ui.text(), 0.6F);
			rowBoxes.add(new int[]{x, ty, tw, th, i});
		}
	}

	private void drawColors(Canvas g, int w, int y, double mx, double my) {
		for (int i = 0; i < PhoneScreen.FRAME_COLORS.length; i++) {
			int x = 20 + (i % 3) * ((w - 40) / 3), ty = y + 10 + (i / 3) * 80;
			int cx = x + (w - 40) / 6;
			Ui.round(g, cx - 16, ty, 32, 56, 8, PhoneScreen.FRAME_COLORS[i]);
			Ui.round(g, cx - 13, ty + 3, 26, 50, 6, 0xFF111114);
			if (i == s().phoneColor) Ui.circle(g, cx, ty + 66, 3, Ui.BLUE);
			Ui.centered(g, PhoneScreen.FRAME_NAMES[i], cx, ty + 60, Ui.text(), 0.55F);
			rowBoxes.add(new int[]{cx - 20, ty, 40, 70, i});
		}
	}

	@Override
	public boolean click(double mx, double my, int button) {
		if (page != Page.MAIN && my < PhoneScreen.STATUS_H + 14) return back();
		for (int[] b : rowBoxes) {
			if (!Ui.in(mx, my, b[0], b[1], b[2], b[3])) continue;
			PhoneState.click();
			if (page == Page.WALLPAPER) { s().wallpaper = b[4]; s().save(); return true; }
			if (page == Page.COLOR) { s().phoneColor = b[4]; s().save(); return true; }
			Row r = rows.get(b[4]);
			switch (r.kind) {
				case "toggle" -> r.set.accept(!(Boolean) r.value.get());
				case "link" -> { page = r.link; scroll = 0; }
				case "slider" -> { draggingSlider = b[4]; setSlider(r, mx); }
				default -> {}
			}
			s().save();
			return true;
		}
		return true;
	}

	private void setSlider(Row r, double mx) {
		int sx = 36, sw = PhoneScreen.W - 60;
		r.set.accept((float) Mth.clamp((mx - sx) / sw, 0, 1));
	}

	@Override
	public boolean drag(double mx, double my, double dx, double dy) {
		if (draggingSlider >= 0 && draggingSlider < rows.size()) setSlider(rows.get(draggingSlider), mx);
		else scroll = Math.max(0, scroll - dy);
		return true;
	}

	@Override
	public boolean release(double mx, double my, int button) {
		if (draggingSlider >= 0) s().save();
		draggingSlider = -1;
		return true;
	}

	@Override
	public boolean scroll(double mx, double my, double amount) {
		scroll = Math.max(0, Math.min(400, scroll - amount * 18));
		return true;
	}
}
