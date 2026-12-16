package dev.jolly.client.tv;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.jolly.JollyMod;
import dev.jolly.client.phone.web.McefWebView;
import net.dimaskama.mcef.api.MCEFApi;
import net.dimaskama.mcef.api.MCEFBrowser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * One hidden Chromium tab per TV that is near you and on screen. Tabs close a moment after you stop seeing
 * the TV, and at most {@link #MAX} play at once so a wall of TVs can't eat the frame rate.
 */
public final class TvVideos {
	private TvVideos() {}

	private static final int MAX = 4;
	public static final double HEAR_RANGE = 24;

	private static final class Video {
		final MCEFBrowser browser;
		final Identifier texture;
		String id;
		long lastSeen;
		int age;

		Video(MCEFBrowser browser, Identifier texture, String id) {
			this.browser = browser;
			this.texture = texture;
			this.id = id;
		}
	}

	/** Lets the world renderer draw a browser's live frame like any other texture. */
	private static final class BrowserTexture extends AbstractTexture {
		private final MCEFBrowser browser;

		BrowserTexture(MCEFBrowser browser) {
			this.browser = browser;
			this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
		}

		@Override
		public GpuTextureView getTextureView() {
			GpuTextureView v = browser.getTextureView();
			if (v == null) throw new IllegalStateException("browser frame not ready");
			return v;
		}

		@Override
		public GpuTexture getTexture() {
			return getTextureView().texture();
		}
	}

	private static final Map<BlockPos, Video> VIDEOS = new HashMap<>();

	private static String url(String id, long startedAt) {
		long seconds = Math.max(0, (System.currentTimeMillis() - startedAt) / 1000);
		return "https://www.youtube.com/watch?v=" + id + "&t=" + seconds + "s";
	}

	/** Called by the TV renderer each frame it draws a playing TV. Returns the frame texture once there is one. */
	public static @Nullable Identifier frame(BlockPos pos, String id, long startedAt) {
		Video v = VIDEOS.get(pos);
		if (v == null) {
			if (VIDEOS.size() >= MAX || McefWebView.status() != null) return null;
			MCEFApi api = MCEFApi.getInstanceFuture().getNow(null);
			if (api == null) return null;
			MCEFBrowser browser = api.createBrowser(url(id, startedAt), false);
			browser.resize(1280, 720);
			Identifier tex = JollyMod.id("tv/" + pos.getX() + "_" + pos.getY() + "_" + pos.getZ());
			Minecraft.getInstance().getTextureManager().register(tex, new BrowserTexture(browser));
			v = new Video(browser, tex, id);
			VIDEOS.put(pos.immutable(), v);
		} else if (!v.id.equals(id)) {
			v.id = id;
			v.age = 0;
			v.browser.getCefBrowser().loadURL(url(id, startedAt));
		}
		v.lastSeen = System.currentTimeMillis();
		return v.browser.getTextureView() != null ? v.texture : null;
	}

	/** Every client tick: close tabs nobody sees, and keep each video full-window, playing, at a volume for your distance. */
	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		long now = System.currentTimeMillis();
		for (Iterator<Map.Entry<BlockPos, Video>> it = VIDEOS.entrySet().iterator(); it.hasNext(); ) {
			Map.Entry<BlockPos, Video> e = it.next();
			Video v = e.getValue();
			if (now - v.lastSeen > 1500 || mc.player == null) {
				close(v);
				it.remove();
				continue;
			}
			if (v.age++ % 10 != 0) continue;
			double d = mc.player.position().distanceTo(Vec3.atCenterOf(e.getKey()));
			float volume = (float) Mth.clamp(1 - d / HEAR_RANGE, 0, 1) * mc.options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.RECORDS);
			v.browser.getCefBrowser().executeJavaScript(script(volume), "", 0);
		}
	}

	/** Makes the video fill the tab (no page around it), declines the cookie prompt, plays, sets the volume. */
	private static String script(float volume) {
		return "(function(){"
			+ "var r=document.querySelector('form[action*=\"consent\"] button, button[aria-label^=\"Reject\"]');if(r){r.click();return;}"
			+ "var v=document.querySelector('video');if(!v)return;"
			// YouTube's layout traps a fixed-position video inside its player box, so lift the video out of the page
			+ "if(v.parentNode!==document.body)document.body.appendChild(v);"
			+ "for(var c of document.body.children)if(c!==v&&c.tagName!=='STYLE'&&c.tagName!=='SCRIPT')c.style.setProperty('visibility','hidden','important');"
			+ "if(!document.getElementById('jollytv')){var s=document.createElement('style');s.id='jollytv';"
			+ "s.textContent='html,body{overflow:hidden!important;background:#000!important}"
			+ "video{position:fixed!important;left:0!important;top:0!important;width:100vw!important;height:100vh!important;"
			+ "z-index:2147483647!important;object-fit:contain!important;background:#000!important}';"
			+ "document.head.appendChild(s);}"
			+ "v.muted=false;v.volume=" + String.format(java.util.Locale.ROOT, "%.3f", volume) + ";if(v.paused&&!v.ended)v.play();"
			+ "})();";
	}

	private static void close(Video v) {
		Minecraft.getInstance().getTextureManager().release(v.texture);
		v.browser.close();
	}

	public static void clear() {
		VIDEOS.values().forEach(TvVideos::close);
		VIDEOS.clear();
	}
}
