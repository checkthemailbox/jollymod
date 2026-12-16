package dev.jolly.client.phone;

import com.mojang.blaze3d.platform.NativeImage;
import dev.jolly.JollyMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryUtil;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

/**
 * A Java2D image uploaded as a GPU texture and drawn 1:1 with real screen pixels, so the phone UI is
 * as sharp as the display allows instead of being stuck on Minecraft's GUI pixel grid.
 */
public final class CanvasTexture {
	private final Identifier id;
	private BufferedImage image;
	private DynamicTexture texture;
	private Canvas canvas;

	public CanvasTexture(String name) {
		this.id = JollyMod.id("dynamic/" + name);
	}

	/** Starts a frame of {@code units} x {@code units} drawing units, rendered at {@code pixelsPerUnit}. */
	public Canvas begin(float unitsW, float unitsH, float pixelsPerUnit) {
		int w = Math.max(1, Math.round(unitsW * pixelsPerUnit)), h = Math.max(1, Math.round(unitsH * pixelsPerUnit));
		if (image == null || image.getWidth() != w || image.getHeight() != h) {
			close();
			image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
			texture = new DynamicTexture(() -> "jollymod canvas", new NativeImage(w, h, false));
			Minecraft.getInstance().getTextureManager().register(id, texture);
		}
		canvas = new Canvas(image, pixelsPerUnit);
		return canvas;
	}

	/** Copies the finished Java2D frame into the GPU texture. */
	public void end() {
		canvas.dispose();
		int[] argb = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
		// colours were stored red/blue-swapped (Canvas.color), so the ints already match NativeImage's RGBA bytes
		MemoryUtil.memIntBuffer(texture.getPixels().getPointer(), argb.length).put(argb);
		texture.upload();
	}

	/** Draws the last frame with its top-left at GUI coordinates (x, y), one texel per screen pixel. */
	public void blit(GuiGraphicsExtractor g, float x, float y) {
		if (image == null) return;
		float gs = (float) Minecraft.getInstance().getWindow().getGuiScale();
		int px = Math.round(x * gs), py = Math.round(y * gs);
		g.pose().pushMatrix();
		g.pose().scale(1 / gs, 1 / gs);
		g.blit(id, px, py, px + image.getWidth(), py + image.getHeight(), 0, 1, 0, 1);
		g.pose().popMatrix();
	}

	public void close() {
		if (texture != null) Minecraft.getInstance().getTextureManager().release(id);
		texture = null;
		image = null;
	}
}
