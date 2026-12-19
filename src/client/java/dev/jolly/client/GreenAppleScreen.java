package dev.jolly.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.jolly.JollyMod;
import dev.jolly.client.phone.web.McefWebView;
import net.dimaskama.mcef.api.MCEFApi;
import net.dimaskama.mcef.api.MCEFBrowser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

/** Somebody said "Green Apple" in chat: the whole video, full screen, in its original file. Enter skips it. */
public class GreenAppleScreen extends Screen {
	/** The video's own size and frame rate, so every frame reaches the screen as it was made. */
	private static final int VIDEO_W = 1080, VIDEO_H = 1440, FPS = 60;
	private static boolean wanted;

	private @Nullable MCEFBrowser browser;
	private int ticks;
	private boolean done;

	private GreenAppleScreen() {
		super(Component.literal("Green Apple"));
	}

	/** Called for every player chat message. */
	public static void onChat(String message) {
		if (message.toLowerCase(Locale.ROOT).contains("green apple") && !(Minecraft.getInstance().gui.screen() instanceof GreenAppleScreen)) wanted = true;
	}

	/** Every client tick: starts the video once no menu is open, so it never throws anyone out of a chest or half-typed message. */
	public static void clientTick(Minecraft mc) {
		if (mc.level == null) wanted = false;
		if (!wanted || mc.gui.screen() != null) return;
		wanted = false;
		mc.gui.setScreen(new GreenAppleScreen());
	}

	/** Chromium reads files, not jars, so the original video is copied out once, next to a page that plays it. */
	private static String page() throws IOException {
		Path dir = Minecraft.getInstance().gameDirectory.toPath().toAbsolutePath().normalize().resolve("jollymod/videos");
		Files.createDirectories(dir);
		try (InputStream in = GreenAppleScreen.class.getResourceAsStream("/assets/jollymod/videos/green_apple.webm")) {
			if (in == null) throw new IOException("the video is missing from the jar");
			Path video = dir.resolve("green_apple.webm");
			byte[] bytes = in.readAllBytes();
			if (!Files.exists(video) || Files.size(video) != bytes.length) {
				Path tmp = dir.resolve("green_apple.webm.part");
				Files.write(tmp, bytes);
				Files.move(tmp, video, StandardCopyOption.REPLACE_EXISTING);
			}
		}
		Path html = dir.resolve("green_apple.html");
		// the page reports back through its address: #done when the video ends, #error and the reason when it can't play
		Files.writeString(html, "<!doctype html><body style=\"margin:0;background:#000;overflow:hidden\"><video style=\"width:100vw;height:100vh;object-fit:contain\" src=\"green_apple.webm\"></video>"
			+ "<script>var v=document.querySelector('video');v.volume=parseFloat(location.search.slice(1));v.onended=function(){location.hash='done'};v.onerror=function(){location.hash='error='+v.error.code+' '+v.error.message};v.play()</script></body>");
		return html.toUri() + "?" + volume();
	}

	private static String volume() {
		return String.format(Locale.ROOT, "%.3f", Minecraft.getInstance().options.getSoundSourceVolume(SoundSource.MASTER));
	}

	@Override
	public void tick() {
		ticks++;
		if (browser == null) {
			if (McefWebView.status() != null) return; // Chromium is still starting; the status is on screen
			MCEFApi api = MCEFApi.getInstanceFuture().getNow(null);
			if (api == null) {
				JollyMod.LOG.error("Could not play the Green Apple video: the browser is not available");
				onClose();
				return;
			}
			try {
				browser = api.createBrowser(page(), false);
			} catch (IOException e) {
				JollyMod.LOG.error("Could not play the Green Apple video", e);
				onClose();
				return;
			}
			browser.resize(VIDEO_W, VIDEO_H);
			browser.getCefBrowser().setWindowlessFrameRate(FPS);
			return;
		}
		String url = browser.getCefBrowser().getURL();
		if (url != null && url.endsWith("#done")) {
			done = true;
			onClose();
		} else if (url != null && url.contains("#error=")) {
			JollyMod.LOG.error("Could not play the Green Apple video: {}", url.substring(url.indexOf("#error=") + 7));
			onClose();
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		g.fill(0, 0, width, height, 0xFF000000);
		var frame = browser == null ? null : browser.getTextureView();
		if (frame != null) {
			float scale = Math.min((float) width / VIDEO_W, (float) height / VIDEO_H);
			int w = Math.round(VIDEO_W * scale), h = Math.round(VIDEO_H * scale), x = (width - w) / 2, y = (height - h) / 2;
			g.blit(frame, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR), x, y, x + w, y + h, 0, 1, 0, 1);
		} else {
			String status = McefWebView.status();
			g.centeredText(font, status != null ? status : "Loading…", width / 2, height / 2, 0xFFB0B0B8);
		}
		g.text(font, "Press Enter to skip", width - font.width("Press Enter to skip") - 8, height - 14, 0xA0FFFFFF);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		// drawn in extractRenderState
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		// not in the first half second: the Enter that sent the message may still be held down
		if ((e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_NUMPADENTER) && ticks > 10) {
			onClose();
			return true;
		}
		return super.keyPressed(e);
	}

	@Override
	public void removed() {
		if (browser == null) return;
		// silence first: closing the Chromium tab is asynchronous and the sound can run on until it finishes
		browser.getCefBrowser().executeJavaScript("v.muted=true;v.pause()", "", 0);
		browser.close();
		browser = null;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** For the game test: whether the video reached its end by itself. */
	public boolean finished() {
		return done;
	}

	/** For the game test: runs a script in the player page. */
	public void run(String js) {
		if (browser != null) browser.getCefBrowser().executeJavaScript(js, "", 0);
	}

	/** For the game test: the page's address, which is how the page talks back. */
	public @Nullable String address() {
		return browser == null ? null : browser.getCefBrowser().getURL();
	}
}
