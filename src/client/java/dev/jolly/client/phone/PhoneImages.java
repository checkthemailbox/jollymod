package dev.jolly.client.phone;

import dev.jolly.net.Net;
import org.jetbrains.annotations.Nullable;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.Iterator;

/** Photos in Messages: shrunk to a small JPEG before sending, and checked before decoding what others sent. */
public final class PhoneImages {
	private PhoneImages() {}

	public static final int MAX_SIDE = 512;

	/** The image file as a JPEG of at most MAX_SIDE px and Net.MAX_PHONE_IMAGE bytes, or null if it can't be read. */
	public static byte @Nullable [] encode(File file) throws Exception {
		BufferedImage src = ImageIO.read(file);
		if (src == null) return null;
		for (int side = MAX_SIDE; side >= 128; side /= 2) {
			BufferedImage img = scaled(src, side);
			for (float q = 0.85F; q >= 0.4F; q -= 0.15F) {
				byte[] jpeg = jpeg(img, q);
				if (jpeg.length <= Net.MAX_PHONE_IMAGE) return jpeg;
			}
		}
		return null;
	}

	private static BufferedImage scaled(BufferedImage src, int maxSide) {
		float k = Math.min(1F, maxSide / (float) Math.max(src.getWidth(), src.getHeight()));
		BufferedImage out = new BufferedImage(Math.max(1, Math.round(src.getWidth() * k)), Math.max(1, Math.round(src.getHeight() * k)), BufferedImage.TYPE_INT_RGB);
		Graphics2D g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.drawImage(src, 0, 0, out.getWidth(), out.getHeight(), java.awt.Color.WHITE, null); // transparent PNGs get a white background
		g.dispose();
		return out;
	}

	private static byte[] jpeg(BufferedImage img, float quality) throws Exception {
		ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ImageOutputStream out = ImageIO.createImageOutputStream(bytes)) {
			writer.setOutput(out);
			ImageWriteParam param = writer.getDefaultWriteParam();
			param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
			param.setCompressionQuality(quality);
			writer.write(null, new IIOImage(img, null, null), param);
		} finally {
			writer.dispose();
		}
		return bytes.toByteArray();
	}

	/**
	 * Decodes a photo someone sent, ready for the phone Canvas. Reads the size from the header first and refuses
	 * anything bigger than a phone would send, so a crafted file can't make the game allocate a huge image.
	 */
	public static @Nullable BufferedImage decode(byte[] jpeg) {
		try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(jpeg))) {
			Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName("jpeg");
			if (!readers.hasNext()) return null;
			ImageReader reader = readers.next();
			try {
				reader.setInput(in, true, true);
				if (reader.getWidth(0) > MAX_SIDE || reader.getHeight(0) > MAX_SIDE) return null;
				BufferedImage img = scaled(reader.read(0), MAX_SIDE); // also converts to INT_RGB for the canvas
				return Canvas.swizzled(img);
			} finally {
				reader.dispose();
			}
		} catch (Exception e) {
			return null;
		}
	}
}
