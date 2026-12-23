package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.jolly.JollyMod;
import dev.jolly.entity.Car;
import dev.jolly.entity.Tune;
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
 * the body, the gear lever, the steering wheel, the front brakes and what is under the hood and the trunk lid.
 */
public final class CarMesh {
	private static final Identifier WHITE = JollyMod.id("textures/entity/white.png");
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final int BODY = Car.PARTS.length, SHIFTER = BODY + 1, STEERING = BODY + 2, HUB_FL = BODY + 3, HUB_FR = BODY + 4, BAY_FRONT = BODY + 5, BAY_BACK = BODY + 6;
	/** How far the steering wheel leans back (TILT in build_cars.py), and how many times further it turns than the wheels. */
	private static final float TILT = 22 * Mth.DEG_TO_RAD, STEERING_RATIO = 3, STEERING_RADIUS = 2.95F / 16;
	/** Which way the gear lever leans in each gear, in radians (to the right, backwards): R, N, 1 to 5 in an H. */
	private static final float[][] SHIFT = {{0.3F, 0.3F}, {0, 0}, {-0.3F, -0.3F}, {-0.3F, 0.3F}, {0, -0.3F}, {0, 0.3F}, {0.3F, -0.3F}};
	private static final Vector3f SUN = new Vector3f(0.35F, 0.85F, 0.4F).normalize();
	private static final Map<Car.Kind, CarMesh> NEAR = new EnumMap<>(Car.Kind.class), FAR = new EnumMap<>(Car.Kind.class);
	private static final Map<String, CarMesh> OTHER = new java.util.concurrent.ConcurrentHashMap<>(); // items are baked on many threads

	/** The meshes in another paint, by kind, detail and Tune.paint. */
	private static final Map<Integer, CarMesh> PAINTED = new java.util.concurrent.ConcurrentHashMap<>();

	private final int parts, vertices, solid, window;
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
	private final String name;
	/** On the graphics card, once it was seen in the world; and which way each part's dents go. */
	private CarGpu.Model model;
	private final Vector3f[] dents;
	/** The middle of each part, in blocks. */
	public final float[][] centres;
	/** How high the roof is over the seats, and where that is (the front at -z), in blocks. */
	public final float roof, roofAt;
	/** Half its width, and how far it reaches from its middle, in blocks. */
	final float wide, length;

	public static CarMesh of(Car.Kind kind, boolean far) {
		return (far ? FAR : NEAR).computeIfAbsent(kind, k -> new CarMesh("car_" + k.id + (far ? "_far" : "")));
	}

	/** The same in a paint of the tuning shop (see Tune), or as it comes from the factory if that is 0. */
	public static CarMesh of(Car.Kind kind, boolean far, int paint) {
		return paint == 0 ? of(kind, far) : PAINTED.computeIfAbsent(kind.ordinal() * 64 + paint * 2 + (far ? 1 : 0), k -> {
			CarMesh near = of(kind, false), mesh = new CarMesh("car_" + kind.id + (far ? "_far" : ""));
			mesh.paint(near.gloss(), near, Tune.COLOURS[paint - 1]);
			return mesh;
		});
	}

	/** How much the paint shines. Every car's paint has a gloss of its own: the most common one of its door that is not matt. */
	private byte gloss() {
		int[] n = new int[256];
		for (int i = 0; i < vertices; i++) if (part[i] == Car.DOOR_L && colour[i * 4 + 3] == -1) n[gloss[i] & 255]++;
		int best = 1;
		for (int g = 2; g < 256; g++) if (n[g] > n[best]) best = g;
		return (byte) best;
	}

	/** The paint gets another colour and keeps its baked shadows: how dark it is next to the light parts of the factory's paint. In corners it shines a little less. */
	private void paint(byte shine, CarMesh factory, int rgb) {
		int[] body = java.util.stream.IntStream.range(0, factory.vertices).filter(i -> factory.gloss[i] == shine && !factory.glow[i] && factory.part[i] == BODY)
			.boxed().sorted(java.util.Comparator.comparingInt(factory::sum)).mapToInt(i -> i).toArray();
		int light = body[body.length * 4 / 5] * 4; // the lightest of all are not paint: a badge, a white stripe
		float[] base = {factory.colour[light] & 255, factory.colour[light + 1] & 255, factory.colour[light + 2] & 255};
		float length = base[0] * base[0] + base[1] * base[1] + base[2] * base[2];
		for (int i = 0; i < vertices; i++) {
			int g = gloss[i] & 255, most = shine & 255, a = i * 4;
			if (g > most || g < most * 0.9F || glow[i] || colour[a + 3] != -1) continue;
			float shade = ((colour[a] & 255) * base[0] + (colour[a + 1] & 255) * base[1] + (colour[a + 2] & 255) * base[2]) / length, off = 0;
			for (int k = 0; k < 3; k++) off = Math.max(off, Math.abs((colour[a + k] & 255) - base[k] * shade));
			if (off < 28) for (int k = 0; k < 3; k++) colour[a + k] = (byte) Math.round((rgb >> 16 - k * 8 & 255) * Math.min(1, shade));
		}
	}

	private int sum(int i) {
		return (colour[i * 4] & 255) + (colour[i * 4 + 1] & 255) + (colour[i * 4 + 2] & 255);
	}

	/** Any other model in the same format: a gun (see GunPose). */
	static CarMesh named(String name) {
		return OTHER.computeIfAbsent(name, CarMesh::new);
	}

	private CarMesh(String name) {
		this.name = name;
		try (InputStream in = CarMesh.class.getResourceAsStream("/assets/jollymod/meshes/" + name + ".bin")) {
			ByteBuffer data = ByteBuffer.wrap(in.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
			if (data.getInt() != 0x5241434A /* "JCAR" */) throw new IllegalStateException("not a car mesh");
			int count = data.getInt();
			boolean car = name.startsWith("car_");
			window = car ? count : -1; // the glass in the driver's door is a part of its own: it can break
			parts = car ? count + 1 : count;
			vertices = data.getInt();
			quads = new int[data.getInt() * 4];
			pivot = new float[parts * 3];
			for (int i = 0; i < count * 3; i++) pivot[i] = data.getFloat() / 16;
			if (car) System.arraycopy(pivot, Car.DOOR_L * 3, pivot, window * 3, 3);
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
			if (window >= 0) for (int q = solid; q < quads.length; q++) if (part[quads[q]] == Car.DOOR_L) part[quads[q]] = (byte) window;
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
			float high = 0, highAt = 0;
			for (int i = 0; i < vertices; i++) if (part[i] == BODY && Math.abs(position[i * 3]) < 0.3F && Math.abs(position[i * 3 + 2]) < 0.8F && position[i * 3 + 1] > high) {
				high = position[i * 3 + 1];
				highAt = position[i * 3 + 2];
			}
			float w = 0, l = 0;
			for (int i = 0; i < vertices; i++) if (part[i] == BODY) {
				w = Math.max(w, Math.abs(position[i * 3]));
				l = Math.max(l, Math.abs(position[i * 3 + 2]));
			}
			wide = w;
			length = l;
			roof = high;
			roofAt = highAt;
			centres = new float[parts][3];
			for (int i = 0; i < parts; i++) if (box[i] != null) for (int k = 0; k < 3; k++) centres[i][k] = (box[i][k] + box[i][k + 3]) / 2;
			dents = new Vector3f[parts];
			for (int p = 0; p < parts; p++) {
				boolean lid = p == Car.HOOD || p == Car.TRUNK, end = p == Car.FRONT || p == Car.REAR;
				dents[p] = lid ? new Vector3f(0, -1, 0) : end ? new Vector3f(0, 0, -Math.signum(centres[p][2])) : new Vector3f(-Math.signum(centres[p][0]), 0, 0);
			}
		} catch (Exception e) {
			throw new IllegalStateException("Could not load the car " + name, e);
		}
	}

	/** A part's pivot, in blocks. */
	Vector3f point(int p) {
		return new Vector3f(pivot[p * 3], pivot[p * 3 + 1], pivot[p * 3 + 2]);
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
		if (p == window) return move(Car.DOOR_L, w);
		float open = p == Car.DOOR_L || p == Car.MIRROR_L ? -w.left() : p == Car.DOOR_R || p == Car.MIRROR_R ? w.right() : 0;
		if (open != 0) { // on its hinge, and the mirror with it
			int hinge = p == Car.MIRROR_L || p == Car.DOOR_L ? Car.DOOR_L * 3 : Car.DOOR_R * 3;
			return new Matrix4f().translate(pivot[hinge], pivot[hinge + 1], pivot[hinge + 2]).rotateY(open).translate(-pivot[hinge], -pivot[hinge + 1], -pivot[hinge + 2]);
		}
		Matrix4f m = new Matrix4f();
		boolean loose = p < Car.PARTS.length && w.only() < 0 && Car.loose(w.lost(), p);
		int wheel = p - Car.WHEEL_FL;
		boolean rolls = Car.isWheel(p), steers = rolls && wheel < 2 || p == HUB_FL || p == HUB_FR;
		if (!rolls && !steers && !loose && p != STEERING && p != SHIFTER) return m;
		float x = pivot[p * 3], y = pivot[p * 3 + 1], z = pivot[p * 3 + 2];
		float shake = 0.04F * Mth.sin(w.spin() * 1.7F); // what hangs loose rattles while the car rolls
		m.translate(x, y, z);
		if (steers) m.rotateY(w.steer() * Mth.DEG_TO_RAD);
		if (loose) switch (p) {
			case Car.HOOD -> m.rotateX(0.32F + shake); // it hangs on its hinge at the windscreen, the trunk lid at the back window
			case Car.TRUNK -> m.rotateX(-0.3F - shake);
			case Car.DOOR_L -> m.rotateY(-0.35F - shake * 2);
			case Car.DOOR_R -> m.rotateY(0.35F + shake * 2);
			case Car.MIRROR_L -> m.rotateZ(0.5F + shake);
			case Car.MIRROR_R -> m.rotateZ(-0.5F - shake);
			case Car.TRIM -> m.translate(centres[p][0], centres[p][1], centres[p][2]).rotateZ(0.1F + shake).translate(-centres[p][0], -centres[p][1], -centres[p][2]);
			default -> m.rotateZ(rolls ? wheel % 2 == 0 ? 0.16F : -0.16F : 0.07F + shake * 0.3F); // a bent axle; a bumper hanging down on one side
		}
		if (rolls) m.rotateX(-w.spin()); // the model's front is -z, so rolling forwards turns the wheels backwards about x
		if (p == STEERING) m.rotateX(-TILT).rotateZ(w.steer() * STEERING_RATIO * Mth.DEG_TO_RAD).rotateX(TILT);
		if (p == SHIFTER) { // it leans in its boot
			float[] lean = SHIFT[Mth.clamp(w.gear() + 1, 0, SHIFT.length - 1)];
			m.rotateX(lean[1]).rotateZ(-lean[0]);
		}
		return m.translate(-x, -y, -z);
	}

	/** Where a hand holds the turned steering wheel (side: -1 the left hand, 1 the right one), in blocks, the front at -z. */
	public Vector3f grip(int side, float steer) {
		int p = STEERING * 3;
		return new Matrix4f().rotateX(-TILT).rotateZ(steer * STEERING_RATIO * Mth.DEG_TO_RAD).transformPosition(new Vector3f(side * STEERING_RADIUS, 0.03F, 0)).add(pivot[p], pivot[p + 1], pivot[p + 2]);
	}

	/** Draws it at the current pose. inWorld: with the level, by the graphics card (see CarGpu); else here, for items. */
	public void submit(PoseStack pose, SubmitNodeCollector collector, CarRenderer.Wheels w, int light, boolean inWorld) {
		boolean[] shown = new boolean[parts];
		boolean[] bent = new boolean[parts];
		Matrix4f[] moves = new Matrix4f[parts];
		int open = w.lost() | w.lost() >> Car.PARTS.length;
		for (int p = 0; p < parts; p++) {
			shown[p] = w.only() >= 0 ? p == w.only() || p == window && w.only() == Car.DOOR_L && (w.lost() & Car.BROKEN_WINDOW) == 0 : p == BAY_FRONT ? Car.gone(open, Car.HOOD) : p == BAY_BACK ? Car.gone(open, Car.TRUNK) : p == window ? !Car.gone(w.lost(), Car.DOOR_L) && (w.lost() & Car.BROKEN_WINDOW) == 0 : p >= Car.PARTS.length || !Car.gone(w.lost(), p);
			bent[p] = p < Car.PARTS.length && !Car.isWheel(p) && p != Car.GLASS && (w.only() >= 0 || Car.loose(w.lost(), p));
			moves[p] = move(p, w);
		}
		submit(pose, collector, moves, shown, bent, light, !Car.gone(w.lost(), Car.GLASS), inWorld);
	}

	/** The same with nothing bent, and each part where moves says. */
	void submit(PoseStack pose, SubmitNodeCollector collector, Matrix4f[] moves, boolean[] shown, int light, boolean inWorld) {
		submit(pose, collector, moves, shown, new boolean[parts], light, true, inWorld);
	}

	private void submit(PoseStack pose, SubmitNodeCollector collector, Matrix4f[] moves, boolean[] shown, boolean[] bent, int light, boolean glass, boolean inWorld) {
		if (inWorld) {
			if (model == null) model = CarGpu.upload(name, parts, position, colour, normal, gloss, glow, part, quads, solid);
			boolean[] still = new boolean[parts];
			for (int p = 0; p < parts; p++) still[p] = (moves[p].properties() & Matrix4f.PROPERTY_IDENTITY) != 0;
			CarGpu.add(model, pose.last().pose(), shown, bent, still, moves, dents, light, glass);
			return;
		}
		collector.submitCustomGeometry(pose, RenderTypes.entityCutoutCull(WHITE), (at, out) -> draw(at, out, shown, bent, moves, light, inWorld, 0, solid));
		// the glass goes last, or it would hide the people behind it
		if (!glass || solid == quads.length) return; // the doors' windows too
		collector.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucentCull(WHITE), (at, out) -> draw(at, out, shown, bent, moves, light, inWorld, solid, quads.length));
	}

	private void draw(PoseStack.Pose at, VertexConsumer out, boolean[] shown, boolean[] bent, Matrix4f[] moves, int light, boolean inWorld, int from, int to) {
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
					m.set(normal[a], normal[a + 1], normal[a + 2]);
					if (bent[part[i]]) crumple(part[i], a, v, m, place[part[i]]);
					turn[part[i]].transform(m).normalize();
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

	/** Dents in a damaged part: pushes a corner in (all of one place the same way, or it would tear) and turns its normal the way the dent slopes. */
	private void crumple(int p, int a, Vector3f v, Vector3f n, Matrix4f place) {
		float x = position[a] * 11, y = position[a + 1] * 13, z = position[a + 2] * 9;
		float dent = 0.03F * (1 + Mth.sin(x + y) * Mth.cos(z - y));
		boolean lid = p == Car.HOOD || p == Car.TRUNK, end = p == Car.FRONT || p == Car.REAR;
		place.transformPosition(position[a] - (lid || end ? 0 : Math.signum(centres[p][0]) * dent), position[a + 1] - (lid ? dent : 0), position[a + 2] - (end ? Math.signum(centres[p][2]) * dent : 0), v);
		n.add(0.35F * Mth.cos(x + y) * Mth.cos(z - y), 0, -0.35F * Mth.sin(x + y) * Mth.sin(z - y));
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
