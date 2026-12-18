package dev.jolly.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.jolly.JollyMod;
import dev.jolly.feature.MapArt;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.material.MapColor;
import org.jetbrains.annotations.Nullable;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

/**
 * Client half of /png2map: opens the system file picker, turns the picture into map tiles
 * (512x512 HD PNG + dithered 128x128 vanilla colors per tile) and uploads them.
 * Also keeps the HD textures the server sends and swaps them in when a map is drawn.
 */
public final class MapArtClient {
	private MapArtClient() {}

	// ------------------------------------------------------------ HD map textures

	private static final Map<Integer, Identifier> hdTextures = new HashMap<>();
	private static final Set<Integer> requested = new HashSet<>();

	/** Called from the map renderer mixin. Returns the HD texture, asking the server for it the first time. */
	public static @Nullable Identifier hdTexture(int mapId) {
		Identifier id = hdTextures.get(mapId);
		if (id == null && requested.add(mapId) && ClientPlayNetworking.canSend(Net.HdMapRequestC2S.TYPE)) {
			ClientPlayNetworking.send(new Net.HdMapRequestC2S(mapId));
		}
		return id;
	}

	public static void onHdMap(Net.HdMapS2C pkt) {
		try {
			NativeImage img = NativeImage.read(pkt.png());
			Identifier id = JollyMod.id("hdmap/" + pkt.mapId());
			Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "jolly_hdmap_" + pkt.mapId(), img));
			hdTextures.put(pkt.mapId(), id);
		} catch (IOException e) {
			JollyMod.LOG.warn("Bad HD map {}", pkt.mapId(), e);
		}
	}

	public static void reset() {
		Minecraft mc = Minecraft.getInstance();
		for (Identifier id : hdTextures.values()) mc.getTextureManager().release(id);
		hdTextures.clear();
		requested.clear();
	}

	// ------------------------------------------------------------ /png2map

	private static void say(String text, ChatFormatting color) {
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> {
			if (mc.player != null) mc.player.sendSystemMessage(Component.literal("[png2map] ").withStyle(ChatFormatting.GOLD)
				.append(Component.literal(text).withStyle(color)));
		});
	}

	/** cols/rows = 0 means pick automatically from the picture's shape. path = null opens the file picker. */
	public static void start(int cols, int rows, boolean wall, @Nullable String path) {
		if (!ClientPlayNetworking.canSend(Net.MapUploadC2S.TYPE)) {
			say("This server doesn't have Jolly Mod installed.", ChatFormatting.RED);
			return;
		}
		Thread t = new Thread(() -> {
			try {
				String file = path != null ? path : pickFile("Pick an image for your map");
				if (file == null) {
					say("No image picked.", ChatFormatting.GRAY);
					return;
				}
				BufferedImage src = ImageIO.read(new File(file));
				if (src == null) {
					say("That file isn't an image I can read (try PNG or JPG).", ChatFormatting.RED);
					return;
				}
				int c = cols, r = rows;
				if (c <= 0 || r <= 0) {
					double aspect = (double) src.getWidth() / src.getHeight();
					c = aspect >= 1 ? Math.max(1, (int) Math.round(Math.min(2.0, aspect))) : 1;
					r = aspect < 1 ? Math.max(1, (int) Math.round(Math.min(2.0, 1 / aspect))) : 1;
				}
				say("Converting " + new File(file).getName() + " into " + c + "x" + r + " HD map" + (c * r > 1 ? "s" : "") + "...", ChatFormatting.YELLOW);
				byte[] blob = buildBlob(src, c, r, wall);
				upload(blob);
			} catch (Exception e) {
				JollyMod.LOG.error("png2map failed", e);
				say("Something went wrong: " + e.getMessage(), ChatFormatting.RED);
			}
		}, "JollyMod png2map");
		t.setDaemon(true);
		t.start();
	}

	private static void upload(byte[] blob) {
		int parts = (blob.length + Net.MAP_PART_BYTES - 1) / Net.MAP_PART_BYTES;
		int uploadId = ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE);
		Minecraft.getInstance().execute(() -> {
			for (int i = 0; i < parts; i++) {
				int from = i * Net.MAP_PART_BYTES, to = Math.min(blob.length, from + Net.MAP_PART_BYTES);
				byte[] part = new byte[to - from];
				System.arraycopy(blob, from, part, 0, part.length);
				ClientPlayNetworking.send(new Net.MapUploadC2S(uploadId, i, parts, part));
			}
		});
		say("Uploading " + (blob.length / 1024) + " KB...", ChatFormatting.YELLOW);
	}

	// ------------------------------------------------------------ file picker (Windows / macOS / Linux)

	/** Opens the system file picker for an image; null if cancelled. Blocks, so call it off the render thread. */
	public static @Nullable String pickFile(String title) throws IOException, InterruptedException {
		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		if (os.contains("win")) {
			String ps = "Add-Type -AssemblyName System.Windows.Forms;"
				+ "$f=New-Object System.Windows.Forms.Form -Property @{TopMost=$true;ShowInTaskbar=$false};"
				+ "$d=New-Object System.Windows.Forms.OpenFileDialog;"
				+ "$d.Title='" + title.replace("'", "") + "';"
				+ "$d.Filter='Images|*.png;*.jpg;*.jpeg;*.gif;*.bmp|All files|*.*';"
				+ "if($d.ShowDialog($f) -eq 'OK'){[Console]::Out.Write($d.FileName)}";
			return run(List.of("powershell", "-NoProfile", "-STA", "-ExecutionPolicy", "Bypass", "-Command", ps));
		}
		if (os.contains("mac")) {
			return run(List.of("osascript", "-e",
				"POSIX path of (choose file with prompt \"" + title.replace("\"", "") + "\" of type {\"public.image\"})"));
		}
		String home = System.getProperty("user.home") + "/";
		List<List<String>> pickers = List.of(
			List.of("zenity", "--file-selection", "--title=" + title, "--filename=" + home,
				"--file-filter=Images | *.png *.PNG *.jpg *.JPG *.jpeg *.gif *.bmp", "--file-filter=All files | *"),
			List.of("kdialog", "--title", title, "--getopenfilename", home, "image/png image/jpeg image/gif image/bmp"),
			List.of("yad", "--file", "--title=" + title),
			List.of("qarma", "--file-selection", "--title=" + title));
		for (List<String> cmd : pickers) {
			try {
				return run(cmd);
			} catch (IOException notInstalled) {
				// try the next picker
			}
		}
		say("No file picker found. Install zenity or kdialog, or use /png2map file <path>.", ChatFormatting.RED);
		return null;
	}

	private static @Nullable String run(List<String> cmd) throws IOException, InterruptedException {
		Process p = new ProcessBuilder(cmd).redirectErrorStream(false).start();
		if (!p.waitFor(10, TimeUnit.MINUTES)) {
			p.destroyForcibly();
			return null;
		}
		String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
		return p.exitValue() == 0 && !out.isEmpty() ? out : null;
	}

	// ------------------------------------------------------------ image -> tiles

	static byte[] buildBlob(BufferedImage src, int cols, int rows, boolean wall) throws IOException {
		int hd = MapArt.HD_SIZE;
		int[] canvas = fitArgb(src, cols * hd, rows * hd);
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		DataOutputStream out = new DataOutputStream(bytes);
		out.writeInt(MapArt.MAGIC);
		out.writeInt(cols);
		out.writeInt(rows);
		out.writeBoolean(wall);
		for (int ty = 0; ty < rows; ty++) {
			for (int tx = 0; tx < cols; tx++) {
				BufferedImage tile = new BufferedImage(hd, hd, BufferedImage.TYPE_INT_ARGB);
				int[] px = new int[hd * hd];
				for (int y = 0; y < hd; y++) System.arraycopy(canvas, (ty * hd + y) * cols * hd + tx * hd, px, y * hd, hd);
				tile.setRGB(0, 0, hd, hd, px, 0, hd);
				out.write(ditherToMapColors(boxDownscale(px, hd, hd, 128, 128)));
				ByteArrayOutputStream png = new ByteArrayOutputStream();
				ImageIO.write(tile, "png", png);
				out.writeInt(png.size());
				out.write(png.toByteArray());
			}
		}
		return bytes.toByteArray();
	}

	/** Scales the picture to fit inside w x h keeping its shape (transparent bars where it doesn't fill). */
	static int[] fitArgb(BufferedImage src, int w, int h) {
		int sw = src.getWidth(), sh = src.getHeight();
		int[] in = src.getRGB(0, 0, sw, sh, null, 0, sw);
		double scale = Math.min((double) w / sw, (double) h / sh);
		int dw = Math.max(1, (int) Math.round(sw * scale)), dh = Math.max(1, (int) Math.round(sh * scale));
		int[] scaled = scale < 1 ? boxDownscale(in, sw, sh, dw, dh) : bilinear(in, sw, sh, dw, dh);
		int[] out = new int[w * h];
		int ox = (w - dw) / 2, oy = (h - dh) / 2;
		for (int y = 0; y < dh; y++) System.arraycopy(scaled, y * dw, out, (oy + y) * w + ox, dw);
		return out;
	}

	/** Area-average downscale (sharp and alias-free). No AWT toolkit, so it is safe on macOS. */
	static int[] boxDownscale(int[] in, int sw, int sh, int dw, int dh) {
		int[] out = new int[dw * dh];
		for (int y = 0; y < dh; y++) {
			int y0 = y * sh / dh, y1 = Math.max(y0 + 1, (y + 1) * sh / dh);
			for (int x = 0; x < dw; x++) {
				int x0 = x * sw / dw, x1 = Math.max(x0 + 1, (x + 1) * sw / dw);
				long a = 0, r = 0, g = 0, b = 0;
				int n = 0;
				for (int yy = y0; yy < y1; yy++) {
					for (int xx = x0; xx < x1; xx++) {
						int c = in[yy * sw + xx];
						int ca = c >>> 24;
						a += ca;
						r += ((c >> 16) & 0xFF) * ca;
						g += ((c >> 8) & 0xFF) * ca;
						b += (c & 0xFF) * ca;
						n++;
					}
				}
				out[y * dw + x] = a == 0 ? 0 : (int) (a / n) << 24 | (int) (r / a) << 16 | (int) (g / a) << 8 | (int) (b / a);
			}
		}
		return out;
	}

	static int[] bilinear(int[] in, int sw, int sh, int dw, int dh) {
		int[] out = new int[dw * dh];
		for (int y = 0; y < dh; y++) {
			double fy = Math.max(0, (y + 0.5) * sh / dh - 0.5);
			int y0 = Math.min(sh - 1, (int) fy), y1 = Math.min(sh - 1, y0 + 1);
			double ty = fy - y0;
			for (int x = 0; x < dw; x++) {
				double fx = Math.max(0, (x + 0.5) * sw / dw - 0.5);
				int x0 = Math.min(sw - 1, (int) fx), x1 = Math.min(sw - 1, x0 + 1);
				double tx = fx - x0;
				int c = 0;
				for (int s = 0; s < 32; s += 8) {
					double top = ch(in[y0 * sw + x0], s) * (1 - tx) + ch(in[y0 * sw + x1], s) * tx;
					double bot = ch(in[y1 * sw + x0], s) * (1 - tx) + ch(in[y1 * sw + x1], s) * tx;
					c |= ((int) Math.round(top * (1 - ty) + bot * ty) & 0xFF) << s;
				}
				out[y * dw + x] = c;
			}
		}
		return out;
	}

	private static int ch(int c, int shift) {
		return (c >>> shift) & 0xFF;
	}

	private static int[] palette; // packed map color id -> RGB (0 = unused)

	private static int[] palette() {
		if (palette == null) {
			int[] p = new int[256];
			for (int id = 1; id < 64; id++) {
				if (MapColor.byId(id) == MapColor.NONE) continue;
				for (int b = 0; b < 4; b++) p[id * 4 + b] = MapColor.getColorFromPackedId(id * 4 + b) & 0xFFFFFF | 0xFF000000;
			}
			palette = p;
		}
		return palette;
	}

	/** Floyd-Steinberg dithering to the vanilla map palette, with a perceptual (redmean) color distance. */
	static byte[] ditherToMapColors(int[] argb) {
		int[] pal = palette();
		int n = 128;
		float[][] err = new float[n * n][3];
		byte[] out = new byte[n * n];
		for (int y = 0; y < n; y++) {
			for (int x = 0; x < n; x++) {
				int i = y * n + x, c = argb[i];
				if ((c >>> 24) < 128) continue; // transparent -> map color 0
				float r = clamp(((c >> 16) & 0xFF) + err[i][0]), g = clamp(((c >> 8) & 0xFF) + err[i][1]), b = clamp((c & 0xFF) + err[i][2]);
				int best = 0;
				double bestD = Double.MAX_VALUE;
				for (int k = 4; k < 256; k++) {
					int p = pal[k];
					if (p == 0) continue;
					double pr = (p >> 16) & 0xFF, pg = (p >> 8) & 0xFF, pb = p & 0xFF;
					double rm = (r + pr) / 2, dr = r - pr, dg = g - pg, db = b - pb;
					double d = (2 + rm / 256) * dr * dr + 4 * dg * dg + (2 + (255 - rm) / 256) * db * db;
					if (d < bestD) { bestD = d; best = k; }
				}
				out[i] = (byte) best;
				int p = pal[best];
				float er = r - ((p >> 16) & 0xFF), eg = g - ((p >> 8) & 0xFF), eb = b - (p & 0xFF);
				spread(err, x + 1, y, n, er, eg, eb, 7 / 16F);
				spread(err, x - 1, y + 1, n, er, eg, eb, 3 / 16F);
				spread(err, x, y + 1, n, er, eg, eb, 5 / 16F);
				spread(err, x + 1, y + 1, n, er, eg, eb, 1 / 16F);
			}
		}
		return out;
	}

	private static void spread(float[][] err, int x, int y, int n, float r, float g, float b, float f) {
		if (x < 0 || x >= n || y >= n) return;
		float[] e = err[y * n + x];
		e[0] += r * f;
		e[1] += g * f;
		e[2] += b * f;
	}

	private static float clamp(float v) {
		return Math.max(0, Math.min(255, v));
	}
}
