package dev.jolly.client.phone;

import dev.jolly.client.JollyModClient;
import dev.jolly.client.phone.apps.BrowserApp;
import dev.jolly.client.phone.apps.CalculatorApp;
import dev.jolly.client.phone.apps.CameraApp;
import dev.jolly.client.phone.apps.ClockApp;
import dev.jolly.client.phone.apps.MapsApp;
import dev.jolly.client.phone.apps.MessagesApp;
import dev.jolly.client.phone.apps.NotesApp;
import dev.jolly.client.phone.apps.PeopleApp;
import dev.jolly.client.phone.apps.PhotosApp;
import dev.jolly.client.phone.apps.SantaApp;
import dev.jolly.client.phone.apps.SettingsApp;
import dev.jolly.client.phone.apps.TeleportApp;
import dev.jolly.client.phone.apps.WeatherApp;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * The JollyPhone: an iPhone-style phone drawn over the game. Open/close it with the phone key (default J).
 * Everything inside is drawn in "phone pixels" (W x H) and scaled to fit the window.
 */
public class PhoneScreen extends Screen {
	public static final int W = 200, H = 420, BEZEL = 7, STATUS_H = 20;
	private static final int FRAME_R = 36, SCREEN_R = 30;
	public static final int[] FRAME_COLORS = {0xFF9E1B32, 0xFFD9D9DE, 0xFF2C2C30, 0xFFE3C58A, 0xFF1F5C3A, 0xFF5B7DB1};
	public static final String[] FRAME_NAMES = {"Christmas Red", "Silver", "Midnight", "Gold", "Pine Green", "Frost Blue"};

	private static PhoneScreen lastScreen;
	public final List<PhoneApp> grid, dock;
	private @Nullable PhoneApp app;
	private boolean locked;
	private long openedAt = System.currentTimeMillis(), closingAt = -1, appOpenedAt;
	/** The first picture takes long to draw; the phone comes out after it. */
	private boolean drawn;
	private float scale = 1;
	private int left, top;
	private double pressX = -1, pressY = -1;
	private long unlockAnimAt = -1;
	private final PhoneHands hands = new PhoneHands();
	/** The icon you clicked: it opens when the finger gets there. */
	private @Nullable PhoneApp tapped;
	private long tappedAt;
	private static final CanvasTexture TEX = new CanvasTexture("phone_screen");
	private static final java.awt.geom.Area SCREEN_CORNERS = new java.awt.geom.Area(new java.awt.Rectangle(0, 0, W, H));
	static { SCREEN_CORNERS.subtract(new java.awt.geom.Area(new java.awt.geom.RoundRectangle2D.Float(0, 0, W, H, SCREEN_R * 2, SCREEN_R * 2))); }
	private static final CanvasTexture FRAME_TEX = new CanvasTexture("phone_frame");
	private static float frameKeyPpu = -1;
	private static int frameKeyColor = -1;
	/** Room around the frame for the shadow and side buttons, in phone units. */
	private static final int PAD = 6;

	public PhoneScreen() {
		super(Component.literal("JollyPhone"));
		List<PhoneApp> apps = new java.util.ArrayList<>(List.of(new PeopleApp(), new TeleportApp(), new SantaApp(), new WeatherApp(), new ClockApp(), new MapsApp(),
			new PhotosApp(), new CalculatorApp(), new NotesApp(), new dev.jolly.client.phone.apps.JabbaApp(), new dev.jolly.client.phone.apps.JabbaCamApp(), new dev.jolly.client.phone.apps.JabbaBagApp(), new dev.jolly.client.phone.apps.RaceApp(), new dev.jolly.client.phone.apps.EatsApp(), new dev.jolly.client.phone.apps.RoadsideApp()));
		var level = Minecraft.getInstance().level;
		if (level != null && dev.jolly.feature.Rides.from(level)) apps.add(0, new dev.jolly.client.phone.apps.RideApp());
		if (level != null && dev.jolly.feature.City.in(level)) apps.add(0, new dev.jolly.client.phone.apps.CityLifeApp());
		if (dev.jolly.feature.Alpha.in(level)) apps.add(0, new dev.jolly.client.phone.apps.HomeApp());
		grid = List.copyOf(apps);
		dock = List.of(new MessagesApp(), new BrowserApp(), new CameraApp(), new SettingsApp());
		grid.forEach(a -> a.attach(this));
		dock.forEach(a -> a.attach(this));
		locked = PhoneState.settings.lockScreen;
	}

	/** At the start of the game. */
	public static void register() {
		net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry.register(ctx -> new PhoneHands.Renderer());
	}

	/** Reopens on the app you left, like a real phone. */
	public static PhoneScreen open() {
		PhoneScreen s = new PhoneScreen();
		if (lastScreen != null && lastScreen.app != null) {
			for (PhoneApp a : s.all()) if (a.name.equals(lastScreen.app.name)) s.app = a;
		}
		return s;
	}

	public List<PhoneApp> all() {
		return java.util.stream.Stream.concat(grid.stream(), dock.stream()).toList();
	}

	public <T extends PhoneApp> T find(Class<T> type) {
		for (PhoneApp a : all()) if (type.isInstance(a)) return type.cast(a);
		throw new IllegalArgumentException(type.getName());
	}

	public @Nullable PhoneApp current() {
		return app;
	}

	public void launch(PhoneApp a) {
		if (app != null) app.close();
		app = a;
		appOpenedAt = System.currentTimeMillis();
		PhoneState.click();
		a.open();
	}

	public void goHome() {
		if (app != null) app.close();
		app = null;
		appOpenedAt = System.currentTimeMillis();
	}

	@Override
	protected void init() {
		// 26.3 input runs on SDL: typed characters only arrive while text input is started
		Minecraft.getInstance().textInputManager().startTextInput(this);
		dev.jolly.client.VrPlayers.hold(this);
		if (ClientPlayNetworking.canSend(Net.PhoneStateC2S.TYPE)) ClientPlayNetworking.send(new Net.PhoneStateC2S(true));
		if (app != null && !locked) app.open();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	public void closePhone() {
		if (closingAt < 0) closingAt = System.currentTimeMillis();
	}

	@Override
	public void tick() {
		PhoneState.tick(true, app instanceof BrowserApp);
		if (app != null && !locked) app.tick();
		if (closingAt > 0 && System.currentTimeMillis() - closingAt > PhoneHands.AWAY) Minecraft.getInstance().gui.setScreen(null);
	}

	// ---------------------------------------------------------------- layout

	private void layout() {
		int totalH = H + BEZEL * 2;
		scale = (height * 0.9F / totalH) * PhoneState.settings.phoneSize;
		scale = Math.max(0.4F, Math.min(scale, (height - 4F) / totalH));
		// held up in both hands: centred, resting just above the bottom of the view
		left = Math.round((width - (W + BEZEL * 2) * scale) / 2);
		top = Math.round(height - totalH * scale - height * 0.03F);
		long now = System.currentTimeMillis();
		if (!drawn) openedAt = now;
		hands.frame(width, height, left + (W / 2F + BEZEL) * scale, top + totalH * scale / 2, totalH * scale, (now - openedAt) / 1000F, closingAt > 0 ? (now - closingAt) / 1000F : -1);
	}

	/** Mouse in phone-screen pixels. */
	private double px(double mx) { return (mx - left) / scale - BEZEL; }
	private double py(double my) { return (my - top) / scale - BEZEL; }
	public float guiScale() { return scale; }
	/** Top-left of the phone screen in GUI coordinates (for the browser texture). */
	public int screenLeft() { return Math.round(left + BEZEL * scale); }
	public int screenTop() { return Math.round(top + BEZEL * scale); }

	// ---------------------------------------------------------------- drawing

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		// no dimming: you can still see the world while texting
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		layout();
		if (tapped != null && System.currentTimeMillis() - tappedAt >= PhoneHands.TOUCH) {
			PhoneApp a = tapped;
			tapped = null;
			launch(a);
		}
		double mx = px(mouseX), my = py(mouseY);
		float gs = (float) Minecraft.getInstance().getWindow().getGuiScale();
		int fw = W + BEZEL * 2, fh = H + BEZEL * 2;
		float ppu = scale * gs;
		int frameColor = Math.floorMod(PhoneState.settings.phoneColor, FRAME_COLORS.length);
		// the frame only changes with size or colour, so it is drawn once into its own texture
		if (ppu != frameKeyPpu || frameColor != frameKeyColor) {
			frameKeyPpu = ppu;
			frameKeyColor = frameColor;
			Canvas f = FRAME_TEX.begin(fw + PAD * 2, fh + PAD * 2, ppu);
			f.translate(PAD, PAD);
			drawFrame(f, fw, fh);
			FRAME_TEX.end();
		}
		// no rounded clip here (it forces every fill onto Java2D's slow path): the frame, drawn on top, has the rounded hole
		Canvas c = TEX.begin(W, H, ppu);
		c.fill(0, 0, W, H, 0xFF000000);
		if (locked) drawLock(c, mx, my, delta);
		else if (app == null) drawHome(c, mx, my, delta);
		else drawApp(c, mx, my, delta);
		drawStatusBar(c);
		drawIsland(c);
		boolean lightBar = locked || app == null || app.lightStatusBar();
		Ui.round(c, W / 2F - 34, H - 7.5F, 68, 3.5F, 1.75F, lightBar ? 0xFFFFFFFF : 0xFF000000);
		float b = Mth.clamp(PhoneState.settings.brightness, 0.3F, 1F);
		if (b < 1F) c.fill(0, 0, W, H, Ui.alpha(0xFF000000, (1 - b) * 0.75F));
		float power = hands.power();
		if (power < 1) c.fill(0, 0, W, H, Ui.alpha(0xFF000000, 1 - power));
		// clear the square corners outside the rounded screen (cheap: only the corner spans are touched)
		c.g2.setComposite(java.awt.AlphaComposite.Clear);
		c.g2.fill(SCREEN_CORNERS);
		c.g2.setComposite(java.awt.AlphaComposite.SrcOver);
		TEX.end();
		hands.draw(g, false);
		g.nextStratum();
		g.pose().pushMatrix();
		g.pose().mul(hands.place());
		TEX.blit(g, left + BEZEL * scale, top + BEZEL * scale);
		FRAME_TEX.blit(g, left - PAD * scale, top - PAD * scale);
		g.pose().popMatrix();

		// GPU-only content (web page, camera feed) goes on top, in phone-screen units
		if (!locked && app != null && power == 1) {
			g.pose().pushMatrix();
			g.pose().translate(left + BEZEL * scale, top + BEZEL * scale);
			g.pose().scale(scale, scale);
			app.drawGpu(g, W, H);
			g.pose().popMatrix();
		}
		g.nextStratum();
		hands.draw(g, true);
		if (!drawn) openedAt = System.currentTimeMillis();
		drawn = true;
	}

	@Override
	public void removed() {
		Minecraft.getInstance().textInputManager().stopTextInput(this);
		dev.jolly.client.VrPlayers.keyboard(false);
		if (app != null) app.close();
		lastScreen = this;
		if (ClientPlayNetworking.canSend(Net.PhoneStateC2S.TYPE)) ClientPlayNetworking.send(new Net.PhoneStateC2S(false));
		PhoneState.openConversation = null;
		PhoneState.settings.save();
		TEX.close();
		FRAME_TEX.close();
		frameKeyPpu = -1;
	}

	/** Titanium-style frame: brushed edge in the chosen colour, black bezel, side buttons. */
	private void drawFrame(Canvas c, int fw, int fh) {
		int frame = FRAME_COLORS[Math.floorMod(PhoneState.settings.phoneColor, FRAME_COLORS.length)];
		var g2 = c.g2;
		// soft shadow
		for (int i = 4; i > 0; i--) Ui.round(c, -i * 0.6F, i * 0.8F, fw + i * 1.2F, fh, FRAME_R + i, Ui.alpha(0x30000000, 1F / i));
		// side buttons (action, volume up/down, power)
		int dark = Ui.mix(frame, 0xFF000000, 0.25F);
		Ui.round(c, -2.5F, 66, 4, 12, 1.5F, dark);
		Ui.round(c, -2.5F, 90, 4, 22, 1.5F, dark);
		Ui.round(c, -2.5F, 118, 4, 22, 1.5F, dark);
		Ui.round(c, fw - 1.5F, 100, 4, 34, 1.5F, dark);
		// edge: metallic gradient across the width
		g2.setPaint(new java.awt.LinearGradientPaint(0, 0, fw, 0, new float[]{0, 0.08F, 0.5F, 0.92F, 1},
			new java.awt.Color[]{Canvas.color(Ui.mix(frame, 0xFF000000, 0.3F)), Canvas.color(Ui.mix(frame, 0xFFFFFFFF, 0.35F)),
				Canvas.color(frame), Canvas.color(Ui.mix(frame, 0xFFFFFFFF, 0.35F)), Canvas.color(Ui.mix(frame, 0xFF000000, 0.3F))}));
		g2.fill(new java.awt.geom.RoundRectangle2D.Float(0, 0, fw, fh, FRAME_R * 2, FRAME_R * 2));
		// thin highlight line just inside the edge
		g2.setColor(Canvas.color(0x50FFFFFF));
		g2.setStroke(new java.awt.BasicStroke(0.6F));
		g2.draw(new java.awt.geom.RoundRectangle2D.Float(1.2F, 1.2F, fw - 2.4F, fh - 2.4F, (FRAME_R - 1) * 2, (FRAME_R - 1) * 2));
		Ui.round(c, 2.6F, 2.6F, fw - 5.2F, fh - 5.2F, FRAME_R - 2.6F, 0xFF0A0A0B);
		// rounded window for the screen texture, which is drawn underneath
		g2.setComposite(java.awt.AlphaComposite.Clear);
		g2.fill(new java.awt.geom.RoundRectangle2D.Float(BEZEL, BEZEL, W, H, SCREEN_R * 2, SCREEN_R * 2));
		g2.setComposite(java.awt.AlphaComposite.SrcOver);
	}

	private void drawIsland(Canvas g) {
		PhoneState.Notification n = PhoneState.banners.peek();
		long now = System.currentTimeMillis();
		if (n != null && now - n.shownAt() > 3500) {
			PhoneState.banners.poll();
			n = PhoneState.banners.peek();
		}
		if (n != null) {
			// Dynamic Island expands into a notification
			float t = Mth.clamp((now - n.shownAt()) / 250F, 0, 1);
			float w = Mth.lerp(t, 64, W - 16), h = Mth.lerp(t, 18, 46);
			float x = (W - w) / 2;
			Ui.round(g, x, 5, w, h, Math.min(h / 2, 22), 0xFF000000);
			if (t > 0.8F) {
				Ui.icon(g, appGlyph(n.app()), appColor(n.app()), x + 9, 13, 30);
				Ui.text(g, Ui.ellipsize(n.title(), (int) w - 56, 0.85F), x + 46, 15, 0xFFFFFFFF, 0.85F);
				Ui.text(g, Ui.ellipsize(n.body(), (int) w - 56, 0.75F), x + 46, 28, 0xFFB0B0B5, 0.75F);
			}
			return;
		}
		Ui.round(g, W / 2F - 32, 6, 64, 18, 9, 0xFF000000);
		Ui.circle(g, W / 2F + 21, 15, 3.2F, 0xFF1A1A2A);
		Ui.circle(g, W / 2F + 21, 15, 1.4F, 0xFF2A3050);
	}

	public int appColor(String name) {
		for (PhoneApp a : all()) if (a.name.equals(name)) return a.color;
		return Ui.GREEN;
	}

	public String appGlyph(String name) {
		for (PhoneApp a : all()) if (a.name.equals(name)) return a.glyph;
		return "messages";
	}

	private void drawStatusBar(Canvas g) {
		boolean light = locked || app == null || app.lightStatusBar();
		int c = light ? 0xFFFFFFFF : 0xFF000000;
		if (!locked) Ui.centered(g, Ui.time(), 36, 9, c, 1.02F);
		var g2 = g.g2;
		float x = W - 22;
		// battery: rounded outline, fill, cap
		float bat = PhoneState.battery;
		g2.setStroke(new java.awt.BasicStroke(0.8F));
		g2.setColor(Canvas.color(Ui.alpha(c, 0.4F)));
		g2.draw(new java.awt.geom.RoundRectangle2D.Float(x - 19, 9.5F, 17.5F, 8.5F, 4.4F, 4.4F));
		Ui.round(g, x - 1, 12.3F, 1.6F, 3, 0.8F, Ui.alpha(c, 0.4F));
		Ui.round(g, x - 17.8F, 10.7F, 15.1F * bat, 6.1F, 1.8F, bat < 0.2F ? Ui.RED : c);
		if (PhoneState.settings.batteryPercent) {
			String pct = Math.round(bat * 100) + "";
			Ui.centered(g, pct, x - 10.3F, 11.1F, light ? 0xFF000000 : 0xFFFFFFFF, 0.6F);
		}
		x -= 26;
		if (PhoneState.settings.airplaneMode) {
			Ui.text(g, "✈", x - 4, 9, c, 0.95F);
			return;
		}
		// wifi: three arcs and a dot
		g2.setStroke(new java.awt.BasicStroke(1.5F, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
		for (int i = 0; i < 3; i++) {
			float r = 3 + i * 2.6F;
			g2.setColor(Canvas.color(c));
			g2.draw(new java.awt.geom.Arc2D.Float(x - r, 17 - r, r * 2, r * 2, 50, 80, java.awt.geom.Arc2D.OPEN));
		}
		Ui.circle(g, x, 16.6F, 1.1F, c);
		// signal: four bars
		x -= 22;
		int bars = Minecraft.getInstance().getConnection() == null ? 0 : pingBars();
		for (int i = 0; i < 4; i++) {
			float bh = 3 + i * 2;
			Ui.round(g, x + i * 3.6F, 17.5F - bh, 2.6F, bh, 0.9F, i < bars ? c : Ui.alpha(c, 0.3F));
		}
	}

	private int pingBars() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.getConnection() == null) return 0;
		var info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
		int ping = info == null ? 0 : info.getLatency();
		return ping < 80 ? 4 : ping < 150 ? 3 : ping < 300 ? 2 : 1;
	}

	public void drawWallpaper(Canvas g, float delta) {
		Wallpapers.draw(g, PhoneState.settings.wallpaper, W, H, (System.currentTimeMillis() % 1_000_000L) / 50F);
	}

	private void drawLock(Canvas g, double mx, double my, float delta) {
		drawWallpaper(g, delta);
		g.fillGradient(0, 0, W, 160, 0x50000000, 0x00000000);
		String date = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.ENGLISH));
		Ui.centered(g, date, W / 2F, 46, 0xFFFFFFFF, 1.0F);
		Ui.centered(g, Ui.time(), W / 2F, 58, 0xFFFFFFFF, 5.2F);
		// lock icon (opens when "Face ID" succeeds)
		boolean unlocking = unlockAnimAt > 0;
		Ui.round(g, W / 2F - 5, 31, 10, 8, 2, 0xFFFFFFFF);
		g.g2.setColor(Canvas.color(0xFFFFFFFF));
		g.g2.setStroke(new java.awt.BasicStroke(1.4F));
		g.g2.draw(new java.awt.geom.Arc2D.Float(W / 2F - 3.2F, unlocking ? 22 : 25, 6.4F, 9, 0, unlocking ? 150 : 180, java.awt.geom.Arc2D.OPEN));

		int y = 118;
		int shown = 0;
		for (PhoneState.Notification n : PhoneState.history) {
			if (shown++ >= 4) break;
			Ui.round(g, 10, y, W - 20, 40, 14, 0x90303036);
			Ui.icon(g, appGlyph(n.app()), appColor(n.app()), 16, y + 8, 22);
			Ui.text(g, n.app().toUpperCase(Locale.ROOT), 40, y + 6, 0xFFD0D0D5, 0.6F);
			Ui.text(g, Ui.ellipsize(n.title(), W - 60, 0.8F), 40, y + 15, 0xFFFFFFFF, 0.8F);
			Ui.text(g, Ui.ellipsize(n.body(), W - 60, 0.7F), 40, y + 26, 0xFFE0E0E5, 0.7F);
			y += 44;
		}
		if (PhoneState.history.isEmpty()) Ui.centered(g, "No Notifications", W / 2F, 140, 0xA0FFFFFF, 0.8F);
		// flashlight & camera buttons
		Ui.circle(g, 34, H - 44, 16, 0x70303036);
		Ui.centered(g, "☀", 34, H - 49, 0xFFFFFFFF, 1.1F);
		Ui.circle(g, W - 34, H - 44, 16, 0x70303036);
		Ui.glyph(g, "camera", W - 47, H - 57, 26);
		float pulse = (float) (0.6 + 0.4 * Math.sin(System.currentTimeMillis() / 300.0));
		Ui.centered(g, unlocking ? "Face ID ✔" : "Click or swipe up to unlock", W / 2F, H - 24, Ui.alpha(0xFFFFFFFF, pulse), 0.7F);
		if (unlocking && System.currentTimeMillis() - unlockAnimAt > 350) {
			locked = false;
			unlockAnimAt = -1;
			appOpenedAt = System.currentTimeMillis();
			if (app != null) app.open();
		}
	}

	public static final int ICON = 38;

	/** Left edge of icon column c: four columns with equal gaps, centred (int maths left it 3 px off). */
	private static int iconX(int c) {
		float gap = (W - 4 * ICON) / 5F;
		return Math.round(gap + c * (ICON + gap));
	}

	private void drawHome(Canvas g, double mx, double my, float delta) {
		drawWallpaper(g, delta);
		float t = Mth.clamp((System.currentTimeMillis() - appOpenedAt) / 200F, 0, 1);
		float s = Mth.lerp(t, 1.08F, 1F);
		g.pose().pushMatrix();
		g.pose().translate(W / 2F, H / 2F);
		g.pose().scale(s, s);
		g.pose().translate(-W / 2F, -H / 2F);
		// home screen widget: date + Christmas countdown
		Ui.round(g, 14, 30, W - 28, 64, 20, 0x60202028);
		LocalDate today = LocalDate.now();
		LocalDate xmas = LocalDate.of(today.getYear(), 12, 25);
		if (today.isAfter(xmas)) xmas = xmas.plusYears(1);
		long days = java.time.temporal.ChronoUnit.DAYS.between(today, xmas);
		Ui.text(g, today.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)).toUpperCase(Locale.ROOT), 26, 40, Ui.RED, 0.75F);
		Ui.text(g, days == 0 ? "Merry Christmas!" : days + (days == 1 ? " day" : " days") + " to Christmas", 26, 53, 0xFFFFFFFF, 1.05F);
		Ui.text(g, PhoneState.santaState == 2 ? "🎅 Santa is in the sky now!" : PhoneState.santaState == 1 ? "🎅 Santa is coming tonight" : "❄ Stay cozy out there",
			26, 70, 0xFFE0E0E5, 0.75F);

		int cols = 4;
		for (int i = 0; i < grid.size(); i++) {
			int x = iconX(i % cols), y = 106 + (i / cols) * (ICON + 22);
			drawIcon(g, grid.get(i), x, y, mx, my, true);
		}
		// dock
		Ui.round(g, 8, H - 66, W - 16, 56, 24, 0x50E8E8F0);
		for (int i = 0; i < dock.size(); i++) drawIcon(g, dock.get(i), iconX(i), H - 57, mx, my, false);
		g.pose().popMatrix();
	}

	private void drawIcon(Canvas g, PhoneApp a, int x, int y, double mx, double my, boolean label) {
		boolean hover = Ui.in(mx, my, x, y, ICON, ICON);
		Ui.icon(g, a.glyph, a.color, x, y, ICON);
		if (hover) g.g2.setColor(Canvas.color(0x26000000));
		if (hover) g.g2.fill(Ui.squircle(x, y, ICON));
		if (label) {
			Ui.centered(g, a.name, x + ICON / 2F, y + ICON + 4.5F, 0x60000000, 0.7F);
			Ui.centered(g, a.name, x + ICON / 2F, y + ICON + 4, 0xFFFFFFFF, 0.7F);
		}
		int badge = a.badge();
		if (badge > 0) {
			String b = badge > 99 ? "99+" : String.valueOf(badge);
			float bw = Math.max(15, Ui.widthF(b, 0.72F) + 8);
			Ui.round(g, x + ICON - bw + 5, y - 5, bw, 15, 7.5F, Ui.RED);
			Ui.centered(g, b, x + ICON - bw / 2F + 5, y - 1.5F, 0xFFFFFFFF, 0.72F);
		}
	}

	private void drawApp(Canvas g, double mx, double my, float delta) {
		float t = Mth.clamp((System.currentTimeMillis() - appOpenedAt) / 180F, 0, 1);
		float s = Mth.lerp(t * (2 - t), 0.6F, 1F);
		g.pose().pushMatrix();
		g.pose().translate(W / 2F, H / 2F);
		g.pose().scale(s, s);
		g.pose().translate(-W / 2F, -H / 2F);
		g.fill(0, 0, W, H, Ui.bg());
		app.draw(g, W, H, mx, my, delta);
		g.pose().popMatrix();
	}

	// ---------------------------------------------------------------- input

	private boolean onScreen(double mx, double my) {
		return mx >= 0 && my >= 0 && mx < W && my < H;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		double mx = px(e.x()), my = py(e.y());
		pressX = mx;
		pressY = my;
		if (!onScreen(mx, my)) {
			if (mx < -BEZEL - 20 || mx > W + BEZEL + 20) closePhone(); // clicking the world puts the phone away
			return true;
		}
		hands.press(e.x(), e.y());
		if (locked) return true; // unlock on release (click or swipe)
		if (my > H - 14 && app != null) return true; // home bar, handled on release
		if (app != null) return app.click(mx, my, e.button());
		int cols = 4;
		for (int i = 0; i < grid.size(); i++) {
			int x = iconX(i % cols), y = 106 + (i / cols) * (ICON + 22);
			if (Ui.in(mx, my, x, y, ICON, ICON)) { tap(grid.get(i)); return true; }
		}
		for (int i = 0; i < dock.size(); i++) {
			if (Ui.in(mx, my, iconX(i), H - 57, ICON, ICON)) { tap(dock.get(i)); return true; }
		}
		return true;
	}

	private void tap(PhoneApp a) {
		tapped = a;
		tappedAt = System.currentTimeMillis();
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		hands.release();
		double mx = px(e.x()), my = py(e.y());
		boolean swipeUp = pressY > 0 && pressY - my > 40;
		boolean fromBottom = pressY > H - 30;
		if (locked && pressY >= 0 && onScreen(pressX, pressY)) {
			if (unlockAnimAt < 0) unlockAnimAt = System.currentTimeMillis();
			PhoneState.click();
		} else if (app != null && (fromBottom && (swipeUp || pressY > H - 14 && my > H - 14))) {
			goHome();
		} else if (app != null) {
			app.release(mx, my, e.button());
		}
		pressX = pressY = -1;
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		hands.move(e.x(), e.y());
		if (app != null && !locked) return app.drag(px(e.x()), py(e.y()), dx / scale, dy / scale);
		return true;
	}

	@Override
	public void mouseMoved(double x, double y) {
		if (app != null && !locked) app.mouseMoved(px(x), py(y));
	}

	@Override
	public boolean mouseScrolled(double x, double y, double sx, double sy) {
		if (app != null && !locked) return app.scroll(px(x), py(y), sy);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (!locked && app != null && app.key(e)) return true;
		if (e.isEscape()) {
			if (locked || app == null) closePhone();
			else if (!app.back()) goHome();
			return true;
		}
		if (JollyModClient.PHONE_KEY.matches(e)) {
			closePhone();
			return true;
		}
		if (locked && e.isConfirmation()) {
			unlockAnimAt = System.currentTimeMillis();
			return true;
		}
		return true; // swallow game keys while the phone is out
	}

	@Override
	public boolean keyReleased(KeyEvent e) {
		if (!locked && app != null) app.keyReleased(e);
		return true;
	}

	@Override
	public boolean charTyped(CharacterEvent e) {
		if (!locked && app != null) return app.charTyped(e);
		return false;
	}

		static long n, draw, up, fr, ap;
}
