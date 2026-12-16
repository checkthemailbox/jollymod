package dev.jolly.client.phone;

import java.awt.GradientPaint;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;
import java.awt.RadialGradientPaint;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;

/** Procedural wallpapers drawn with smooth Java2D shapes, most of them with falling snow. */
public final class Wallpapers {
	private Wallpapers() {}

	public static final String[] NAMES = {"Winter Night", "Candy Cane", "Aurora", "Pine Forest", "Cozy Fire", "Ocean Glow"};

	/** Static art per (wallpaper, pixel size): drawn once, then blitted each frame under the animated layer. */
	private static final Map<String, BufferedImage> BASE = new LinkedHashMap<>(8, 0.75F, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> e) {
			return size() > 8;
		}
	};

	public static void draw(Canvas g, int index, int w, int h, float t) {
		int i = Math.floorMod(index, NAMES.length);
		AffineTransform tx = g.g2.getTransform();
		int dw = Math.max(1, (int) Math.round(w * tx.getScaleX())), dh = Math.max(1, (int) Math.round(h * tx.getScaleY()));
		BufferedImage base = BASE.computeIfAbsent(i + ":" + dw + "x" + dh, k -> {
			BufferedImage img = new BufferedImage(dw, dh, BufferedImage.TYPE_INT_ARGB);
			Canvas b = new Canvas(img, 1);
			b.g2.scale(dw / (double) w, dh / (double) h);
			layer(b, i, w, h, 0, true);
			b.dispose();
			return img;
		});
		g.g2.setTransform(AffineTransform.getTranslateInstance(Math.round(tx.getTranslateX()), Math.round(tx.getTranslateY())));
		g.g2.drawImage(base, 0, 0, null);
		g.g2.setTransform(tx);
		layer(g, i, w, h, t, false);
		if (PhoneState.settings.snowOnWallpaper) snow(g, w, h, t);
	}

	private static void layer(Canvas g, int i, int w, int h, float t, boolean base) {
		switch (i) {
			case 0 -> winterNight(g, w, h, t, base);
			case 1 -> { if (base) candyCane(g, w, h); }
			case 2 -> aurora(g, w, h, t, base);
			case 3 -> forest(g, w, h, t, base);
			case 4 -> fire(g, w, h, t, base);
			default -> { if (base) ocean(g, w, h); }
		}
	}

	private static int hash(int i) {
		i ^= i << 13;
		i ^= i >>> 17;
		i ^= i << 5;
		return i & 0x7FFFFFFF;
	}

	private static void glow(Canvas g, float cx, float cy, float r, int color) {
		g.g2.setPaint(new RadialGradientPaint(new Point2D.Float(cx, cy), r, new float[]{0, 1},
			new java.awt.Color[]{Canvas.color(color), Canvas.color(color & 0xFFFFFF)}));
		g.g2.fill(new Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
	}

	/** A filled band from a wavy top edge down to the bottom of the wallpaper. */
	private static void hill(Canvas g, int w, int h, float base, float amp, float freq, float phase, int color) {
		Path2D p = new Path2D.Float();
		p.moveTo(0, h);
		for (int x = 0; x <= w; x += 4) p.lineTo(x, base + Math.sin(x * freq + phase) * amp);
		p.lineTo(w, h);
		p.closePath();
		g.g2.setColor(Canvas.color(color));
		g.g2.fill(p);
	}

	private static void stars(Canvas g, int w, int h, float t, int count) {
		for (int i = 0; i < count; i++) {
			int x = hash(i * 7 + 1) % w, y = hash(i * 13 + 5) % h;
			float tw = (float) (0.5 + 0.5 * Math.sin(t * 0.08 + i));
			Ui.circle(g, x, y, i % 7 == 0 ? 0.9F : 0.55F, Ui.alpha(0xFFFFFFFF, 0.3F + tw * 0.7F));
		}
	}

	private static void winterNight(Canvas g, int w, int h, float t, boolean base) {
		if (!base) {
			stars(g, w, h * 3 / 5, t, 70);
			return;
		}
		g.fillGradient(0, 0, w, h, 0xFF0B1030, 0xFF3A2A6B);
		glow(g, w - 46, 70, 40, 0x40F4F1D8);
		Ui.circle(g, w - 46, 70, 16, 0xFFF4F1D8);
		Ui.circle(g, w - 40, 66, 14, 0xFF1F1D4E);
		hill(g, w, h, h * 0.70F, 14, 0.03F, 0, 0xFFB8C7E8);
		hill(g, w, h, h * 0.80F, 10, 0.05F, 2, 0xFFE8F0FF);
		// little cabin with a lit window
		float cx = 40, cy = h * 0.765F;
		g.fill(cx, cy - 14, cx + 24, cy, 0xFF5A3A28);
		Path2D roof = new Path2D.Float();
		roof.moveTo(cx - 3, cy - 13);
		roof.lineTo(cx + 12, cy - 26);
		roof.lineTo(cx + 27, cy - 13);
		roof.closePath();
		g.g2.setColor(Canvas.color(0xFFF4F8FF));
		g.g2.fill(roof);
		glow(g, cx + 11, cy - 6.5F, 12, 0x60FFC85A);
		g.fill(cx + 8, cy - 9, cx + 14, cy - 4, 0xFFFFC85A);
	}

	private static void candyCane(Canvas g, int w, int h) {
		g.fill(0, 0, w, h, 0xFFF8F4F0);
		g.g2.setColor(Canvas.color(0xFFD3122F));
		for (int s = -h; s < w + h; s += 36) {
			Path2D stripe = new Path2D.Float();
			stripe.moveTo(s, 0);
			stripe.lineTo(s + 16, 0);
			stripe.lineTo(s + 16 + h / 2F, h);
			stripe.lineTo(s + h / 2F, h);
			stripe.closePath();
			g.g2.fill(stripe);
		}
		g.fillGradient(0, 0, w, h, 0x10000000, 0x40000000);
	}

	private static void aurora(Canvas g, int w, int h, float t, boolean base) {
		if (base) {
			g.fillGradient(0, 0, w, h, 0xFF04121C, 0xFF0B2A33);
			hill(g, w, h, h * 0.85F, 6, 0.07F, 0, 0xFFDCE9F2);
			return;
		}
		stars(g, w, h * 4 / 5, t, 40);
		for (int x = 0; x < w; x += 2) {
			double a = Math.sin(x * 0.04 + t * 0.03) * 30 + Math.sin(x * 0.011 + t * 0.017) * 40;
			int top = (int) (h * 0.25 + a);
			g.fillGradient(x, top, x + 2, top + 110, 0x9032FF9E, 0x0032FF9E);
			int top2 = (int) (h * 0.32 + a * 0.6 + 20);
			g.fillGradient(x, top2, x + 2, top2 + 80, 0x60B05CFF, 0x00B05CFF);
		}
	}

	private static void forest(Canvas g, int w, int h, float t, boolean base) {
		if (base) g.fillGradient(0, 0, w, h, 0xFF0E2238, 0xFF29506B);
		else stars(g, w, h * 2 / 5, t, 30);
		int[] xs = {20, 70, 120, 165, 45, 100, 150};
		int[] bases = {300, 310, 295, 305, 350, 345, 355};
		int[] cols = {0xFFFF4040, 0xFFFFD84A, 0xFF4AA8FF, 0xFF4AFF7A};
		for (int i = 0; i < xs.length; i++) {
			int size = i < 4 ? 26 : 34, x = xs[i], b = bases[i] * h / 420;
			if (!base) {
				for (int k = 0; k < 6; k++) {
					int lx = x - size / 3 + hash(i * 31 + k) % (size * 2 / 3), ly = b - size * 2 + 10 + hash(i * 17 + k) % size;
					if (((int) (t / 10) + k + i) % 3 != 0) {
						glow(g, lx, ly, 3.5F, Ui.alpha(cols[(k + i) % 4], 0.5F));
						Ui.circle(g, lx, ly, 1.1F, cols[(k + i) % 4]);
					}
				}
				continue;
			}
			g.g2.setColor(Canvas.color(i < 4 ? 0xFF153A2A : 0xFF0F2A1E));
			for (int layer = 0; layer < 3; layer++) {
				float top = b - size * 2 + layer * size / 2F, half = size / 2F + layer * size / 5F;
				Path2D tri = new Path2D.Float();
				tri.moveTo(x, top);
				tri.lineTo(x + half, top + size);
				tri.lineTo(x - half, top + size);
				tri.closePath();
				g.g2.fill(tri);
			}
			Ui.circle(g, x, b - size * 2 - 1, 2.2F, 0xFFFFE066);
		}
		if (base) hill(g, w, h, h * 0.88F, 3, 0.05F, 1, 0xFFE6EEF8);
	}

	private static void fire(Canvas g, int w, int h, float t, boolean base) {
		if (base) {
			g.fillGradient(0, 0, w, h, 0xFF2A0E08, 0xFF7A2A10);
			glow(g, w / 2F, h - 60, 90, 0x70FF8A30);
			glow(g, w / 2F, h - 60, 45, 0x80FFB040);
			return;
		}
		for (int i = 0; i < 30; i++) {
			float x = hash(i * 11) % w, speed = 0.5F + (hash(i * 3) % 100) / 100F;
			float y = h - ((t * speed * 2 + hash(i * 5) % h) % h);
			Ui.circle(g, x, y, 1.2F, Ui.alpha(0xFFFFB040, y / h));
		}
	}

	private static void ocean(Canvas g, int w, int h) {
		g.g2.setPaint(new GradientPaint(0, 0, Canvas.color(0xFF0A3D91), 0, h, Canvas.color(0xFF00172E)));
		g.g2.fillRect(0, 0, w, h);
		glow(g, w * 0.3F, h * 0.3F, 90, 0x704AA8FF);
		glow(g, w * 0.7F, h * 0.6F, 110, 0x608A5CFF);
	}

	private static void snow(Canvas g, int w, int h, float t) {
		for (int i = 0; i < 70; i++) {
			float speed = 0.3F + (hash(i * 97) % 100) / 140F;
			float y = (t * speed + hash(i * 53) % h) % (h + 10) - 5;
			float x = hash(i * 29) % w + (float) Math.sin(t * 0.03 + i) * 6;
			Ui.circle(g, x, y, i % 5 == 0 ? 1.3F : 0.8F, 0xD0FFFFFF);
		}
	}
}
