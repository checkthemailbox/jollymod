package dev.jolly.client.phone;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Anti-aliased Java2D drawing surface for the phone UI. It keeps the small subset of the
 * GuiGraphics API the apps use (fill, fillGradient, scissor, pose push/translate/scale), so the
 * apps draw the same way but come out smooth, at the real pixel resolution of the screen.
 */
public final class Canvas {
	public final Graphics2D g2;
	private final Deque<AffineTransform> transforms = new ArrayDeque<>();
	private final Deque<Shape> clips = new ArrayDeque<>();

	public Canvas(BufferedImage target, float pixelsPerUnit) {
		g2 = target.createGraphics();
		g2.setComposite(AlphaComposite.Src);
		g2.setColor(new Color(0, true));
		g2.fillRect(0, 0, target.getWidth(), target.getHeight());
		g2.setComposite(AlphaComposite.SrcOver);
		g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
		g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
		g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g2.scale(pixelsPerUnit, pixelsPerUnit);
	}

	/**
	 * Every colour drawn on a Canvas comes through here with red and blue swapped, so the finished int pixels
	 * already have the byte order of a NativeImage and upload as one bulk copy (see CanvasTexture.end).
	 */
	public static Color color(int argb) {
		return new Color(swapRB(argb), true);
	}

	public static int swapRB(int c) {
		return (c & 0xFF00FF00) | ((c >> 16) & 0xFF) | ((c & 0xFF) << 16);
	}

	/** Swaps red and blue in place in an image's int pixels, so it can be drawn on a Canvas (see {@link #color}). */
	public static BufferedImage swizzled(BufferedImage img) {
		int[] px = ((java.awt.image.DataBufferInt) img.getRaster().getDataBuffer()).getData();
		for (int i = 0; i < px.length; i++) px[i] = swapRB(px[i]);
		return img;
	}

	public void fill(int x0, int y0, int x1, int y1, int argb) {
		fill((float) x0, y0, x1, y1, argb);
	}

	public void fill(float x0, float y0, float x1, float y1, int argb) {
		g2.setColor(color(argb));
		g2.fill(new Rectangle2D.Float(Math.min(x0, x1), Math.min(y0, y1), Math.abs(x1 - x0), Math.abs(y1 - y0)));
	}

	public void fillGradient(int x0, int y0, int x1, int y1, int top, int bottom) {
		g2.setPaint(new GradientPaint(0, y0, color(top), 0, y1, color(bottom)));
		g2.fill(new Rectangle2D.Float(x0, y0, x1 - x0, y1 - y0));
	}

	public void enableScissor(int x0, int y0, int x1, int y1) {
		clips.push(g2.getClip() == null ? new Rectangle2D.Float(-1e5F, -1e5F, 2e5F, 2e5F) : g2.getClip());
		g2.clip(new Rectangle2D.Float(x0, y0, x1 - x0, y1 - y0));
	}

	public void disableScissor() {
		g2.setClip(clips.isEmpty() ? null : clips.pop());
	}

	/** Mirrors {@code GuiGraphics.pose()} so app code reads the same. */
	public Canvas pose() {
		return this;
	}

	public void pushMatrix() {
		transforms.push(g2.getTransform());
	}

	public void popMatrix() {
		g2.setTransform(transforms.pop());
	}

	public void translate(float x, float y) {
		g2.translate(x, y);
	}

	public void scale(float x, float y) {
		g2.scale(x, y);
	}

	public void image(BufferedImage img, float x, float y, float w, float h) {
		g2.drawImage(img, new AffineTransform(w / img.getWidth(), 0, 0, h / img.getHeight(), x, y), null);
	}

	public void dispose() {
		g2.dispose();
	}
}
