package dev.jolly.client.phone.web;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.dimaskama.mcef.api.MCEFApi;
import net.dimaskama.mcef.api.MCEFBrowser;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.jetbrains.annotations.Nullable;

/** Chromium page via MCEF Modern. Only touched when the mcef-modern mod is loaded. */
public final class McefWebView implements WebView {
	private final MCEFBrowser browser;

	private McefWebView(MCEFBrowser browser) {
		this.browser = browser;
	}

	/** Starts (or checks) Chromium setup. Returns a status line while it is downloading, or null when ready. */
	public static @Nullable String status() {
		MCEFApi.Initialization init = MCEFApi.initialize();
		if (init.isDone()) return null;
		float pct = init.getPercentage();
		String stage = switch (init.getStage()) {
			case NOT_STARTED -> "Starting Chromium";
			case DOWNLOADING -> "Downloading Chromium";
			case EXTRACTING -> "Unpacking Chromium";
			case INSTALL -> "Installing Chromium";
			case INITIALIZING -> "Starting Chromium";
			case DONE -> "Ready";
		};
		return pct >= 0 ? stage + " " + Math.round(pct) + "%" : stage + "...";
	}

	public static @Nullable WebView create(String url) {
		if (status() != null) return null;
		MCEFApi api = MCEFApi.getInstanceFuture().getNow(null);
		if (api == null) return null;
		MCEFBrowser browser = api.createBrowser(url, false);
		AdBlock.attach(browser);
		return new McefWebView(browser);
	}

	@Override public void resize(int w, int h) { browser.resize(Math.max(1, w), Math.max(1, h)); }

	@Override
	public boolean draw(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		GpuTextureView view = browser.getTextureView();
		if (view == null) return false;
		g.blit(view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR), x, y, x + w, y + h, 0, 1, 0, 1);
		return true;
	}

	@Override public void mouseMove(int px, int py) { browser.onMouseMoved(px, py); }
	@Override public void mouseDown(int px, int py, int b, boolean d) { browser.onMouseClicked(new MouseButtonEvent(px, py, new MouseButtonInfo(b, 0)), d); }
	@Override public void mouseUp(int px, int py, int b) { browser.onMouseReleased(new MouseButtonEvent(px, py, new MouseButtonInfo(b, 0))); }
	@Override public void scroll(int px, int py, double amount) { browser.onMouseScrolled(px, py, amount); }
	@Override public void key(KeyEvent e, boolean pressed) { if (pressed) browser.onKeyPressed(e); else browser.onKeyReleased(e); }
	@Override public void character(CharacterEvent e) { browser.onCharTyped(e); }
	@Override public void focus(boolean f) { browser.setFocus(f); }
	@Override public void load(String url) { browser.getCefBrowser().loadURL(url); }
	@Override public String url() { return browser.getCefBrowser().getURL(); }
	@Override public boolean loading() { return browser.getCefBrowser().isLoading(); }
	@Override public void back() { browser.getCefBrowser().goBack(); }
	@Override public void forward() { browser.getCefBrowser().goForward(); }
	@Override public boolean canGoBack() { return browser.getCefBrowser().canGoBack(); }
	@Override public boolean canGoForward() { return browser.getCefBrowser().canGoForward(); }
	@Override public void reload() { browser.getCefBrowser().reload(); }
	@Override public void run(String js) { browser.getCefBrowser().executeJavaScript(js, "", 0); }
	@Override public void close() { browser.close(); }
}
