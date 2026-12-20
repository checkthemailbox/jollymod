package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jolly.JollyMod;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * A rigged mesh, vertex-coloured from blender/rig_krampus.py (assets/jollymod/meshes/NAME.bin, "JMSK") or textured from blender/rig_jabba.py ("JMSU"):
 * bones (parent, head) and three vertices per triangle, each bound to up to two bones. Posed on the CPU every frame.
 */
public final class JollySkinnedMesh {
	public final int[] parent;
	/** Bone heads (pivots), three floats per bone. */
	public final float[] heads;
	private final float[] pos, normal, weight, uv;
	private final int[] color;
	private final byte[] bone0, bone1;
	/** For each corner, the first corner with the same position, normal and bones: only that one is posed. */
	private final int[] same;

	private JollySkinnedMesh(int[] parent, float[] heads, float[] pos, float[] normal, int[] color, byte[] bone0, byte[] bone1, float[] weight, float[] uv) {
		this.parent = parent;
		this.heads = heads;
		this.pos = pos;
		this.normal = normal;
		this.color = color;
		this.bone0 = bone0;
		this.bone1 = bone1;
		this.weight = weight;
		this.uv = uv;
		this.same = new int[weight.length];
		java.util.Map<java.util.List<Object>, Integer> seen = new java.util.HashMap<>();
		for (int v = 0; v < same.length; v++) {
			Integer first = seen.putIfAbsent(java.util.List.of(pos[v * 3], pos[v * 3 + 1], pos[v * 3 + 2], normal[v * 3], normal[v * 3 + 1], normal[v * 3 + 2],
				bone0[v], bone1[v], weight[v]), v);
			same[v] = first == null ? v : first;
		}
	}

	public static JollySkinnedMesh load(String name) {
		try (InputStream in = JollySkinnedMesh.class.getResourceAsStream("/assets/jollymod/meshes/" + name + ".bin")) {
			if (in == null) throw new IllegalStateException("missing");
			ByteBuffer b = ByteBuffer.wrap(in.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
			int magic = b.getInt();
			boolean textured = magic == 0x55534D4A; // "JMSU"
			if (!textured && magic != 0x4B534D4A /* "JMSK" */) throw new IllegalStateException("not a skinned Jolly mesh");
			int bones = b.getInt();
			int[] parent = new int[bones];
			float[] heads = new float[bones * 3];
			for (int i = 0; i < bones; i++) {
				parent[i] = b.getInt();
				if (parent[i] >= i) throw new IllegalStateException("bones must come after their parent");
				for (int k = 0; k < 3; k++) heads[i * 3 + k] = b.getFloat();
			}
			int n = b.getInt();
			float[] pos = new float[n * 3], normal = new float[n * 3], weight = new float[n], uv = new float[n * 2];
			java.util.Arrays.fill(uv, 0.5F);
			int[] color = new int[n];
			byte[] bone0 = new byte[n], bone1 = new byte[n];
			for (int v = 0; v < n; v++) {
				for (int k = 0; k < 3; k++) pos[v * 3 + k] = b.getFloat();
				color[v] = b.getInt();
				for (int k = 0; k < 3; k++) normal[v * 3 + k] = b.getFloat();
				bone0[v] = b.get();
				bone1[v] = b.get();
				weight[v] = (b.getShort() & 0xFFFF) / 65535F;
				if (textured) for (int k = 0; k < 2; k++) uv[v * 2 + k] = b.getFloat();
				if (bone0[v] >= bones || bone1[v] >= bones) throw new IllegalStateException("bad bone index");
			}
			return new JollySkinnedMesh(parent, heads, pos, normal, color, bone0, bone1, weight, uv);
		} catch (Exception e) {
			JollyMod.LOG.error("Could not load the mesh {}", name, e);
			return new JollySkinnedMesh(new int[0], new float[0], new float[0], new float[0], new int[0], new byte[0], new byte[0], new float[0], new float[0]);
		}
	}

	/**
	 * The top of what a bone carries, in model space: x and z of its middle, the highest y, and its width (from the
	 * vertices mostly weighted to it). For a hat on a head.
	 */
	public float[] top(int bone) {
		float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minZ = Float.MAX_VALUE, maxZ = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
		for (int v = 0; v < weight.length; v++) {
			if (bone0[v] != bone || weight[v] < 0.6F) continue;
			minX = Math.min(minX, pos[v * 3]);
			maxX = Math.max(maxX, pos[v * 3]);
			maxY = Math.max(maxY, pos[v * 3 + 1]);
			minZ = Math.min(minZ, pos[v * 3 + 2]);
			maxZ = Math.max(maxZ, pos[v * 3 + 2]);
		}
		if (maxY == -Float.MAX_VALUE) return new float[] {0, 1.5F, 0, 0.5F};
		return new float[] {(minX + maxX) / 2, maxY, (minZ + maxZ) / 2, maxX - minX};
	}

	public int bones() {
		return parent.length;
	}

	/** Model-space matrices for a pose: each bone turns by its rotation about its own head, carried by its parent. */
	public Matrix4f[] matrices(Quaternionf[] rotation) {
		Matrix4f[] m = new Matrix4f[bones()];
		for (int i = 0; i < m.length; i++) {
			float x = heads[i * 3], y = heads[i * 3 + 1], z = heads[i * 3 + 2];
			m[i] = (parent[i] < 0 ? new Matrix4f() : new Matrix4f(m[parent[i]])).translate(x, y, z).rotate(rotation[i]).translate(-x, -y, -z);
		}
		return m;
	}

	/** Draws the mesh posed by {@link #matrices}. Each triangle goes out as a quad with its last corner doubled. */
	public void submit(PoseStack pose, SubmitNodeCollector collector, RenderType type, int light, int overlay, Matrix4f[] bones) {
		if (pos.length == 0) return;
		float[] mats = new float[bones.length * 16];
		for (int i = 0; i < bones.length; i++) bones[i].get(mats, i * 16);
		collector.submitCustomGeometry(pose, type, (p, buf) -> {
			float[] out = new float[weight.length * 6]; // x, y, z, nx, ny, nz
			for (int v = 0; v < weight.length; v++) if (same[v] == v) skin(v, mats, out, v * 6);
			for (int tri = 0; tri < weight.length; tri += 3) {
				for (int k = 0; k < 4; k++) {
					int v = tri + Math.min(k, 2), o = same[v] * 6;
					buf.addVertex(p, out[o], out[o + 1], out[o + 2]).setColor(color[v]).setUv(uv[v * 2], uv[v * 2 + 1])
						.setOverlay(overlay).setLight(light).setNormal(p, out[o + 3], out[o + 4], out[o + 5]);
				}
			}
		});
	}

	/** Linear blend skinning of one vertex (matrices are column-major, as JOML stores them). */
	private void skin(int v, float[] m, float[] out, int o) {
		float x = pos[v * 3], y = pos[v * 3 + 1], z = pos[v * 3 + 2];
		float nx = normal[v * 3], ny = normal[v * 3 + 1], nz = normal[v * 3 + 2];
		float w = weight[v];
		int a = bone0[v] * 16, b = bone1[v] * 16;
		for (int k = 0; k < 3; k++) {
			float pa = m[a + k] * x + m[a + 4 + k] * y + m[a + 8 + k] * z + m[a + 12 + k];
			float pb = m[b + k] * x + m[b + 4 + k] * y + m[b + 8 + k] * z + m[b + 12 + k];
			float na = m[a + k] * nx + m[a + 4 + k] * ny + m[a + 8 + k] * nz;
			float nb = m[b + k] * nx + m[b + 4 + k] * ny + m[b + 8 + k] * nz;
			out[o + k] = pa * w + pb * (1 - w);
			out[o + 3 + k] = na * w + nb * (1 - w);
		}
	}
}
