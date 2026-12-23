package dev.jolly.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.jolly.JollyMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

/**
 * The cars in the world, drawn by the graphics card from models it keeps: only where each part is goes there every frame.
 * CarMesh.submit queues them; LevelRendererMixin draws them with the level's other solid things, and their glass after those.
 */
public final class CarGpu {
	private CarGpu() {}

	private static final RenderPipeline.Snippet CAR = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_LIGHT_DIR_SNIPPET)
		.withVertexShader(JollyMod.id("core/car")).withFragmentShader(JollyMod.id("core/car"))
		.withBindGroupLayout(BindGroupLayouts.SAMPLER2)
		.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_NORMAL)
		.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
		.buildSnippet();
	private static final RenderPipeline SOLID = RenderPipelines.register(RenderPipeline.builder(CAR).withLocation(JollyMod.id("pipeline/car"))
		.withColorTargetState(ColorTargetState.DEFAULT).withDepthStencilState(DepthStencilState.DEFAULT).build());
	private static final RenderPipeline GLASS = RenderPipelines.register(RenderPipeline.builder(CAR).withLocation(JollyMod.id("pipeline/car_glass"))
		.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false)).build());

	/** A model on the graphics card. Its triangles are sorted by part: from[p] to from[p + 1], the solid ones and then the glass. */
	static final class Model {
		GpuBuffer corners, triangles;
		int[] solid, glass;
	}

	private record Draw(Model model, GpuBufferSlice place, int from, int count) {}

	private static final List<Draw> SOLIDS = new ArrayList<>(), GLASSES = new ArrayList<>();

	/** Makes sure the pipelines are known before the game compiles them all. */
	public static void init() {}

	private static boolean open;

	/** Whether the level is being prepared: what is submitted then can go to the graphics card, what the inventory shows can't. */
	static boolean open() {
		return open;
	}

	public static void begin() {
		open = true;
		SOLIDS.clear();
		GLASSES.clear();
	}

	static Model upload(String name, int parts, float[] position, byte[] colour, float[] normal, byte[] gloss, boolean[] glow, byte[] part, int[] quads, int solidEnd) {
		Model m = new Model();
		ByteBuffer v = ByteBuffer.allocateDirect(part.length * DefaultVertexFormat.POSITION_COLOR_NORMAL.getVertexSize()).order(ByteOrder.nativeOrder());
		for (int i = 0; i < part.length; i++) {
			for (int k = 0; k < 3; k++) v.putFloat(position[i * 3 + k]);
			v.put(colour, i * 4, 4);
			for (int k = 0; k < 3; k++) v.put((byte) Math.round(normal[i * 3 + k] * 127));
			v.put((byte) (glow[i] ? -127 : (gloss[i] & 255) / 2));
		}
		ByteBuffer t = ByteBuffer.allocateDirect(quads.length * 6).order(ByteOrder.nativeOrder());
		m.solid = sort(parts, part, quads, 0, solidEnd, t);
		m.glass = sort(parts, part, quads, solidEnd, quads.length, t);
		m.corners = RenderSystem.getDevice().createBuffer(() -> name, GpuBuffer.USAGE_VERTEX, v.flip());
		m.triangles = RenderSystem.getDevice().createBuffer(() -> name + " triangles", GpuBuffer.USAGE_INDEX, t.flip());
		return m;
	}

	private static int[] sort(int parts, byte[] part, int[] quads, int begin, int end, ByteBuffer out) {
		int[] from = new int[parts + 1];
		for (int p = 0; p < parts; p++) {
			from[p] = out.position() / 4;
			for (int q = begin; q < end; q += 4) if (part[quads[q]] == p) for (int k : new int[] {0, 1, 2, 2, 3, 0}) out.putInt(quads[q + k]);
		}
		from[parts] = out.position() / 4;
		return from;
	}

	/** Queues a car. moves: how each part moves on top of the pose; still parts after each other are drawn at once. */
	static void add(Model m, Matrix4f at, boolean[] shown, boolean[] bent, boolean[] still, Matrix4f[] moves, Vector3f[] dents, int light, boolean glass) {
		Matrix4f view = RenderSystem.getModelViewMatrixCopy();
		GpuBufferSlice body = null;
		for (int p = 0; p < shown.length; p++) {
			if (!shown[p]) continue;
			int last = p;
			GpuBufferSlice place;
			if (still[p] && !bent[p]) {
				while (last + 1 < shown.length && shown[last + 1] && still[last + 1] && !bent[last + 1]) last++;
				if (body == null) body = place(view, at, null, light);
				place = body;
			} else place = place(view, new Matrix4f(at).mul(moves[p]), bent[p] ? dents[p] : null, light);
			if (m.solid[last + 1] > m.solid[p]) SOLIDS.add(new Draw(m, place, m.solid[p], m.solid[last + 1] - m.solid[p]));
			if (glass && m.glass[last + 1] > m.glass[p]) GLASSES.add(new Draw(m, place, m.glass[p], m.glass[last + 1] - m.glass[p]));
			p = last;
		}
	}

	private static GpuBufferSlice place(Matrix4f view, Matrix4f at, Vector3f dent, int light) {
		return RenderSystem.getDynamicUniforms().writeTransform(view, dent == null ? new Vector4f(0) : new Vector4f(dent, 0), new Vector3f(light & 0xFFFF, light >>> 16, dent == null ? 0 : 1), new Matrix4f(at)); // a copy: the game compares it with the last one, and pose stacks use theirs again
	}

	public static void drawSolid(RenderPass pass) {
		open = false;
		draw(pass, SOLID, SOLIDS);
	}

	public static void drawGlass(RenderPass pass) {
		draw(pass, GLASS, GLASSES);
	}

	private static void draw(RenderPass pass, RenderPipeline pipeline, List<Draw> draws) {
		if (draws.isEmpty()) return;
		pass.pushDebugGroup(() -> "Jolly cars");
		pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
		RenderSystem.bindDefaultUniforms(pass);
		pass.setUniform("Sampler2", Minecraft.getInstance().gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
		Model bound = null;
		for (Draw d : draws) {
			if (d.model != bound) {
				bound = d.model;
				pass.setVertexBuffer(0, bound.corners.slice());
				pass.setIndexBuffer(bound.triangles, IndexType.INT);
			}
			pass.setUniform("DynamicTransforms", d.place);
			pass.drawIndexed(d.count, 1, d.from, 0, 0);
		}
		pass.popDebugGroup();
		draws.clear();
	}
}
