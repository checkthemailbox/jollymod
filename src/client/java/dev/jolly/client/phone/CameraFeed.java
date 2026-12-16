package dev.jolly.client.phone;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.GpuFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.function.Consumer;

/**
 * The phone camera's sensor: a copy of the world image taken right after the level is drawn,
 * before the hand, HUD and screens, so photos show only the world.
 */
public final class CameraFeed {
	private CameraFeed() {}

	private static @Nullable TextureTarget target;
	private static long wantedUntil;

	/** The Camera app calls this every frame it shows the viewfinder. */
	public static void keepAlive() {
		wantedUntil = System.currentTimeMillis() + 500;
	}

	public static @Nullable TextureTarget target() {
		return target;
	}

	/** Called from GameRenderer right after the level render (see GameRendererMixin). */
	public static void capture(RenderTarget main) {
		if (System.currentTimeMillis() > wantedUntil) {
			if (target != null) {
				target.destroyBuffers();
				target = null;
			}
			return;
		}
		if (target == null) target = new TextureTarget("jollymod camera", main.width, main.height, GpuFormat.RGBA8_UNORM, null);
		else if (target.width != main.width || target.height != main.height) target.resize(main.width, main.height);
		target.copyColorFrom(main);
	}

	public static File photoDir() {
		return new File(Minecraft.getInstance().gameDirectory, "jollymod/photos");
	}

	/** Saves the centre of the current feed, cropped to width/height = aspect, as a PNG in the photo folder. */
	public static void takePhoto(float aspect, Consumer<File> saved) {
		if (target == null) return;
		Screenshot.takeScreenshot(target, full -> {
			int fw = full.getWidth(), fh = full.getHeight();
			int cw = Math.min(fw, Math.round(fh * aspect)), ch = Math.min(fh, Math.round(cw / aspect));
			NativeImage photo = new NativeImage(cw, ch, false);
			full.copyRect(photo, (fw - cw) / 2, (fh - ch) / 2, 0, 0, cw, ch, false, false);
			full.close();
			File dir = photoDir();
			File file = new File(dir, "IMG_" + new SimpleDateFormat("yyyyMMdd_HHmmss_SSS").format(new Date()) + ".png");
			Thread t = new Thread(() -> {
				try (photo) {
					dir.mkdirs();
					photo.writeToFile(file);
					Minecraft.getInstance().execute(() -> saved.accept(file));
				} catch (Exception e) {
					dev.jolly.JollyMod.LOG.warn("Could not save photo", e);
				}
			}, "JollyPhone photo");
			t.setDaemon(true);
			t.start();
		});
	}
}
