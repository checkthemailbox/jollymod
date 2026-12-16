package dev.jolly.client.phone.apps;

import dev.jolly.client.phone.CameraFeed;
import dev.jolly.client.phone.Canvas;
import dev.jolly.client.phone.PhoneApp;
import dev.jolly.client.phone.PhoneScreen;
import dev.jolly.client.phone.PhoneState;
import dev.jolly.client.phone.Ui;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

/** Photos taken with the Camera app (saved in .minecraft/jollymod/photos). */
public class PhotosApp extends PhoneApp {
	/** Small LRU cache of decoded photos, downscaled so a big library stays cheap. */
	private static final Map<String, BufferedImage> CACHE = new LinkedHashMap<>(16, 0.75F, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> e) {
			return size() > 48;
		}
	};
	private File[] files = new File[0];
	private int viewing = -1;
	private double scroll;

	public PhotosApp() {
		super("Photos", "photos", 0xFFFFFFFF);
	}

	@Override
	public void open() {
		File[] f = CameraFeed.photoDir().listFiles((d, n) -> n.toLowerCase().endsWith(".png"));
		files = f == null ? new File[0] : f;
		Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
		viewing = -1;
	}

	@Override
	public boolean back() {
		if (viewing < 0) return false;
		viewing = -1;
		return true;
	}

	static BufferedImage load(File f, int maxSide) {
		String key = f.getAbsolutePath() + "@" + maxSide;
		BufferedImage cached = CACHE.get(key);
		if (cached != null) return cached;
		try {
			BufferedImage src = ImageIO.read(f);
			if (src == null) return null;
			float k = Math.min(1F, maxSide / (float) Math.max(src.getWidth(), src.getHeight()));
			BufferedImage out = new BufferedImage(Math.max(1, Math.round(src.getWidth() * k)), Math.max(1, Math.round(src.getHeight() * k)), BufferedImage.TYPE_INT_RGB);
			Graphics2D g = out.createGraphics();
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g.drawImage(src, 0, 0, out.getWidth(), out.getHeight(), null);
			g.dispose();
			Canvas.swizzled(out);
			CACHE.put(key, out);
			return out;
		} catch (Exception e) {
			return null;
		}
	}

	/** Centre-cropped square thumbnail with rounded corners. */
	static void drawThumb(Canvas g, File f, float x, float y, float size) {
		BufferedImage img = load(f, 256);
		if (img == null) return;
		var clip = g.g2.getClip();
		g.g2.clip(new java.awt.geom.RoundRectangle2D.Float(x, y, size, size, 12, 12));
		float k = size / Math.min(img.getWidth(), img.getHeight());
		float dw = img.getWidth() * k, dh = img.getHeight() * k;
		g.image(img, x + (size - dw) / 2, y + (size - dh) / 2, dw, dh);
		g.g2.setClip(clip);
	}

	@Override
	public boolean lightStatusBar() {
		return viewing >= 0 || Ui.dark();
	}

	@Override
	public void draw(Canvas g, int w, int h, double mx, double my, float delta) {
		if (viewing >= 0 && viewing < files.length) {
			g.fill(0, 0, w, h, 0xFF000000);
			BufferedImage img = load(files[viewing], 1024);
			if (img != null) {
				float dh = w * img.getHeight() / (float) img.getWidth();
				g.image(img, 0, (h - dh) / 2, w, dh);
			}
			Ui.text(g, "‹ Library", 8, PhoneScreen.STATUS_H + 4, Ui.BLUE, 0.95F);
			Ui.centered(g, (viewing + 1) + " of " + files.length, w / 2F, h - 30, 0xFFB0B0B5, 0.65F);
			return;
		}
		int top = header(g, w, "Photos", null);
		Ui.text(g, files.length + (files.length == 1 ? " photo" : " photos"), 12, top - 4, Ui.sub(), 0.68F);
		if (files.length == 0) Ui.centered(g, "Take one with the Camera app!", w / 2F, top + 40, Ui.sub(), 0.85F);
		float cell = (w - 4) / 3F;
		g.enableScissor(0, top + 6, w, h - 12);
		for (int i = 0; i < files.length; i++) {
			float x = 1 + (i % 3) * (cell + 1), y = top + 6 + (i / 3) * (cell + 1) - (float) scroll;
			if (y + cell < top || y > h) continue;
			BufferedImage img = load(files[i], 256);
			if (img == null) continue;
			float k = cell / Math.min(img.getWidth(), img.getHeight());
			var clip = g.g2.getClip();
			g.g2.clip(new java.awt.geom.Rectangle2D.Float(x, y, cell, cell));
			g.image(img, x + (cell - img.getWidth() * k) / 2, y + (cell - img.getHeight() * k) / 2, img.getWidth() * k, img.getHeight() * k);
			g.g2.setClip(clip);
		}
		g.disableScissor();
	}

	@Override
	public boolean click(double mx, double my, int button) {
		if (viewing >= 0) {
			if (my < PhoneScreen.STATUS_H + 16) return back();
			viewing = Math.max(0, Math.min(files.length - 1, viewing + (mx > PhoneScreen.W / 2F ? 1 : -1)));
			return true;
		}
		int top = PhoneScreen.STATUS_H + 34 + 6;
		float cell = (PhoneScreen.W - 4) / 3F;
		int idx = (int) ((my - top + scroll) / (cell + 1)) * 3 + (int) (mx / (cell + 1));
		if (my >= top && idx >= 0 && idx < files.length) {
			viewing = idx;
			PhoneState.click();
		}
		return true;
	}

	@Override
	public boolean scroll(double mx, double my, double amount) {
		scroll = Math.max(0, scroll - amount * 24);
		return true;
	}
}
