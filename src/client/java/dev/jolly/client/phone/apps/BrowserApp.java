package dev.jolly.client.phone.apps;

import dev.jolly.client.phone.PhoneApp;
import dev.jolly.client.phone.PhoneScreen;
import dev.jolly.client.phone.PhoneState;
import dev.jolly.client.phone.TextField;
import dev.jolly.client.phone.Ui;
import dev.jolly.client.phone.web.McefWebView;
import dev.jolly.client.phone.web.WebView;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import dev.jolly.client.phone.Canvas;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import org.jetbrains.annotations.Nullable;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * A real Chromium browser inside the phone (Google by default) - pages never open outside the game.
 * Uses MCEF Modern; the first launch downloads Chromium once (shown as a progress bar).
 */
public class BrowserApp extends PhoneApp {
	public static final boolean AVAILABLE = FabricLoader.getInstance().isModLoaded("mcef-modern");
	private static @Nullable WebView web;
	private static long lastUsed;
	private static int pixelW, pixelH;

	private final TextField address = new TextField("Search Google or type a URL", 512);
	private boolean pageFocus, bookmarks;

	public BrowserApp() {
		super("Browser", "browser", 0xFF1E90FF);
	}

	private static final int TOP = PhoneScreen.STATUS_H, BAR = 64;

	/** Called every client tick: frees Chromium a minute after the phone was put away. */
	public static void clientTick(boolean phoneOpen) {
		if (phoneOpen) lastUsed = System.currentTimeMillis();
		else if (web != null && System.currentTimeMillis() - lastUsed > 60_000) {
			web.close();
			web = null;
		}
	}

	public static void shutdown() {
		if (web != null) web.close();
		web = null;
	}

	@Override
	public boolean lightStatusBar() {
		return Ui.dark();
	}

	@Override
	public void open() {
		lastUsed = System.currentTimeMillis();
		if (AVAILABLE) McefWebView.status(); // kick off the one-time Chromium download early
	}

	@Override
	public void close() {
		if (web != null) web.focus(false);
		pageFocus = false;
		address.focused = false;
	}

	@Override
	public void tick() {
		lastUsed = System.currentTimeMillis();
		if (AVAILABLE && web == null && !PhoneState.settings.airplaneMode && McefWebView.status() == null) {
			web = McefWebView.create(PhoneState.settings.homepage);
			pixelW = pixelH = 0;
		}
		if (web != null && !address.focused) address.set(web.url() == null ? "" : web.url());
	}

	public static String toUrl(String input) {
		String s = input.strip();
		if (s.isEmpty()) return PhoneState.settings.homepage;
		if (s.matches("(?i)^[a-z]+://.*")) return s;
		if (!s.contains(" ") && s.contains(".") && !s.endsWith(".")) return "https://" + s;
		return "https://www.google.com/search?q=" + URLEncoder.encode(s, StandardCharsets.UTF_8);
	}

	@Override
	public void drawGpu(GuiGraphicsExtractor g, int w, int h) {
		if (web != null) web.draw(g, 0, TOP, w, h - TOP - BAR);
	}

	@Override
	public void draw(Canvas g, int w, int h, double mx, double my, float delta) {
		int pageH = h - TOP - BAR;
		g.fill(0, 0, w, h, Ui.dark() ? 0xFF1C1C1E : 0xFFF9F9F9);
		if (!AVAILABLE) {
			info(g, w, "Browser needs Chromium", List.of("Add the mod \"MCEF Modern\" (mcef-modern)", "to your mods folder, then restart.", "", "It runs a real Chrome engine inside", "Minecraft so Google works in-game."));
		} else if (PhoneState.settings.airplaneMode) {
			info(g, w, "You're offline", List.of("Turn off Airplane Mode in Settings."));
		} else if (web == null) {
			String st = McefWebView.status();
			info(g, w, "Setting up Chromium", List.of(st == null ? "Opening..." : st, "", "This only happens the first time."));
			float pct = parsePct(st);
			Ui.round(g, 30, 200, w - 60, 4, 2, Ui.sep());
			Ui.round(g, 30, 200, (int) ((w - 60) * pct), 4, 2, Ui.BLUE);
		} else {
			PhoneScreen phone = this.phone;
			double gs = Minecraft.getInstance().getWindow().getGuiScale() * phone.guiScale();
			int pw = (int) Math.round(w * gs), ph = (int) Math.round(pageH * gs);
			if (pw != pixelW || ph != pixelH) {
				pixelW = pw;
				pixelH = ph;
				web.resize(pw, ph);
			}
			g.fill(0, TOP, w, TOP + pageH, 0xFFFFFFFF);
			Ui.centered(g, "Loading...", w / 2F, TOP + pageH / 2F, Ui.GRAY, 0.9F); // the page covers this once drawn (drawGpu)
		}

		// Safari-style bottom bar
		int by = h - BAR;
		g.fill(0, by, w, h, Ui.alpha(Ui.card(), 0.97F));
		g.fill(0, by, w, by + 1, Ui.sep());
		address.draw(g, 8, by + 6, w - 16, 22, Ui.dark() ? 0xFF2C2C2E : 0xFFE3E3E8, Ui.text());
		if (web != null && web.loading()) {
			float t = (System.currentTimeMillis() % 1200) / 1200F;
			g.fill(8 + (int) ((w - 40) * t), by + 27, 8 + (int) ((w - 40) * t) + 24, by + 28, Ui.BLUE);
		}
		String[] icons = {"back", "forward", "home", "star", "reload"};
		boolean[] enabled = {web != null && web.canGoBack(), web != null && web.canGoForward(), true, true, web != null};
		for (int i = 0; i < icons.length; i++) {
			int cx = w * (2 * i + 1) / 10;
			boolean hover = Ui.in(mx, my, cx - 14, by + 32, 28, 20);
			int col = !enabled[i] ? Ui.alpha(Ui.BLUE, 0.35F) : hover ? Ui.mix(Ui.BLUE, 0xFFFFFFFF, 0.3F) : Ui.BLUE;
			Ui.symbol(g, icons[i], cx, by + 42, 12, col);
		}
		if (bookmarks) drawBookmarks(g, w, h, mx, my);
	}

	private static float parsePct(@Nullable String st) {
		if (st == null || !st.endsWith("%")) return 0.05F;
		try {
			return Float.parseFloat(st.substring(st.lastIndexOf(' ') + 1, st.length() - 1)) / 100F;
		} catch (NumberFormatException e) {
			return 0.05F;
		}
	}

	private void info(Canvas g, int w, String title, List<String> lines) {
		Ui.circle(g, w / 2, 120, 26, 0xFF1E90FF);
		Ui.glyph(g, "browser", w / 2 - 26, 94, 52);
		Ui.centered(g, title, w / 2F, 160, Ui.text(), 1.1F);
		int y = 176;
		for (String l : lines) {
			Ui.centered(g, l, w / 2F, y, Ui.sub(), 0.7F);
			y += 9;
		}
	}

	private void drawBookmarks(Canvas g, int w, int h, double mx, double my) {
		List<String> list = PhoneState.settings.bookmarks;
		int sheetH = 50 + list.size() * 24;
		int y0 = h - BAR - sheetH;
		Ui.round(g, 6, y0, w - 12, sheetH, 14, Ui.card());
		Ui.text(g, "Bookmarks", 16, y0 + 10, Ui.text(), 1F);
		String add = "+ Add this page";
		Ui.text(g, add, w - 16 - Ui.width(add, 0.75F), y0 + 12, Ui.BLUE, 0.75F);
		int y = y0 + 30;
		for (String b : list) {
			if (Ui.in(mx, my, 6, y, w - 12, 24)) g.fill(6, y, w - 6, y + 24, Ui.alpha(Ui.sep(), 0.6F));
			Ui.text(g, "★", 16, y + 7, Ui.ORANGE, 0.9F);
			Ui.text(g, Ui.ellipsize(b.replaceFirst("^https?://(www\\.)?", ""), w - 60, 0.8F), 30, y + 8, Ui.text(), 0.8F);
			Ui.text(g, "×", w - 24, y + 7, Ui.GRAY, 0.9F);
			y += 24;
		}
	}

	private int[] toPage(double mx, double my) {
		int pageH = PhoneScreen.H - TOP - BAR;
		return new int[]{(int) (mx / PhoneScreen.W * pixelW), (int) ((my - TOP) / pageH * pixelH)};
	}

	private boolean onPage(double mx, double my) {
		return my >= TOP && my < PhoneScreen.H - BAR && mx >= 0 && mx < PhoneScreen.W;
	}

	private void go(String input) {
		if (web != null) web.load(toUrl(input));
		address.focused = false;
		pageFocus = true;
		if (web != null) web.focus(true);
	}

	@Override
	public boolean click(double mx, double my, int button) {
		int w = PhoneScreen.W, h = PhoneScreen.H, by = h - BAR;
		if (bookmarks) {
			List<String> list = PhoneState.settings.bookmarks;
			int y0 = h - BAR - (50 + list.size() * 24);
			if (Ui.in(mx, my, w / 2, y0, w / 2, 26) && web != null && !list.contains(web.url())) {
				list.add(web.url());
				PhoneState.settings.save();
				return true;
			}
			int idx = (int) ((my - (y0 + 30)) / 24);
			if (my >= y0 + 30 && idx >= 0 && idx < list.size()) {
				if (mx > w - 34) list.remove(idx);
				else go(list.get(idx));
				PhoneState.settings.save();
			}
			bookmarks = false;
			return true;
		}
		if (Ui.in(mx, my, 8, by + 6, w - 16, 22)) {
			address.focused = true;
			address.cursor = address.text.length();
			pageFocus = false;
			if (web != null) web.focus(false);
			return true;
		}
		if (my >= by + 30) {
			int i = (int) (mx / (w / 5F));
			PhoneState.click();
			if (web != null || i == 3) switch (i) {
				case 0 -> web.back();
				case 1 -> web.forward();
				case 2 -> go(PhoneState.settings.homepage);
				case 3 -> bookmarks = true;
				case 4 -> web.reload();
				default -> {}
			}
			return true;
		}
		address.focused = false;
		if (web != null && onPage(mx, my)) {
			pageFocus = true;
			web.focus(true);
			int[] p = toPage(mx, my);
			web.mouseDown(p[0], p[1], button, false);
		}
		return true;
	}

	@Override
	public boolean release(double mx, double my, int button) {
		if (web != null && onPage(mx, my)) {
			int[] p = toPage(mx, my);
			web.mouseUp(p[0], p[1], button);
		}
		return true;
	}

	@Override
	public void mouseMoved(double mx, double my) {
		if (web != null && onPage(mx, my)) {
			int[] p = toPage(mx, my);
			web.mouseMove(p[0], p[1]);
		}
	}

	@Override
	public boolean drag(double mx, double my, double dx, double dy) {
		mouseMoved(mx, my);
		return true;
	}

	@Override
	public boolean scroll(double mx, double my, double amount) {
		if (web != null && onPage(mx, my)) {
			int[] p = toPage(mx, my);
			web.scroll(p[0], p[1], amount);
		}
		return true;
	}

	@Override
	public boolean key(KeyEvent e) {
		if (address.focused) {
			if (e.isConfirmation()) { go(address.text); return true; }
			if (e.isEscape()) { address.focused = false; return true; }
			return address.keyPressed(e);
		}
		if (bookmarks && e.isEscape()) { bookmarks = false; return true; }
		if (web != null && pageFocus && !e.isEscape()) {
			web.key(e, true);
			return true;
		}
		return false;
	}

	@Override
	public boolean keyReleased(KeyEvent e) {
		if (web != null && pageFocus && !address.focused) web.key(e, false);
		return true;
	}

	@Override
	public boolean charTyped(CharacterEvent e) {
		if (address.focused) return address.charTyped(e);
		if (web != null && pageFocus) {
			web.character(e);
			return true;
		}
		return false;
	}
}
