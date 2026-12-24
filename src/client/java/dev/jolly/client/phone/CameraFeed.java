package dev.jolly.client.phone;

import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.jolly.JollyMod;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import java.util.Optional;
import java.util.OptionalDouble;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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
	private static final RenderPipeline OPAQUE = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET).withVertexShader("core/screenquad").withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
		.withBindGroupLayout(BindGroupLayouts.SAMPLER0).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withLocation(JollyMod.id("pipeline/opaque")).withFragmentShader(JollyMod.id("core/opaque"))
		.withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_ALPHA)).build());

	/** Makes the picture opaque: where there is only fog, it is not. */
	private static void opaque(RenderTarget any) {
		var transform = RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(), new Vector4f(0, 0, 1, 0), new Vector3f(), new Matrix4f());
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Phone camera", target.getColorTextureView(), Optional.empty(), null, OptionalDouble.empty())) {
			pass.setPipeline(RenderSystem.getCompiledPipeline(OPAQUE));
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("DynamicTransforms", transform);
			pass.setUniform("Sampler0", any.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			pass.draw(3, 1, 0, 0);
		}
	}

	/** Makes sure the pipeline is known before the game compiles them all. */
	public static void init() {}

	public static void keepAlive() {
		wantedUntil = System.currentTimeMillis() + 500;
	}

	/** Called from GameRenderer right after the level render (see GameRendererMixin). */
	public static void capture(RenderTarget main) {
		if (System.currentTimeMillis() > wantedUntil) {
			if (target != null) {
				target.destroyBuffers();
				target = null;
				dev.jolly.client.VrPlayers.camera(false);
			}
			return;
		}
		if (dev.jolly.client.VrPlayers.on()) {
			dev.jolly.client.VrPlayers.camera(true);
			if (!dev.jolly.client.VrPlayers.films()) return;
		}
		if (target == null) target = new TextureTarget("jollymod camera", main.width, main.height, GpuFormat.RGBA8_UNORM, null);
		else if (target.width != main.width || target.height != main.height) target.resize(main.width, main.height);
		target.copyColorFrom(main);
		opaque(main);
	}

	/** Draws the feed upright in a box on the phone, centre-cropped to its shape. False if there is no picture yet. */
	public static boolean draw(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1) {
		if (target == null || target.getColorTextureView() == null) return false;
		float feed = target.width / (float) target.height, box = (x1 - x0) / (float) (y1 - y0);
		float u = feed > box ? (1 - box / feed) / 2 : 0, v = feed > box ? 0 : (1 - feed / box) / 2;
		g.blit(target.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR), x0, y0, x1, y1, u, 1 - u, 1 - v, v); // render targets are stored bottom-up
		return true;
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
