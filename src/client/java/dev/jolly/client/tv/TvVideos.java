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
		long startedAt, lastSeen;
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

	private static final java.util.regex.Pattern YOUTUBE_ID = java.util.regex.Pattern.compile("[A-Za-z0-9_-]{11}");

	private static long elapsed(long startedAt) {
		return Math.max(0, (System.currentTimeMillis() - startedAt) / 1000);
	}

	/** A YouTube id or an http(s) link from the server; anything else (a bad server) is not loaded. */
	private static @Nullable String url(String video, long startedAt) {
		if (YOUTUBE_ID.matcher(video).matches()) return "https://www.youtube.com/watch?v=" + video + "&t=" + elapsed(startedAt) + "s";
		boolean media = video.startsWith(dev.jolly.feature.Tv.MEDIA);
		String link = media ? video.substring(dev.jolly.feature.Tv.MEDIA.length()) : video;
		if (!link.startsWith("https://") && !link.startsWith("http://") || link.contains("\"") || link.contains("<")) return null;
		if (!media) return link;
		// a bare video file: Chromium's built-in player page ignores page scripts, so give it a plain page of ours
		String page = "<!doctype html><body style=\"margin:0;background:#000\"><video autoplay playsinline src=\"" + link + "\"></video></body>";
		return "data:text/html;charset=utf-8," + java.net.URLEncoder.encode(page, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
	}

	/** Called by the TV renderer each frame it draws a playing TV. Returns the frame texture once there is one. */
	public static @Nullable Identifier frame(BlockPos pos, String id, long startedAt) {
		Video v = VIDEOS.get(pos);
		if (v == null) {
			if (VIDEOS.size() >= MAX || McefWebView.status() != null) return null;
			MCEFApi api = MCEFApi.getInstanceFuture().getNow(null);
			String url = url(id, startedAt);
			if (api == null || url == null) return null;
			MCEFBrowser browser = api.createBrowser(url, false);
			dev.jolly.client.phone.web.AdBlock.attach(browser);
			browser.resize(1920, 1080); // shortcut: 1080p, 4K would copy 33 MB per frame per TV; raise it if GPU upload gets cheap
			Identifier tex = JollyMod.id("tv/" + pos.getX() + "_" + pos.getY() + "_" + pos.getZ());
			Minecraft.getInstance().getTextureManager().register(tex, new BrowserTexture(browser));
			v = new Video(browser, tex, id);
			v.startedAt = startedAt;
			VIDEOS.put(pos.immutable(), v);
		} else if (!v.id.equals(id)) {
			String url = url(id, startedAt);
			if (url == null) return null;
			v.id = id;
			v.startedAt = startedAt;
			v.age = 0;
			v.browser.getCefBrowser().loadURL(url);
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
			// a broken or switched-off TV stops at once; one out of sight stops after a moment
			boolean gone = mc.level == null || !(mc.level.getBlockEntity(e.getKey()) instanceof dev.jolly.block.TvBlockEntity tv) || !tv.video.equals(v.id);
			if (gone || now - v.lastSeen > 1500 || mc.player == null) {
				close(v);
				it.remove();
				continue;
			}
			if (v.age++ % 10 != 0) continue;
			double d = mc.player.position().distanceTo(Vec3.atCenterOf(e.getKey()));
			float volume = (float) Mth.clamp(1 - d / HEAR_RANGE, 0, 1) * mc.options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.RECORDS);
			v.browser.getCefBrowser().executeJavaScript(script(volume, elapsed(v.startedAt)), "", 0);
		}
	}

	/**
	 * Runs in the TV's tab every half second. Declines cookie prompts, skips YouTube ads, finds the page's main
	 * video (or opens the player iframe if the video is inside one), makes it fill the tab, and keeps it playing
	 * at your volume. Videos on other sites are seeked once to where the TV is, so viewers stay in sync.
	 */
	/** YouTube ad blocking for a browser people click around in: declines cookie prompts, skips or fast-forwards ads. */
	public static final String AD_SKIP = "(function(){"
		+ "var r=document.querySelector('form[action*=\"consent\"] button, button[aria-label^=\"Reject\"]');if(r)r.click();"
		+ "if(!/(^|\\.)youtube\\.com$/.test(location.hostname))return;"
		+ "document.querySelectorAll('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button,.ytp-ad-overlay-close-button').forEach(function(b){b.click();});"
		+ "document.querySelectorAll('ytd-ad-slot-renderer,ytd-in-feed-ad-layout-renderer,ytd-banner-promo-renderer,#masthead-ad,ytd-promoted-sparkles-web-renderer')"
		+ ".forEach(function(e){e.style.setProperty('display','none','important');});"
		+ "var v=document.querySelector('.ad-showing video');"
		+ "if(v){v.muted=true;if(isFinite(v.duration)&&v.duration>0)v.currentTime=v.duration;v.playbackRate=16;}"
		+ "})();";

	private static String script(float volume, long elapsed) {
		return "(function(){"
			+ "var r=document.querySelector('form[action*=\"consent\"] button, button[aria-label^=\"Reject\"]');if(r){r.click();return;}"
			// YouTube ads: press skip, else mute and run the ad to its end
			+ "var yt=/(^|\\.)youtube\\.com$/.test(location.hostname);"
			+ "var ad=yt&&document.querySelector('.ad-showing,.ad-interrupting');"
			+ "document.querySelectorAll('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button,.ytp-ad-overlay-close-button').forEach(function(b){b.click();});"
			// the main video: the one picked before, else the biggest one anywhere (shadow DOM and readable iframes included)
			+ "function deep(sel,root,out){root.querySelectorAll(sel).forEach(function(x){out.push(x);});"
			+ "root.querySelectorAll('*').forEach(function(e){if(e.shadowRoot)deep(sel,e.shadowRoot,out);"
			+ "if(e.tagName==='IFRAME'){try{if(e.contentDocument)deep(sel,e.contentDocument,out);}catch(x){}}});return out;}"
			+ "function size(x){return (x.videoWidth*x.videoHeight)||(x.clientWidth*x.clientHeight);}"
			+ "var v=window.__jollyV;if(!v||!v.isConnected){v=null;var best=-1;"
			+ "deep('video',document,[]).forEach(function(x){if(size(x)>best){best=size(x);v=x;}});window.__jollyV=v;}"
			// no reachable video: open the biggest player iframe on its own
			+ "if(!v){if(!window.__jollyNav){var f=null,fa=-1;"
			+ "deep('iframe[src]',document,[]).forEach(function(x){var a=x.clientWidth*x.clientHeight;if(/^https?:/.test(x.src)&&a>fa){fa=a;f=x;}});"
			+ "if(f){window.__jollyNav=1;location.href=f.src;}}return;}"
			// formats this Chromium can't decode (often H.264/MP4) get a message instead of a grey screen
			+ "window.__jollyWait=v.readyState>0?0:(window.__jollyWait||0)+1;"
			+ "if(!yt&&(v.error||window.__jollyWait>20)){document.documentElement.innerHTML='<body style=\"margin:0;background:#000;color:#fff;font:6vh sans-serif;display:flex;min-height:100vh;align-items:center;justify-content:center;text-align:center\">This video format can\\'t be played here.<br>Try a YouTube or WebM link.</body>';window.__jollyV=null;return;}"
			+ "if(ad){v.muted=true;if(isFinite(v.duration)&&v.duration>0)v.currentTime=v.duration;v.playbackRate=16;return;}"
			+ "if(v.playbackRate!==1)v.playbackRate=1;"
			+ "if(!yt&&!v.dataset.jollySeek&&isFinite(v.duration)&&v.duration>0){v.dataset.jollySeek=1;v.currentTime=" + elapsed + "%v.duration;}"
			// YouTube's layout traps a fixed-position video inside its player box, so lift the video out of the page
			+ "if(v.parentNode!==document.body)document.body.appendChild(v);"
			+ "for(var c of document.body.children)if(c!==v&&c.tagName!=='STYLE'&&c.tagName!=='SCRIPT')c.style.setProperty('visibility','hidden','important');"
			+ "if(!document.getElementById('jollytv')){var s=document.createElement('style');s.id='jollytv';"
			+ "s.textContent='html,body{overflow:hidden!important;background:#000!important}"
			+ "video{position:fixed!important;left:0!important;top:0!important;width:100vw!important;height:100vh!important;"
			+ "z-index:2147483647!important;object-fit:contain!important;background:#000!important}';"
			+ "document.head.appendChild(s);}"
			+ "v.loop=!yt;v.muted=false;v.volume=" + String.format(java.util.Locale.ROOT, "%.3f", volume) + ";if(v.paused&&!v.ended)v.play();"
			+ "})();";
	}

	private static void close(Video v) {
		Minecraft.getInstance().getTextureManager().release(v.texture);
		// silence first: closing the Chromium tab is asynchronous and the sound can run on until it finishes
		v.browser.getCefBrowser().executeJavaScript("document.querySelectorAll('video,audio').forEach(function(m){m.muted=true;m.pause();});", "", 0);
		v.browser.close();
	}

	/** How many TV videos this client is playing right now. */
	public static int playing() {
		return VIDEOS.size();
	}

	public static void clear() {
		VIDEOS.values().forEach(TvVideos::close);
		VIDEOS.clear();
	}
}
