package dev.jolly.client.phone;

import java.awt.BasicStroke;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.GraphicsEnvironment;
import java.awt.font.FontRenderContext;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Drawing helpers for the iOS look: smooth shapes, a real system font, colors and app icons. */
public final class Ui {
	private Ui() {}

	public static final int BLUE = 0xFF0A84FF, GREEN = 0xFF30D158, RED = 0xFFFF453A, ORANGE = 0xFFFF9F0A, YELLOW = 0xFFFFD60A,
		PURPLE = 0xFFBF5AF2, PINK = 0xFFFF375F, TEAL = 0xFF40C8E0, GRAY = 0xFF8E8E93, INDIGO = 0xFF5E5CE6;

	// ---------------------------------------------------------------- font

	/** First installed font that looks like iOS; Java's SansSerif otherwise. Fonts are not bundled. */
	private static final String FAMILY = pickFamily();
	private static final FontRenderContext FRC = new FontRenderContext(null, true, true);
	private static final Map<Integer, Font> FONTS = new HashMap<>();

	private static String pickFamily() {
		try {
			Set<String> installed = Set.of(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
			for (String f : List.of("SF Pro Text", "SF Pro Display", "Helvetica Neue", "Inter", "Segoe UI Variable Text", "Segoe UI",
				"Roboto", "Noto Sans", "Cantarell", "Ubuntu", "DejaVu Sans")) {
				if (installed.contains(f)) return f;
			}
		} catch (Throwable ignored) {
			// no font list (very minimal JRE): fall through
		}
		return Font.SANS_SERIF;
	}

	/** Text "scale" 1 matches the old Minecraft-font size (9 px line). Big text is semibold, like iOS titles. */
	public static Font font(float scale) {
		float size = 9.4F * scale;
		int key = Math.round(size * 20) * 2 + (scale >= 1.3F ? 1 : 0);
		return FONTS.computeIfAbsent(key, k -> new Font(FAMILY, (k & 1) == 1 ? Font.BOLD : Font.PLAIN, 1).deriveFont(size));
	}

	public static boolean dark() {
		return PhoneState.settings.darkMode;
	}

	public static int bg() { return dark() ? 0xFF000000 : 0xFFF2F2F7; }
	public static int card() { return dark() ? 0xFF1C1C1E : 0xFFFFFFFF; }
	public static int text() { return dark() ? 0xFFFFFFFF : 0xFF000000; }
	public static int sub() { return dark() ? 0xFF98989F : 0xFF6C6C70; }
	public static int sep() { return dark() ? 0xFF38383A : 0xFFD1D1D6; }

	// ---------------------------------------------------------------- shapes

	public static void round(Canvas g, float x, float y, float w, float h, float r, int color) {
		r = Math.min(r, Math.min(w, h) / 2);
		g.g2.setColor(Canvas.color(color));
		g.g2.fill(new RoundRectangle2D.Float(x, y, w, h, r * 2, r * 2));
	}

	public static void circle(Canvas g, float cx, float cy, float r, int color) {
		g.g2.setColor(Canvas.color(color));
		g.g2.fill(new Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
	}

	/** iOS "continuous corner" rounded square (superellipse-ish), used for app icons. */
	public static Path2D squircle(float x, float y, float s) {
		Path2D p = new Path2D.Float();
		float k = s * 0.5F, c = s * 0.06F; // control-point pull: flatter sides than a plain rounded rect
		p.moveTo(x + k, y);
		p.curveTo(x + s - c, y, x + s, y + c, x + s, y + k);
		p.curveTo(x + s, y + s - c, x + s - c, y + s, x + k, y + s);
		p.curveTo(x + c, y + s, x, y + s - c, x, y + k);
		p.curveTo(x, y + c, x + c, y, x + k, y);
		p.closePath();
		return p;
	}

	public static void line(Canvas g, float x0, float y0, float x1, float y1, float width, int color) {
		g.g2.setColor(Canvas.color(color));
		g.g2.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.g2.draw(new Line2D.Float(x0, y0, x1, y1));
	}

	// ---------------------------------------------------------------- text

	public static void text(Canvas g, String s, float x, float y, int color, float scale) {
		if (s.isEmpty()) return;
		g.g2.setColor(Canvas.color(color));
		g.g2.setFont(font(scale));
		// glyph vectors, not drawString: Java2D's text shaper would bind to the HarfBuzz inside LWJGL's freetype and crash
		s = drawable(s, scale);
		if (!s.isEmpty()) g.g2.drawGlyphVector(font(scale).createGlyphVector(FRC, s), x, y + 7.2F * scale);
	}

	public static void centered(Canvas g, String s, float cx, float y, int color, float scale) {
		text(g, s, cx - width(s, scale) / 2F, y, color, scale);
	}

	public static int width(String s, float scale) {
		return (int) Math.ceil(widthF(s, scale));
	}

	/** Drops characters the font has no glyph for (mostly emoji), which would otherwise draw as boxes. */
	private static String drawable(String s, float scale) {
		Font f = font(scale);
		if (f.canDisplayUpTo(s) < 0) return s;
		StringBuilder b = new StringBuilder();
		s.codePoints().filter(f::canDisplay).forEach(b::appendCodePoint);
		return b.toString().strip();
	}

	public static float widthF(String s, float scale) {
		s = drawable(s, scale);
		return s.isEmpty() ? 0 : (float) font(scale).createGlyphVector(FRC, s).getLogicalBounds().getWidth();
	}

	public static String ellipsize(String s, int maxWidth, float scale) {
		if (widthF(s, scale) <= maxWidth) return s;
		while (s.length() > 1 && widthF(s + "…", scale) > maxWidth) s = s.substring(0, s.length() - 1);
		return s + "…";
	}

	/** Greedy word wrap to lines no wider than maxWidth at this text scale. */
	public static List<String> wrap(String s, float maxWidth, float scale) {
		List<String> lines = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : s.split(" ", -1)) {
			String next = line.isEmpty() ? word : line + " " + word;
			if (widthF(next, scale) <= maxWidth || line.isEmpty()) {
				line.setLength(0);
				line.append(next);
				// a single word wider than the line: hard-break it
				while (widthF(line.toString(), scale) > maxWidth && line.length() > 1) {
					int cut = line.length() - 1;
					while (cut > 1 && widthF(line.substring(0, cut), scale) > maxWidth) cut--;
					lines.add(line.substring(0, cut));
					line.delete(0, cut);
				}
			} else {
				lines.add(line.toString());
				line.setLength(0);
				line.append(word);
			}
		}
		lines.add(line.toString());
		return lines;
	}

	// ---------------------------------------------------------------- colors & misc

	public static int mix(int a, int b, float t) {
		int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF, aa = a >>> 24;
		int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF, ba = b >>> 24;
		return (int) (aa + (ba - aa) * t) << 24 | (int) (ar + (br - ar) * t) << 16 | (int) (ag + (bg - ag) * t) << 8 | (int) (ab + (bb - ab) * t);
	}

	public static int alpha(int color, float a) {
		return ((int) ((color >>> 24) * a) << 24) | (color & 0xFFFFFF);
	}

	public static boolean in(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && my >= y && mx < x + w && my < y + h;
	}

	public static String time() {
		return LocalTime.now().format(DateTimeFormatter.ofPattern(PhoneState.settings.clock24h ? "HH:mm" : "h:mm"));
	}

	/** iOS-style toggle switch (22 x 13 phone units). */
	/** Thin-stroke toolbar symbols (SF Symbols style), centred on (cx, cy). Fonts rarely have these glyphs. */
	public static void symbol(Canvas g, String kind, float cx, float cy, float s, int color) {
		var g2 = g.g2;
		g2.setColor(Canvas.color(color));
		g2.setStroke(new java.awt.BasicStroke(s * 0.12F, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
		float h = s / 2;
		Path2D p = new Path2D.Float();
		switch (kind) {
			case "back", "forward" -> {
				float d = kind.equals("back") ? 1 : -1;
				p.moveTo(cx + d * h * 0.35F, cy - h * 0.8F);
				p.lineTo(cx - d * h * 0.4F, cy);
				p.lineTo(cx + d * h * 0.35F, cy + h * 0.8F);
			}
			case "home" -> {
				p.moveTo(cx - h * 0.9F, cy - h * 0.05F);
				p.lineTo(cx, cy - h * 0.85F);
				p.lineTo(cx + h * 0.9F, cy - h * 0.05F);
				p.moveTo(cx - h * 0.62F, cy - h * 0.3F);
				p.lineTo(cx - h * 0.62F, cy + h * 0.8F);
				p.lineTo(cx + h * 0.62F, cy + h * 0.8F);
				p.lineTo(cx + h * 0.62F, cy - h * 0.3F);
			}
			case "star" -> {
				for (int i = 0; i < 10; i++) {
					double a = -Math.PI / 2 + i * Math.PI / 5;
					float r = i % 2 == 0 ? h * 0.95F : h * 0.42F;
					if (i == 0) p.moveTo(cx + Math.cos(a) * r, cy + Math.sin(a) * r);
					else p.lineTo(cx + Math.cos(a) * r, cy + Math.sin(a) * r);
				}
				p.closePath();
			}
			default -> { // reload: open circle with an arrow head
				float r = h * 0.75F;
				p.append(new java.awt.geom.Arc2D.Float(cx - r, cy - r, r * 2, r * 2, 70, 290, java.awt.geom.Arc2D.OPEN), false);
				float ax = cx + r * (float) Math.cos(Math.toRadians(70)), ay = cy - r * (float) Math.sin(Math.toRadians(70));
				p.moveTo(ax - h * 0.45F, ay - h * 0.3F);
				p.lineTo(ax, ay);
				p.lineTo(ax - h * 0.35F, ay + h * 0.4F);
			}
		}
		g2.draw(p);
	}

	public static void toggle(Canvas g, int x, int y, boolean on) {
		round(g, x, y, 22, 13, 6.5F, on ? GREEN : (dark() ? 0xFF39393D : 0xFFE9E9EA));
		circle(g, on ? x + 15.5F : x + 6.5F, y + 6.5F, 5.4F, 0x30000000);
		circle(g, on ? x + 15.5F : x + 6.5F, y + 6.3F, 5.2F, 0xFFFFFFFF);
	}

	// ---------------------------------------------------------------- app icons

	/** A full app icon: gradient squircle background plus the app's symbol. */
	private static final Map<String, java.awt.image.BufferedImage> ICONS = new java.util.concurrent.ConcurrentHashMap<>();

	public static void icon(Canvas g, String kind, int color, float x, float y, float s) {
		var tx = g.g2.getTransform();
		if (kind.equals("clock")) { // live hands: drawn fresh every frame
			drawIcon(g, kind, color, x, y, s);
			return;
		}
		// everything else is static: rasterise once per size, then blit (Java2D shapes are the phone's main cost)
		double k = tx.getScaleX();
		int ds = (int) Math.ceil(s * k) + 1;
		if (ICONS.size() > 256) ICONS.clear();
		var img = ICONS.computeIfAbsent(kind + color + "@" + Math.round(s * k * 8), key -> {
			var b = new java.awt.image.BufferedImage(ds, ds, java.awt.image.BufferedImage.TYPE_INT_ARGB);
			Canvas c = new Canvas(b, (float) k);
			drawIcon(c, kind, color, 0, 0, s);
			c.dispose();
			return b;
		});
		g.g2.setTransform(new java.awt.geom.AffineTransform());
		g.g2.drawImage(img, (int) Math.round(tx.getTranslateX() + x * k), (int) Math.round(tx.getTranslateY() + y * tx.getScaleY()), null);
		g.g2.setTransform(tx);
	}

	private static void drawIcon(Canvas g, String kind, int color, float x, float y, float s) {
		Path2D shape = squircle(x, y, s);
		int top = switch (kind) {
			case "photos", "notes" -> 0xFFFFFFFF;
			case "clock", "calculator" -> 0xFF1C1C1E;
			default -> mix(color, 0xFFFFFFFF, 0.28F);
		};
		int bottom = switch (kind) {
			case "photos", "notes" -> 0xFFF2F2F2;
			case "clock", "calculator" -> 0xFF000000;
			default -> mix(color, 0xFF000000, 0.08F);
		};
		g.g2.setPaint(new GradientPaint(0, y, Canvas.color(top), 0, y + s, Canvas.color(bottom)));
		g.g2.fill(shape);
		var clip = g.g2.getClip();
		g.g2.clip(shape);
		glyph(g, kind, x, y, s);
		g.g2.setClip(clip);
	}

	/** The white symbol inside an icon, drawn in an s x s box. */
	public static void glyph(Canvas g, String kind, float x, float y, float s) {
		int w = 0xFFFFFFFF;
		float c = x + s / 2, m = y + s / 2;
		switch (kind) {
			case "messages" -> {
				g.g2.setColor(Canvas.color(w));
				g.g2.fill(new Ellipse2D.Float(x + s * 0.17F, y + s * 0.22F, s * 0.66F, s * 0.52F));
				Path2D tail = new Path2D.Float();
				tail.moveTo(x + s * 0.27F, y + s * 0.62F);
				tail.quadTo(x + s * 0.26F, y + s * 0.76F, x + s * 0.17F, y + s * 0.8F);
				tail.quadTo(x + s * 0.36F, y + s * 0.79F, x + s * 0.43F, y + s * 0.7F);
				tail.closePath();
				g.g2.fill(tail);
			}
			case "browser" -> {
				circle(g, c, m, s * 0.38F, w);
				g.g2.setColor(Canvas.color(0x55A0A0A8));
				g.g2.setStroke(new BasicStroke(s * 0.012F));
				for (int i = 0; i < 24; i++) {
					double a = i * Math.PI / 12;
					float r0 = s * (i % 2 == 0 ? 0.3F : 0.33F);
					g.g2.draw(new Line2D.Double(c + Math.cos(a) * r0, m + Math.sin(a) * r0, c + Math.cos(a) * s * 0.36, m + Math.sin(a) * s * 0.36));
				}
				// compass needle: red half points north-east
				double a = Math.toRadians(-45);
				float len = s * 0.26F, half = s * 0.05F;
				float nx = (float) Math.cos(a), ny = (float) Math.sin(a), px = -ny, py = nx;
				Path2D red = new Path2D.Float();
				red.moveTo(c + nx * len, m + ny * len);
				red.lineTo(c + px * half, m + py * half);
				red.lineTo(c - px * half, m - py * half);
				red.closePath();
				g.g2.setColor(Canvas.color(0xFFFF3B30));
				g.g2.fill(red);
				Path2D white = new Path2D.Float();
				white.moveTo(c - nx * len, m - ny * len);
				white.lineTo(c + px * half, m + py * half);
				white.lineTo(c - px * half, m - py * half);
				white.closePath();
				g.g2.setColor(Canvas.color(0xFFD9D9DE));
				g.g2.fill(white);
			}
			case "settings" -> {
				Path2D gear = new Path2D.Float();
				int teeth = 12;
				for (int i = 0; i < teeth * 2; i++) {
					double a = i * Math.PI / teeth;
					float r = s * (i % 2 == 0 ? 0.38F : 0.31F);
					float px = (float) (c + Math.cos(a) * r), py = (float) (m + Math.sin(a) * r);
					if (i == 0) gear.moveTo(px, py);
					else gear.lineTo(px, py);
				}
				gear.closePath();
				g.g2.setColor(Canvas.color(0xFF3A3A3C));
				g.g2.fill(gear);
				circle(g, c, m, s * 0.25F, 0xFF8E8E93);
				circle(g, c, m, s * 0.1F, 0xFF3A3A3C);
			}
			case "people" -> {
				circle(g, c, y + s * 0.4F, s * 0.15F, w);
				g.g2.setColor(Canvas.color(w));
				g.g2.fill(new Ellipse2D.Float(c - s * 0.3F, y + s * 0.6F, s * 0.6F, s * 0.5F));
			}
			case "teleport" -> {
				g.g2.setStroke(new BasicStroke(s * 0.05F));
				g.g2.setColor(Canvas.color(0xB0FFFFFF));
				g.g2.draw(new Ellipse2D.Float(c - s * 0.32F, m - s * 0.32F, s * 0.64F, s * 0.64F));
				g.g2.setColor(Canvas.color(w));
				g.g2.draw(new Ellipse2D.Float(c - s * 0.19F, m - s * 0.19F, s * 0.38F, s * 0.38F));
				circle(g, c, m, s * 0.07F, w);
			}
			case "camera" -> {
				round(g, x + s * 0.16F, y + s * 0.32F, s * 0.68F, s * 0.44F, s * 0.08F, 0xFF2C2C2E);
				round(g, c - s * 0.12F, y + s * 0.25F, s * 0.24F, s * 0.12F, s * 0.04F, 0xFF2C2C2E);
				circle(g, c, y + s * 0.54F, s * 0.15F, 0xFF8E8E93);
				circle(g, c, y + s * 0.54F, s * 0.1F, 0xFF1C1C1E);
				circle(g, c - s * 0.03F, y + s * 0.51F, s * 0.03F, 0x80FFFFFF);
			}
			case "photos" -> {
				int[] cols = {0xD0FF9F0A, 0xD0FFD60A, 0xD030D158, 0xD040C8E0, 0xD00A84FF, 0xD05E5CE6, 0xD0BF5AF2, 0xD0FF375F};
				for (int i = 0; i < 8; i++) {
					var t = g.g2.getTransform();
					g.g2.rotate(i * Math.PI / 4, c, m);
					g.g2.setColor(Canvas.color(cols[i]));
					g.g2.fill(new Ellipse2D.Float(c - s * 0.09F, m - s * 0.36F, s * 0.18F, s * 0.3F));
					g.g2.setTransform(t);
				}
			}
			case "weather" -> {
				circle(g, x + s * 0.4F, y + s * 0.4F, s * 0.16F, YELLOW);
				g.g2.setColor(Canvas.color(w));
				g.g2.fill(new RoundRectangle2D.Float(x + s * 0.24F, y + s * 0.5F, s * 0.56F, s * 0.2F, s * 0.2F, s * 0.2F));
				circle(g, x + s * 0.44F, y + s * 0.52F, s * 0.13F, w);
				circle(g, x + s * 0.6F, y + s * 0.5F, s * 0.1F, w);
			}
			case "clock" -> {
				circle(g, c, m, s * 0.4F, w);
				g.g2.setColor(Canvas.color(0xFF1C1C1E));
				g.g2.setStroke(new BasicStroke(s * 0.02F));
				for (int i = 0; i < 12; i++) {
					double a = i * Math.PI / 6;
					g.g2.draw(new Line2D.Double(c + Math.cos(a) * s * 0.32, m + Math.sin(a) * s * 0.32, c + Math.cos(a) * s * 0.37, m + Math.sin(a) * s * 0.37));
				}
				LocalTime now = LocalTime.now();
				double ha = (now.getHour() % 12 + now.getMinute() / 60.0) * Math.PI / 6 - Math.PI / 2;
				double ma = now.getMinute() * Math.PI / 30 - Math.PI / 2;
				line(g, c, m, (float) (c + Math.cos(ha) * s * 0.18), (float) (m + Math.sin(ha) * s * 0.18), s * 0.045F, 0xFF1C1C1E);
				line(g, c, m, (float) (c + Math.cos(ma) * s * 0.28), (float) (m + Math.sin(ma) * s * 0.28), s * 0.035F, 0xFF1C1C1E);
				circle(g, c, m, s * 0.03F, ORANGE);
			}
			case "calculator" -> {
				for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++)
					circle(g, x + s * (0.27F + i * 0.23F), y + s * (0.27F + j * 0.23F), s * 0.09F, j == 0 && i == 2 ? ORANGE : (j == 0 ? 0xFFA5A5A5 : 0xFF505050));
			}
			case "notes" -> {
				g.fill(x, y, x + s, y + s * 0.26F, 0xFFFFD60A);
				for (int i = 0; i < 4; i++) g.fill(x + s * 0.14F, y + s * (0.42F + i * 0.13F), x + s * 0.86F, y + s * (0.42F + i * 0.13F) + s * 0.015F, 0xFFC7C7CC);
			}
			case "santa" -> {
				Path2D hat = new Path2D.Float();
				hat.moveTo(x + s * 0.22F, y + s * 0.64F);
				hat.curveTo(x + s * 0.3F, y + s * 0.3F, x + s * 0.55F, y + s * 0.18F, x + s * 0.74F, y + s * 0.3F);
				hat.lineTo(x + s * 0.68F, y + s * 0.42F);
				hat.curveTo(x + s * 0.7F, y + s * 0.5F, x + s * 0.74F, y + s * 0.58F, x + s * 0.78F, y + s * 0.64F);
				hat.closePath();
				g.g2.setColor(Canvas.color(0xFFC81E1E));
				g.g2.fill(hat);
				round(g, x + s * 0.18F, y + s * 0.6F, s * 0.64F, s * 0.14F, s * 0.07F, w);
				circle(g, x + s * 0.74F, y + s * 0.3F, s * 0.08F, w);
			}
			case "jabba" -> {
				g.g2.setColor(Canvas.color(0xFF3F5E1F));
				g.g2.fill(new Ellipse2D.Float(x + s * 0.12F, y + s * 0.5F, s * 0.76F, s * 0.36F));
				g.g2.fill(new Ellipse2D.Float(x + s * 0.24F, y + s * 0.18F, s * 0.52F, s * 0.56F));
				circle(g, x + s * 0.38F, y + s * 0.37F, s * 0.07F, 0xFFFFC23C);
				circle(g, x + s * 0.62F, y + s * 0.37F, s * 0.07F, 0xFFFFC23C);
				circle(g, x + s * 0.38F, y + s * 0.37F, s * 0.03F, 0xFF000000);
				circle(g, x + s * 0.62F, y + s * 0.37F, s * 0.03F, 0xFF000000);
				line(g, x + s * 0.32F, y + s * 0.56F, x + s * 0.68F, y + s * 0.56F, s * 0.04F, 0xFFD9C48A);
			}
			case "city" -> { // three towers, one with a palm in front
				for (int i = 0; i < 3; i++) {
					float bx = x + s * (0.2F + i * 0.21F), top = y + s * new float[] {0.42F, 0.22F, 0.36F}[i];
					g.fill(bx, top, bx + s * 0.18F, y + s * 0.8F, w);
					for (float v = top + s * 0.06F; v < y + s * 0.7F; v += s * 0.11F) for (int u = 0; u < 2; u++) g.fill(bx + s * (0.035F + u * 0.075F), v, bx + s * (0.07F + u * 0.075F), v + s * 0.055F, 0xFFFF5FB8);
				}
			}
			case "eats" -> { // a bag with a smile
				round(g, x + s * 0.26F, y + s * 0.34F, s * 0.48F, s * 0.46F, s * 0.05F, w);
				line(g, x + s * 0.38F, y + s * 0.36F, x + s * 0.38F, y + s * 0.24F, s * 0.045F, w);
				line(g, x + s * 0.62F, y + s * 0.36F, x + s * 0.62F, y + s * 0.24F, s * 0.045F, w);
				line(g, x + s * 0.38F, y + s * 0.24F, x + s * 0.62F, y + s * 0.24F, s * 0.045F, w);
				line(g, x + s * 0.38F, y + s * 0.58F, x + s * 0.5F, y + s * 0.67F, s * 0.05F, 0xFFE8442E);
				line(g, x + s * 0.5F, y + s * 0.67F, x + s * 0.62F, y + s * 0.58F, s * 0.05F, 0xFFE8442E);
			}
			case "race" -> { // a chequered flag
				line(g, x + s * 0.28F, y + s * 0.2F, x + s * 0.28F, y + s * 0.82F, s * 0.05F, w);
				for (int i = 0; i < 4; i++) for (int j = 0; j < 3; j++)
					g.fill(x + s * (0.31F + i * 0.115F), y + s * (0.22F + j * 0.115F), x + s * (0.425F + i * 0.115F), y + s * (0.335F + j * 0.115F), (i + j) % 2 == 0 ? w : 0xFF1C1C1E);
			}
			case "roadside" -> { // a fuel pump with its hose and a drop
				round(g, x + s * 0.24F, y + s * 0.22F, s * 0.34F, s * 0.6F, s * 0.05F, w);
				g.fill(x + s * 0.3F, y + s * 0.3F, x + s * 0.52F, y + s * 0.44F, 0xFF2E9E4F);
				g.fill(x + s * 0.18F, y + s * 0.8F, x + s * 0.64F, y + s * 0.86F, w);
				line(g, x + s * 0.58F, y + s * 0.34F, x + s * 0.72F, y + s * 0.4F, s * 0.05F, w);
				line(g, x + s * 0.72F, y + s * 0.4F, x + s * 0.72F, y + s * 0.66F, s * 0.05F, w);
				line(g, x + s * 0.72F, y + s * 0.66F, x + s * 0.64F, y + s * 0.72F, s * 0.05F, w);
			}
			case "steve" -> { // a face of a few pixels, with white eyes
				float px = s * 0.09F, fx = x + s * 0.14F, fy = y + s * 0.14F;
				g.fill(fx, fy, fx + px * 8, fy + px * 8, 0xFFB4846D);
				g.fill(fx, fy, fx + px * 8, fy + px * 2, 0xFF2B1E0D);
				for (float at : new float[] {1, 5}) g.fill(fx + px * at, fy + px * 4, fx + px * (at + 2), fy + px * 5, w);
				g.fill(fx + px * 2, fy + px * 6, fx + px * 6, fy + px * 7, 0xFF774235);
			}
			case "ride" -> { // a car from the side, its lights and wheels green
				Path2D car = new Path2D.Float();
				car.moveTo(x + s * 0.1F, y + s * 0.62F);
				car.curveTo(x + s * 0.12F, y + s * 0.48F, x + s * 0.26F, y + s * 0.47F, x + s * 0.34F, y + s * 0.45F);
				car.curveTo(x + s * 0.44F, y + s * 0.28F, x + s * 0.7F, y + s * 0.28F, x + s * 0.78F, y + s * 0.44F);
				car.curveTo(x + s * 0.9F, y + s * 0.46F, x + s * 0.92F, y + s * 0.52F, x + s * 0.9F, y + s * 0.62F);
				car.closePath();
				g.g2.setColor(Canvas.color(0xFF76B900));
				g.g2.fill(car);
				line(g, x + s * 0.45F, y + s * 0.44F, x + s * 0.7F, y + s * 0.44F, s * 0.08F, 0xFF111214);
				for (float at : new float[] {0.29F, 0.73F}) {
					circle(g, x + s * at, y + s * 0.64F, s * 0.1F, 0xFF111214);
					circle(g, x + s * at, y + s * 0.64F, s * 0.065F, w);
				}
			}
			case "jabbabag" -> {
				round(g, x + s * 0.34F, y + s * 0.14F, s * 0.32F, s * 0.3F, s * 0.1F, 0xFF5A3A22);
				round(g, x + s * 0.18F, y + s * 0.26F, s * 0.64F, s * 0.6F, s * 0.14F, 0xFF9A6A3C);
				round(g, x + s * 0.18F, y + s * 0.26F, s * 0.64F, s * 0.26F, s * 0.1F, 0xFF7A4F2A);
				round(g, x + s * 0.43F, y + s * 0.46F, s * 0.14F, s * 0.14F, s * 0.03F, 0xFFFFD35A);
			}
			case "jabbacam" -> {
				g.g2.setColor(Canvas.color(0xFF6B8E3A));
				g.g2.fill(new Ellipse2D.Float(x + s * 0.16F, y + s * 0.16F, s * 0.68F, s * 0.72F));
				line(g, x + s * 0.1F, y + s * 0.44F, x + s * 0.9F, y + s * 0.44F, s * 0.08F, 0xFF5A3A22);
				for (float cx : new float[] {0.34F, 0.66F}) {
					circle(g, x + s * cx, y + s * 0.44F, s * 0.16F, 0xFFC9744F);
					circle(g, x + s * cx, y + s * 0.44F, s * 0.11F, 0xFF6FD3F5);
				}
			}
			case "maps" -> {
				g.fill(x, y, x + s, y + s, 0xFFB8E3A6);
				g.fill(x, y + s * 0.62F, x + s, y + s, 0xFF8FD0F5);
				line(g, x - s * 0.1F, y + s * 0.85F, x + s * 1.1F, y + s * 0.2F, s * 0.1F, 0xFFFFFFFF);
				line(g, x + s * 0.3F, y - s * 0.1F, x + s * 0.45F, y + s * 1.1F, s * 0.07F, 0xFFFFD60A);
				circle(g, x + s * 0.64F, y + s * 0.38F, s * 0.12F, 0xFFFF3B30);
				circle(g, x + s * 0.64F, y + s * 0.38F, s * 0.045F, w);
			}
			default -> circle(g, c, m, s / 4, w);
		}
	}
}
