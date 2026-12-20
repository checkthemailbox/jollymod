package dev.jolly.client.world;

import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import dev.jolly.JollyMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.dimension.DimensionType;
import org.jetbrains.annotations.Nullable;

/** The sky all the way round, rendered by blender/worlds/skies.py, on the inside of a ball. */
public final class WorldSky {
	private WorldSky() {}

	private static final int ROUND = 48, UP = 24, QUADS = ROUND * UP;
	private static final float RADIUS = 100;
	private static GpuBuffer ball;

	private static @Nullable AbstractTexture sky;

	/** Loads the sky of a dimension of ours. Not while drawing: then nothing can be sent to the graphics card. */
	public static void prepare(ClientLevel level) {
		Identifier id = level.dimension().identifier();
		sky = id.getNamespace().equals(JollyMod.MOD_ID) && level.dimensionType().skybox() == DimensionType.Skybox.END
			? Minecraft.getInstance().getTextureManager().getTexture(id.withPath(p -> "textures/environment/" + p + ".png")) : null;
		if (sky != null && ball == null) ball = build();
	}

	/** False in a dimension that has no sky of ours. */
	public static boolean render(RenderPass pass) {
		if (sky == null) return false;
		var indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
		var buffer = indices.getBuffer(QUADS * 6);
		pass.pushDebugGroup(() -> "Jolly sky");
		pass.setPipeline(RenderSystem.getCompiledPipeline(RenderPipelines.END_SKY));
		RenderSystem.bindDefaultUniforms(pass);
		pass.setUniform("DynamicTransforms", RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrixCopy()));
		pass.setUniform("Sampler0", sky.getTextureView(), sky.getSampler());
		pass.setVertexBuffer(0, ball.slice());
		pass.setIndexBuffer(buffer, indices.type());
		pass.drawIndexed(QUADS * 6, 1, 0, 0, 0);
		pass.popDebugGroup();
		return true;
	}

	private static GpuBuffer build() {
		try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(QUADS * 4 * DefaultVertexFormat.POSITION_TEX_COLOR.getVertexSize())) {
			BufferBuilder b = new BufferBuilder(bytes, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
			for (int i = 0; i < ROUND; i++)
				for (int j = 0; j < UP; j++) {
					vertex(b, i, j);
					vertex(b, i, j + 1);
					vertex(b, i + 1, j + 1);
					vertex(b, i + 1, j);
				}
			try (MeshData mesh = b.buildOrThrow()) {
				return RenderSystem.getDevice().createBuffer(() -> "Jolly sky", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
			}
		}
	}

	private static void vertex(BufferBuilder b, int i, int j) {
		float u = (float) i / ROUND, v = (float) j / UP, round = u * Mth.TWO_PI, down = v * Mth.PI;
		b.addVertex(-Mth.sin(round) * Mth.sin(down) * RADIUS, Mth.cos(down) * RADIUS, Mth.cos(round) * Mth.sin(down) * RADIUS).setUv(u, Mth.clamp(v, 0.002F, 0.998F)).setColor(-1);
	}
}
