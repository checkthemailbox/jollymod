package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jolly.JollyMod;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;

import java.io.DataInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * A triangle mesh exported from Blender by blender/export_mesh.py (assets/jollymod/meshes/NAME.bin):
 * x, y, z, u, v, nx, ny, nz per vertex, three vertices per triangle. Empty if the file is missing.
 */
public final class JollyMesh {
	public final float[] data;

	private JollyMesh(float[] data) {
		this.data = data;
	}

	public static JollyMesh load(String name) {
		try (InputStream in = JollyMesh.class.getResourceAsStream("/assets/jollymod/meshes/" + name + ".bin")) {
			if (in == null) return new JollyMesh(new float[0]);
			DataInputStream data = new DataInputStream(in);
			ByteBuffer head = ByteBuffer.wrap(data.readNBytes(8)).order(ByteOrder.LITTLE_ENDIAN);
			if (head.getInt() != 0x48534D4A /* "JMSH" */) throw new IllegalStateException("not a Jolly mesh");
			int floats = head.getInt() * 8;
			float[] out = new float[floats];
			ByteBuffer.wrap(data.readNBytes(floats * 4)).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(out);
			return new JollyMesh(out);
		} catch (Exception e) {
			JollyMod.LOG.error("Could not load the mesh {}", name, e);
			return new JollyMesh(new float[0]);
		}
	}

	public boolean isEmpty() {
		return data.length == 0;
	}

	/** Draws the mesh at the current pose. Each triangle goes out as a quad with its last corner doubled. */
	public void submit(PoseStack pose, SubmitNodeCollector collector, RenderType type, int light) {
		if (isEmpty()) return;
		float[] m = data;
		collector.submitCustomGeometry(pose, type, (p, buf) -> {
			for (int i = 0; i < m.length; i += 24) {
				for (int k = 0; k < 4; k++) {
					int v = i + Math.min(k, 2) * 8;
					buf.addVertex(p, m[v], m[v + 1], m[v + 2]).setColor(-1).setUv(m[v + 3], m[v + 4])
						.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, m[v + 5], m[v + 6], m[v + 7]);
				}
			}
		});
	}
}
