package dev.jolly.client.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.jolly.JollyMod;
import dev.jolly.client.CityClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.OptionalDouble;

/**
 * How Calora is lit: over the finished picture of the world go shade in corners and under things, shadows from the sun,
 * beams of light, mirrors in the water and on the streets, glow around lights, and the colours of film. It needs only the
 * picture and its depth, so it works with everything that is drawn there.
 */
public final class CaloraLook {
	private CaloraLook() {}

	private static final RenderPipeline.Snippet FULL = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET).withVertexShader("core/screenquad")
		.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS).withBindGroupLayout(BindGroupLayouts.SAMPLER0)
		.withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withColorTargetState(ColorTargetState.DEFAULT).buildSnippet();
	private static final RenderPipeline GLOW = RenderPipelines.register(RenderPipeline.builder(FULL).withLocation(JollyMod.id("pipeline/calora_glow")).withFragmentShader(JollyMod.id("core/calora_glow")).build());
	private static final RenderPipeline LOOK = RenderPipelines.register(RenderPipeline.builder(FULL).withLocation(JollyMod.id("pipeline/calora_look")).withFragmentShader(JollyMod.id("core/calora_look"))
		.withBindGroupLayout(BindGroupLayouts.SAMPLER1).withBindGroupLayout(BindGroupLayouts.SAMPLER2).build());

	private static final RenderPipeline OPAQUE = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET).withVertexShader("core/screenquad").withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
		.withBindGroupLayout(BindGroupLayouts.SAMPLER0).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withLocation(JollyMod.id("pipeline/opaque")).withFragmentShader(JollyMod.id("core/opaque"))
		.withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_ALPHA)).build());

	private static @Nullable TextureTarget scene, glow, blur;
	/** The projection of the world in this frame, with everything that shakes the view. */
	public static final Matrix4f projection = new Matrix4f();

	/** Makes sure the pipelines are known before the game compiles them all. */
	public static void init() {}

	private static TextureTarget sized(@Nullable TextureTarget t, String name, int w, int h) {
		if (t == null) return new TextureTarget("jollymod " + name, w, h, GpuFormat.RGBA8_UNORM, null);
		if (t.width != w || t.height != h) t.resize(w, h);
		return t;
	}

	public static void apply(RenderTarget main) {
		Minecraft mc = Minecraft.getInstance();
		if (!CityClient.inside() || !JollyMod.config.caloraShaders || shaderPack() || main.getDepthTextureView() == null) {
			if (scene != null) {
				scene.destroyBuffers();
				glow.destroyBuffers();
				blur.destroyBuffers();
				scene = glow = blur = null;
			}
			return;
		}
		scene = sized(scene, "scene", main.width, main.height);
		glow = sized(glow, "glow", Math.max(1, main.width / 4), Math.max(1, main.height / 4));
		blur = sized(blur, "blur", glow.width, glow.height);
		scene.copyColorFrom(main);

		var level = mc.gameRenderer.gameRenderState().levelRenderState;
		CameraRenderState camera = level.cameraRenderState;
		float angle = level.skyRenderState.sunAngle;
		Vector3f sun = new Vector3f(-Mth.sin(angle), Mth.cos(angle), 0);
		float day = Mth.clamp(sun.y * 4 + 0.35F, 0, 1);
		if (sun.y < -0.05F) sun.negate(); // the moon
		Matrix4f there = new Matrix4f(projection).mul(camera.viewRotationMatrix), back = new Matrix4f(there).invert();

		pass(GLOW, glow, transform(0, 0, 1), scene.getColorTextureView(), null, null);
		for (int wide = 1; wide <= 3; wide += 2) {
			pass(GLOW, blur, transform(wide / (float) glow.width, 0, 0), glow.getColorTextureView(), null, null);
			pass(GLOW, glow, transform(0, wide / (float) glow.height, 0), blur.getColorTextureView(), null, null);
		}
		pass(LOOK, main, RenderSystem.getDynamicUniforms().writeTransform(there, new Vector4f(sun, day), new Vector3f(), back), scene.getColorTextureView(), main.getDepthTextureView(), glow.getColorTextureView());
	}

	/** Makes a picture of the world opaque: where there is only fog, it is not. */
	public static void opaque(RenderTarget picture, RenderTarget any) {
		pass(OPAQUE, picture, transform(0, 0, 1), any.getColorTextureView(), null, null);
	}

	private static GpuBufferSlice transform(float x, float y, float bright) {
		return RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(), new Vector4f(x, y, bright, 0), new Vector3f(), new Matrix4f());
	}

	private static void pass(RenderPipeline pipeline, RenderTarget to, GpuBufferSlice transform, GpuTextureView a, @Nullable GpuTextureView depth, @Nullable GpuTextureView c) {
		var samplers = RenderSystem.getSamplerCache();
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Calora " + pipeline.getLocation(), to.getColorTextureView(), Optional.empty(), null, OptionalDouble.empty())) {
			pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("DynamicTransforms", transform);
			pass.setUniform("Sampler0", a, samplers.getClampToEdge(FilterMode.LINEAR));
			if (depth != null) pass.setUniform("Sampler1", depth, samplers.getClampToEdge(FilterMode.NEAREST));
			if (c != null) pass.setUniform("Sampler2", c, samplers.getClampToEdge(FilterMode.LINEAR));
			pass.draw(3, 1, 0, 0);
		}
	}

	/** Whether Iris draws the world with a shader pack: that has a look of its own. */
	private static boolean shaderPack() {
		if (!FabricLoader.getInstance().isModLoaded("iris")) return false;
		try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			return (boolean) api.getMethod("isShaderPackInUse").invoke(api.getMethod("getInstance").invoke(null));
		} catch (ReflectiveOperationException e) {
			return false;
		}
	}
}
