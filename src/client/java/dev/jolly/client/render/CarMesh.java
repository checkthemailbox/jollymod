package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.jolly.JollyMod;
import dev.jolly.entity.Car;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.EnumMap;
import java.util.Map;

/**
 * A car modelled by blender/build_cars.py (meshes/car_NAME.bin, and car_NAME_far.bin with less detail). Every corner has a
 * colour with the shadows baked in, how much it shines, whether it glows, and the part it belongs to: Car.PARTS first, then
 * the body, the gear lever, the steering wheel and the front brakes.
 */
public final class CarMesh {
	private static final Identifier WHITE = JollyMod.id("textures/entity/white.png");
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final int BODY = Car.PARTS.length, SHIFTER = BODY + 1, STEERING = BODY + 2, HUB_FL = BODY + 3, HUB_FR = BODY + 4;
	/** How far the steering wheel leans back (TILT in build_cars.py), and how many times further it turns than the wheels. */
	private static final float TILT = 22 * Mth.DEG_TO_RAD, STEERING_RATIO = 4;
	/** Where the gear lever leans in each gear, in pixels (x to the right, z backwards): R, N, 1 to 5 in an H. */
	private static final float[][] SHIFT = {{1.2F, 1.2F}, {0, 0}, {-1.2F, -1.2F}, {-1.2F, 1.2F}, {0, -1.2F}, {0, 1.2F}, {1.2F, -1.2F}};
	private static final Vector3f SUN = new Vector3f(0.35F, 0.85F, 0.4F).normalize();
	private static final Map<Car.Kind, CarMesh> NEAR = new EnumMap<>(Car.Kind.class), FAR = new EnumMap<>(Car.Kind.class);

	private final int parts, vertices, solid;
	private final float[] pivot, position, normal;
	private final byte[] colour, gloss, part;
	private final boolean[] glow;
	/** Four corners per quad, the solid ones first and the glass last. */
	private final int[] quads;
	/** The planes of both triangles of each quad (normal and distance), to leave out what faces away. */
	private final float[] planes;
	/** Reused every frame, on the render thread only: the moved corners, their colours, and in which draw they were moved. */
	private final float[] xyz, turned;
	private final int[] argb, drawn;
	private int draw;
	/** The middle of each part, in blocks. */
	public final float[][] centres;

	public static CarMesh of(Car.Kind kind, boolean far) {
		return (far ? FAR : NEAR).computeIfAbsent(kind, k -> new CarMesh("car_" + k.id + (far ? "_far" : "")));
	}

	private CarMesh(String name) {
		try (InputStream in = CarMesh.class.getResourceAsStream("/assets/jollymod/meshes/" + name + ".bin")) {
			ByteBuffer data = ByteBuffer.wrap(in.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
			if (data.getInt() != 0x5241434A /* "JCAR" */) throw new IllegalStateException("not a car mesh");
			parts = data.getInt();
			vertices = data.getInt();
			quads = new int[data.getInt() * 4];
			pivot = new float[parts * 3];
			for (int i = 0; i < pivot.length; i++) pivot[i] = data.getFloat() / 16;
			position = new float[vertices * 3];
			normal = new float[vertices * 3];
			colour = new byte[vertices * 4];
			gloss = new byte[vertices];
			glow = new boolean[vertices];
			part = new byte[vertices];
			float[][] box = new float[parts][];
			for (int i = 0; i < vertices; i++) {
				for (int k = 0; k < 3; k++) position[i * 3 + k] = data.getShort() / 8192F; // 512 to a pixel
				for (int k = 0; k < 3; k++) normal[i * 3 + k] = data.get() / 127F;
				data.get(colour, i * 4, 4);
				gloss[i] = data.get();
				glow[i] = data.get() != 0;
				part[i] = data.get();
				float[] b = box[part[i]];
				if (b == null) b = box[part[i]] = new float[]{9, 9, 9, -9, -9, -9};
				for (int k = 0; k < 3; k++) {
					b[k] = Math.min(b[k], position[i * 3 + k]);
					b[k + 3] = Math.max(b[k + 3], position[i * 3 + k]);
				}
			}
			solid = data.getInt() * 4;
			data.asIntBuffer().get(quads);
			planes = new float[quads.length * 2];
			for (int q = 0; q < quads.length; q += 4) for (int t = 0; t < 2; t++) {
				Vector3f a = corner(quads[q]), n = corner(quads[q + 1 + t]).sub(a).cross(corner(quads[q + 2 + t]).sub(a));
				planes[q * 2 + t * 4] = n.x;
				planes[q * 2 + t * 4 + 1] = n.y;
				planes[q * 2 + t * 4 + 2] = n.z;
				planes[q * 2 + t * 4 + 3] = n.dot(a);
			}
			xyz = new float[vertices * 3];
			turned = new float[vertices * 3];
			argb = new int[vertices];
			drawn = new int[vertices];
			centres = new float[parts][3];
			for (int i = 0; i < parts; i++) if (box[i] != null) for (int k = 0; k < 3; k++) centres[i][k] = (box[i][k] + box[i][k + 3]) / 2;
		} catch (Exception e) {
			throw new IllegalStateException("Could not load the car " + name, e);
		}
	}

	private Vector3f corner(int i) {
		return new Vector3f(position[i * 3], position[i * 3 + 1], position[i * 3 + 2]);
	}

	/** The smallest and the largest corner, in blocks. */
	public Vector3f[] bounds() {
		Vector3f lo = new Vector3f(9), hi = new Vector3f(-9);
		for (int i = 0; i < vertices; i++) {
			Vector3f v = corner(i);
			lo.min(v);
			hi.max(v);
		}
		return new Vector3f[]{lo, hi};
	}

	/** How each part moves, on top of the pose of the car. */
	private Matrix4f move(int p, CarRenderer.Wheels w) {
		Matrix4f m = new Matrix4f();
		if (p == SHIFTER) {
			float[] at = SHIFT[Mth.clamp(w.gear() + 1, 0, SHIFT.length - 1)];
			return m.translate(at[0] / 16, 0, at[1] / 16);
		}
		int wheel = p - java.util.List.of(Car.PARTS).indexOf("wheel_fl");
		boolean rolls = wheel >= 0 && wheel < 4, steers = rolls && wheel < 2 || p == HUB_FL || p == HUB_FR;
		if (!rolls && !steers && p != STEERING) return m;
		float x = pivot[p * 3], y = pivot[p * 3 + 1], z = pivot[p * 3 + 2];
		m.translate(x, y, z);
		if (steers) m.rotateY(w.steer() * Mth.DEG_TO_RAD);
		if (rolls) m.rotateX(-w.spin()); // the model's front is -z, so rolling forwards turns the wheels backwards about x
		if (p == STEERING) m.rotateX(-TILT).rotateZ(w.steer() * STEERING_RATIO * Mth.DEG_TO_RAD).rotateX(TILT);
		return m.translate(-x, -y, -z);
	}

	/** Draws it at the current pose. inWorld: the camera is at the origin, so what shines follows it. */
	public void submit(PoseStack pose, SubmitNodeCollector collector, CarRenderer.Wheels w, int light, boolean inWorld) {
		boolean[] shown = new boolean[parts];
		Matrix4f[] moves = new Matrix4f[parts];
		for (int p = 0; p < parts; p++) {
			shown[p] = w.only() >= 0 ? p == w.only() : p >= Car.PARTS.length || (w.lost() & 1 << p) == 0;
			moves[p] = move(p, w);
		}
		collector.submitCustomGeometry(pose, RenderTypes.entityCutoutCull(WHITE), (at, out) -> draw(at, out, shown, moves, light, inWorld, 0, solid));
		// the glass goes last, or it would hide the people behind it
		collector.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucentCull(WHITE), (at, out) -> draw(at, out, shown, moves, light, inWorld, solid, quads.length));
	}

	private void draw(PoseStack.Pose at, VertexConsumer out, boolean[] shown, Matrix4f[] moves, int light, boolean inWorld, int from, int to) {
		Matrix4f[] place = new Matrix4f[parts];
		Matrix3f[] turn = new Matrix3f[parts];
		Vector3f[] camera = new Vector3f[parts]; // where the camera is, as each part sees it
		for (int p = 0; p < parts; p++) {
			place[p] = new Matrix4f(at.pose()).mul(moves[p]);
			turn[p] = new Matrix3f(at.normal()).mul(new Matrix3f(moves[p]));
			camera[p] = new Matrix4f(place[p]).invert().transformPosition(new Vector3f());
		}
		float[] n = turned;
		draw++;
		Vector3f v = new Vector3f(), m = new Vector3f(), eye = new Vector3f();
		for (int q = from; q < to; q += 4) {
			if (!shown[part[quads[q]]] || inWorld && away(q * 2, camera[part[quads[q]]]) && away(q * 2 + 4, camera[part[quads[q]]])) continue;
			for (int k = q; k < q + 4; k++) {
				int i = quads[k], a = i * 3;
				if (drawn[i] != draw) {
					drawn[i] = draw;
					place[part[i]].transformPosition(position[a], position[a + 1], position[a + 2], v);
					turn[part[i]].transform(normal[a], normal[a + 1], normal[a + 2], m).normalize();
					if (inWorld) eye.set(v).negate().normalize();
					else eye.set(0, 0.45F, 0.89F);
					argb[i] = shine(i, m, eye);
					xyz[a] = v.x;
					xyz[a + 1] = v.y;
					xyz[a + 2] = v.z;
					if (glow[i]) m.set(0, 1, 0); // lights are as bright from every side
					n[a] = m.x;
					n[a + 1] = m.y;
					n[a + 2] = m.z;
				}
				out.addVertex(xyz[a], xyz[a + 1], xyz[a + 2], argb[i], 0.5F, 0.5F, OverlayTexture.NO_OVERLAY, glow[i] ? FULL_BRIGHT : light, n[a], n[a + 1], n[a + 2]);
			}
		}
	}

	private boolean away(int p, Vector3f camera) {
		return planes[p] * camera.x + planes[p + 1] * camera.y + planes[p + 2] * camera.z <= planes[p + 3];
	}

	/** The colour of a corner with the sky, the ground and the sun mirrored in it, the more the flatter you look at it. */
	private int shine(int i, Vector3f n, Vector3f eye) {
		int c = i * 4;
		float r = colour[c] & 255, g = colour[c + 1] & 255, b = colour[c + 2] & 255, alpha = colour[c + 3] & 255, s = (gloss[i] & 255) / 255F;
		if (s > 0 && !glow[i]) {
			float d = n.dot(eye), up = 2 * d * n.y - eye.y;
			float edge = 1 - Mth.clamp(d, 0, 1), mirror = s * (0.08F + 0.62F * edge * edge * edge * edge);
			float sky = Mth.clamp(up * 2.5F + 0.4F, 0, 1);
			float sun = 2 * d * n.dot(SUN) - eye.dot(SUN);
			sun = sun > 0.8F ? s * (sun - 0.8F) * (sun - 0.8F) * 25 * 0.55F : 0;
			r = Mth.lerp(mirror, r, 70 + 130 * sky) + 255 * sun;
			g = Mth.lerp(mirror, g, 72 + 148 * sky) + 250 * sun;
			b = Mth.lerp(mirror, b, 76 + 172 * sky) + 235 * sun;
			alpha += (255 - alpha) * Math.min(1, mirror + sun);
		}
		return (int) alpha << 24 | Math.min(255, (int) r) << 16 | Math.min(255, (int) g) << 8 | Math.min(255, (int) b);
	}
}
