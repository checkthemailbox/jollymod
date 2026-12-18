package dev.jolly.client.tv;

import dev.jolly.block.TvBlockEntity;
import dev.jolly.client.phone.apps.BrowserApp;
import dev.jolly.client.phone.web.McefWebView;
import dev.jolly.client.phone.web.WebView;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * The TV's own menu (right-click a TV): scroll through apps, browse in the TV's browser, and press
 * "Play on TV" to show the page's video on that TV for everyone. YouTube ads are skipped in the browser too.
 */
public class TvScreen extends Screen {
	private record App(String name, String url, int color) {}

	private static final List<App> APPS = List.of(
		new App("YouTube", "https://www.youtube.com", 0xFFE62117),
		new App("Twitch", "https://www.twitch.tv", 0xFF9146FF),
		new App("Vimeo", "https://vimeo.com", 0xFF1AB7EA),
		new App("Browser", "https://www.google.com", 0xFF4285F4),
		new App("Turn off", "", 0xFF3A3A40));
	private static final int TILE_W = 110, TILE_H = 70, GAP = 14, BAR = 24;

	private final BlockPos pos;
	private int selected;
	private float shown; // the row's scroll position, eased towards the selected tile
	private @Nullable WebView web;
	private EditBox address;
	private boolean pageFocus;
	private int pixelW, pixelH, ticks;
	private @Nullable String error;
	private @Nullable App pending; // opened once Chromium has finished starting

	public TvScreen(BlockPos pos) {
		super(Component.literal("Jolly TV"));
		this.pos = pos;
	}

	public static void open(BlockPos pos) {
		Minecraft.getInstance().gui.setScreen(new TvScreen(pos.immutable()));
	}

	@Override
	protected void init() {
		// 26.3 input runs on SDL: typed characters only arrive while text input is started
		Minecraft.getInstance().textInputManager().startTextInput(this);
		address = new EditBox(font, 64, 4, width - 64 - 104, BAR - 8, Component.literal("Address"));
		address.setMaxLength(512);
		address.visible = web != null;
		addRenderableWidget(address);
		addRenderableWidget(Button.builder(Component.literal("‹ Home"), b -> home()).bounds(6, 4, 54, BAR - 8).build()).visible = true;
		addRenderableWidget(Button.builder(Component.literal("▶ Play on TV"), b -> castPage()).bounds(width - 98, 4, 92, BAR - 8).build());
		if (BrowserApp.AVAILABLE) McefWebView.status(); // start the one-time Chromium download early
		relayout();
	}

	private void relayout() {
		boolean browsing = web != null;
		children().forEach(c -> {
			if (c instanceof net.minecraft.client.gui.components.AbstractWidget w) w.visible = browsing;
		});
		if (web != null) {
			double scale = Minecraft.getInstance().getWindow().getGuiScale();
			pixelW = (int) ((width - 12) * scale);
			pixelH = (int) ((height - BAR - 6) * scale);
			web.resize(pixelW, pixelH);
		}
	}

	private void launch(App app) {
		if (app.url().isEmpty()) {
			send("");
			onClose();
			return;
		}
		if (!BrowserApp.AVAILABLE) return;
		if (McefWebView.status() != null) { // the status shows on the home screen; open it when ready
			pending = app;
			return;
		}
		pending = null;
		web = McefWebView.create(app.url());
		if (web == null) {
			error = "The TV's browser could not start. Try again in a moment.";
			return;
		}
		error = null;
		web.focus(true);
		pageFocus = true;
		relayout();
	}

	private void home() {
		if (web != null) web.close();
		web = null;
		relayout();
	}

	private void castPage() {
		if (web != null && web.url() != null) send(web.url());
	}

	private void send(String link) {
		if (ClientPlayNetworking.canSend(Net.TvRemoteC2S.TYPE)) ClientPlayNetworking.send(new Net.TvRemoteC2S(pos, link));
	}

	@Override
	public void tick() {
		ticks++;
		if (web == null && pending != null && McefWebView.status() == null) launch(pending);
		if (web == null) return;
		if (ticks % 10 == 0) web.run(TvVideos.AD_SKIP);
		if (!address.isFocused() && web.url() != null && !web.url().equals(address.getValue())) address.setValue(web.url());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		g.fill(0, 0, width, height, 0xFF0B0D14);
		if (web != null) {
			g.fill(0, 0, width, BAR, 0xFF1A1C24);
			if (!web.draw(g, 6, BAR, width - 6, height - 6)) g.centeredText(font, "Loading…", width / 2, height / 2, 0xFFB0B0B8);
			super.extractRenderState(g, mouseX, mouseY, delta);
			return;
		}
		// home screen: header, what's on, and the app row
		g.text(font, "❄ Jolly TV", 16, 14, 0xFFFFFFFF);
		String time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
		g.text(font, time, width - 16 - font.width(time), 14, 0xFFB0B0B8);
		String now = Minecraft.getInstance().level != null && Minecraft.getInstance().level.getBlockEntity(pos) instanceof TvBlockEntity tv && !tv.video.isEmpty()
			? "Now playing: " + (tv.video.length() == 11 ? "YouTube video " + tv.video : tv.video.replaceFirst("^media:", "")) : "Nothing playing";
		g.text(font, font.plainSubstrByWidth(now, width - 32), 16, 30, 0xFF8A8F9C);

		shown += (selected - shown) * Math.min(1, delta * 0.5F);
		int cy = height / 2 - TILE_H / 2;
		for (int i = 0; i < APPS.size(); i++) {
			App app = APPS.get(i);
			int x = Math.round(width / 2F - TILE_W / 2F + (i - shown) * (TILE_W + GAP));
			boolean sel = i == selected;
			int grow = sel ? 6 : 0;
			g.fill(x - grow, cy - grow, x + TILE_W + grow, cy + TILE_H + grow, sel ? 0xFFFFFFFF : 0x00000000);
			g.fill(x - grow + (sel ? 2 : 0), cy - grow + (sel ? 2 : 0), x + TILE_W + grow - (sel ? 2 : 0), cy + TILE_H + grow - (sel ? 2 : 0), app.color());
			g.centeredText(font, app.name(), x + TILE_W / 2, cy + TILE_H / 2 - 4, 0xFFFFFFFF);
		}
		String status = !BrowserApp.AVAILABLE ? "The TV's browser needs MCEF (bundled with Jolly Mod)." : McefWebView.status() != null ? McefWebView.status() : error;
		if (status != null) g.centeredText(font, status, width / 2, cy + TILE_H + 22, 0xFFFFD27A);
		g.centeredText(font, "Scroll or ← → to choose  •  click or Enter to open  •  Esc to close", width / 2, height - 20, 0xFF6C7180);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		// drawn in extractRenderState
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void removed() {
		Minecraft.getInstance().textInputManager().stopTextInput(this);
		if (web != null) web.close();
		web = null;
	}

	private boolean onPage(double mx, double my) {
		return my >= BAR && mx >= 6 && mx < width - 6 && my < height - 6;
	}

	private int px(double mx) {
		return (int) ((mx - 6) / (width - 12) * pixelW);
	}

	private int py(double my) {
		return (int) ((my - BAR) / (height - BAR - 6) * pixelH);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		if (web == null) {
			int cy = height / 2 - TILE_H / 2;
			if (e.y() >= cy && e.y() <= cy + TILE_H) {
				int i = Math.round((float) ((e.x() - width / 2F) / (TILE_W + GAP) + shown));
				if (i >= 0 && i < APPS.size()) {
					if (i == selected) launch(APPS.get(i));
					selected = i;
				}
			}
			return true;
		}
		if (onPage(e.x(), e.y())) {
			setFocused(null);
			address.setFocused(false);
			pageFocus = true;
			web.focus(true);
			web.mouseDown(px(e.x()), py(e.y()), e.button(), doubleClick);
			return true;
		}
		pageFocus = false;
		return super.mouseClicked(e, doubleClick);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		if (web != null && onPage(e.x(), e.y())) {
			web.mouseUp(px(e.x()), py(e.y()), e.button());
			return true;
		}
		return super.mouseReleased(e);
	}

	@Override
	public void mouseMoved(double x, double y) {
		if (web != null && onPage(x, y)) web.mouseMove(px(x), py(y));
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (web != null && onPage(e.x(), e.y())) {
			web.mouseMove(px(e.x()), py(e.y()));
			return true;
		}
		return super.mouseDragged(e, dx, dy);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double sx, double sy) {
		if (web == null) {
			selected = Math.floorMod(selected + (sy > 0 ? -1 : 1), APPS.size());
			return true;
		}
		if (onPage(x, y)) web.scroll(px(x), py(y), sy);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (web == null) {
			if (e.isLeft()) selected = Math.floorMod(selected - 1, APPS.size());
			else if (e.isRight()) selected = Math.floorMod(selected + 1, APPS.size());
			else if (e.isConfirmation()) launch(APPS.get(selected));
			else return super.keyPressed(e);
			return true;
		}
		if (address.isFocused()) {
			if (e.isConfirmation()) {
				web.load(BrowserApp.toUrl(address.getValue()));
				address.setFocused(false);
				pageFocus = true;
				return true;
			}
			return super.keyPressed(e);
		}
		if (e.isEscape()) { // Esc leaves the browser first, then the TV menu
			home();
			return true;
		}
		if (pageFocus) {
			web.key(e, true);
			return true;
		}
		return super.keyPressed(e);
	}

	@Override
	public boolean keyReleased(KeyEvent e) {
		if (web != null && pageFocus && !address.isFocused()) web.key(e, false);
		return super.keyReleased(e);
	}

	@Override
	public boolean charTyped(CharacterEvent e) {
		if (web != null && pageFocus && !address.isFocused()) {
			web.character(e);
			return true;
		}
		return super.charTyped(e);
	}
}
