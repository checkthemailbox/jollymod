package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jolly.feature.Clip;
import dev.jolly.feature.Guns;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.List;

/**
 * How somebody holds, fires and reloads a gun, on players and on the people of Calora: first where the gun is, then what
 * moves on it (the magazine in the left hand, the slide, the pump, the bolt), and then both hands reach for their places on it.
 * What a shot does to all that, and how a gun comes up to the eye, are animations made in Blender (blender/build_anims.py).
 * The guns and those places come from blender/build_guns.py. Everything is in blocks, in the space of a player's model (y down,
 * x to its left, the front at -z) or in that of the gun (y up, the muzzle at -z, 0 at the grip).
 */
public final class GunPose {
	/** Parts of the models, and the points after them. */
	static final int MAG = 1, SLIDE = 2, SHELL = 3, RIGHT = 4, LEFT = 5, LOAD = 6, PULL = 7, MUZZLE = 8, EYE = 9, ALL = 10;
	/** Where the eyes are in a player's model, and where the left hand finds a new magazine: at the hip. */
	private static final Vector3f EYES = new Vector3f(0, -3.65F / 16, 0), BELT = new Vector3f(4.5F / 16, 11F / 16, -3.5F / 16);

	private final Guns.Gun gun;
	/** Somebody's shot, so many seconds ago; no two are quite the same: side says how far it goes to which side, about -1 to 1. */
	public record Shot(float age, float side) {}

	/** How far it is raised, 0 to 1 (a little further on the way); how far they are with reloading, 0 to 1, or -1. */
	private final float up, reload;
	/** Their last shots, the newest at the end; the animation of one; and what all of them together do to the gun and to the body (pixels back, degrees leaning back). */
	private final List<Shot> shots;
	private final Clip fire;
	private final Matrix4f kick = new Matrix4f(), lift = new Matrix4f();
	private float push, lean;
	private final CarMesh mesh;
	private final Matrix4f[] moves = new Matrix4f[ALL];
	private final boolean[] shown = new boolean[ALL];
	private Vector3f belt = BELT;
	/** Where the gun is, once somebody took the pose. */
	private Matrix4f place;
	private Vector3f right, left;

	public GunPose(Guns.Gun gun, float up, float reload, List<Shot> shots) {
		this.gun = gun;
		this.reload = reload;
		this.shots = shots;
		this.mesh = mesh(gun);
		fire = fire(gun);
		Clip raise = Clip.of("raise");
		this.up = raise.at("blend", up).amount();
		Clip.Key r = raise.at("gun", up);
		lift.translation(r.at()).rotate(r.turn());
		for (Shot s : shots) { // quick ones add up
			Clip.Key g = fire.at("gun", s.age), b = fire.at("body", s.age);
			Vector3f turn = g.turn().getEulerAnglesXYZ(new Vector3f());
			kick.translate(g.at()).rotateXYZ(turn.x * (1 + 0.12F * s.side), turn.y * s.side * 1.6F, turn.z * s.side);
			push += b.at().z;
			lean += b.turn().getEulerAnglesXYZ(new Vector3f()).x;
		}
	}

	/** What a shot of a gun looks like. */
	public static Clip fire(Guns.Gun gun) {
		return Clip.of("fire_" + gun.id());
	}

	static CarMesh mesh(Guns.Gun gun) {
		return CarMesh.named("gun_" + gun.id());
	}

	/** How far in front of a player's eyes the muzzle is when they aim. */
	public static float muzzle(Guns.Gun gun) {
		return 0.55F - mesh(gun).point(MUZZLE).z;
	}

	/** When a reload can be heard, as parts of it: the magazine out and in (or each shell), and then the slide. */
	public static float[] clicks(Guns.Gun gun) {
		return gun == Guns.Gun.SHOTGUN ? new float[] {0.23F, 0.42F, 0.61F, 0.8F, 0.94F} : new float[] {0.18F, 0.645F, 0.85F};
	}

	private static float smooth(float t) {
		t = Mth.clamp(t, 0, 1);
		return t * t * (3 - 2 * t);
	}

	/** Up from 0 to 1 and down again while t goes from 0 to 1. */
	private static float there(float t) {
		return t <= 0 || t >= 1 ? 0 : t < 0.4F ? smooth(t / 0.4F) : smooth((1 - t) / 0.6F);
	}

	/** How far part 2 slides back. */
	private float travel() {
		return switch (gun) {
			case PISTOL -> 0.06F;
			case SMG -> 0.09F;
			case RIFLE, SHOTGUN -> 0.12F;
			case SNIPER -> 0.115F;
		};
	}

	/** Moves the parts and the hands, with the gun at its place already. */
	private void work() {
		for (int i = 0; i < ALL; i++) moves[i] = new Matrix4f();
		Arrays.fill(shown, true);
		shown[SHELL] = false;
		Vector3f hold = mesh.point(LEFT), load = mesh.point(LOAD), pull = mesh.point(PULL), hand = hold;
		Vector3f grip = mesh.point(RIGHT);
		float slide = 0, bolt = -1; // bolt: how far the right hand is with opening and closing it
		Clip.Key fired = shots.isEmpty() ? null : fire.at("slide", shots.getLast().age);
		float onBolt = shots.isEmpty() ? 0 : fire.at("bolt", shots.getLast().age).amount();
		if (reload >= 0) {
			Vector3f belt = new Matrix4f(place).invert().transformPosition(new Vector3f(this.belt));
			if (gun == Guns.Gun.SHOTGUN) { // shell by shell, then the pump
				float shells = (reload - 0.1F) / 0.76F * 4, u = shells - Mth.floor(shells);
				if (reload < 0.1F) hand = mix(hold, belt, reload / 0.1F);
				else if (reload < 0.86F) {
					Vector3f inside = new Vector3f(load).add(0, 0.03F, -0.12F);
					hand = u < 0.55F ? mix(belt, load, u / 0.55F) : u < 0.7F ? mix(load, inside, (u - 0.55F) / 0.15F) : mix(inside, belt, (u - 0.7F) / 0.3F);
					shown[SHELL] = u < 0.7F;
					moves[SHELL].translation(new Vector3f(hand).sub(load));
				} else hand = mix(belt, hold, (reload - 0.86F) / 0.05F);
				slide = there((reload - 0.91F) / 0.08F);
			} else {
				Vector3f out = new Vector3f(load).add(0, -0.32F, 0.03F), back = new Vector3f(pull).add(0, 0, travel());
				boolean pulls = gun != Guns.Gun.SNIPER;
				hand = along(new float[] {0, 0.13F, 0.18F, 0.29F, 0.41F, 0.46F, 0.57F, 0.645F, 0.69F, 0.77F, 0.84F, 0.87F, 1},
					hold, load, load, out, belt, belt, out, load, load, pulls ? pull : hold, pulls ? back : hold, pulls ? back : hold, hold);
				if (reload > 0.18F && reload < 0.645F) { // it is in the hand: the old one goes to the belt, a full one comes from there
					Vector3f off = new Vector3f(hand).sub(load);
					float rock = gun == Guns.Gun.RIFLE ? Mth.sin(Math.min(1, off.length() / 0.3F) * Mth.PI) * 0.4F : 0; // it hooks in at its front edge
					moves[MAG].translation(hand).rotateX(rock).translate(-load.x, -load.y, -load.z);
					shown[MAG] = reload < 0.41F || reload > 0.46F;
				}
				if (pulls) slide = reload < 0.77F ? 0 : reload < 0.84F ? smooth((reload - 0.77F) / 0.07F) : Math.max(0, 1 - (reload - 0.84F) / 0.02F);
				else bolt = (reload - 0.68F) / 0.32F;
			}
		}
		slide *= travel();
		if (bolt > 0 && bolt < 1) { // up, back, forwards, down
			float q = (bolt - 0.18F) / 0.64F, turn = smooth(q / 0.2F) * smooth((1 - q) / 0.2F);
			slide = travel() * smooth((q - 0.2F) / 0.25F) * smooth((0.8F - q) / 0.25F);
			Vector3f axis = mesh.point(SLIDE);
			moves[SLIDE].translate(axis.x, axis.y, axis.z + slide).rotateZ(turn * 1.05F).translate(-axis.x, -axis.y, -axis.z);
			grip = mix(grip, moves[SLIDE].transformPosition(new Vector3f(pull)), Math.min(bolt, 1 - bolt) / 0.16F);
		} else if (fired != null && reload < 0) { // what the shot does: the slide, the pump, or the hand that works the bolt
			Vector3f axis = mesh.point(SLIDE);
			slide = fired.at().z;
			moves[SLIDE].translate(axis.x, axis.y, axis.z + slide).rotate(fired.turn()).translate(-axis.x, -axis.y, -axis.z);
			if (onBolt > 0) grip = new Vector3f(grip).lerp(moves[SLIDE].transformPosition(new Vector3f(pull)), onBolt);
		} else moves[SLIDE].translate(0, 0, slide);
		if (gun == Guns.Gun.SHOTGUN && (reload < 0 || reload > 0.9F)) hand = new Vector3f(hand).add(0, 0, slide);
		right = place.transformPosition(new Vector3f(grip)).mul(16);
		left = place.transformPosition(new Vector3f(hand)).mul(16);
	}

	private Vector3f along(float[] when, Vector3f... where) {
		int i = 1;
		while (i < when.length - 1 && when[i] < reload) i++;
		return mix(where[i - 1], where[i], (reload - when[i - 1]) / (when[i] - when[i - 1]));
	}

	private static Vector3f mix(Vector3f a, Vector3f b, float t) {
		return new Vector3f(a).lerp(b, smooth(t));
	}

	/** At a place given in pixels, turned: yaw to the model's right, then pitch downwards, then rolled. */
	private static Matrix4f at(float x, float y, float z, float yaw, float pitch, float roll) {
		return new Matrix4f().translate(x / 16, y / 16, z / 16).rotateY(yaw).rotateX(pitch).rotateZ(Mth.PI + roll);
	}

	private static Matrix4f mix(Matrix4f a, Matrix4f b, float t) {
		if (t <= 0) return a;
		return new Matrix4f().translation(a.getTranslation(new Vector3f()).lerp(b.getTranslation(new Vector3f()), t))
			.rotate(a.getNormalizedRotation(new Quaternionf()).slerp(b.getNormalizedRotation(new Quaternionf()), t));
	}

	/** Gives a model the pose. seated: the body stays as it is. */
	public void apply(HumanoidModel<?> m, boolean slim, boolean seated) {
		boolean one = gun == Guns.Gun.PISTOL;
		ModelPart arm = m.rightArm;
		float busy = reload < 0 ? 0 : Math.min(smooth(reload / 0.12F), smooth((1 - reload) / 0.1F));
		Matrix4f low;
		if (one) { // in the right hand, wherever that swings
			Vector3f palm = mesh.point(RIGHT);
			low = new Matrix4f().translate(arm.x / 16, arm.y / 16, arm.z / 16).rotateZYX(arm.zRot, arm.yRot, arm.xRot)
				.translate((slim ? -0.5F : -1) / 16, DriverArms.PALM / 16, 0).rotateX(0.75F).rotateZ(Mth.PI).translate(-palm.x, -palm.y, -palm.z);
		} else low = at(-3.2F, 5.6F + m.head.y + arm.xRot * 0.5F, -5.5F, -0.7F, 0.42F, 0.1F); // across the chest
		Matrix4f aimed = new Matrix4f().translate(m.head.x / 16, m.head.y / 16, m.head.z / 16).rotateY(m.head.yRot).rotateX(m.head.xRot)
			.mul(one ? at(-2, -0.6F, -10, 0, 0, 0) : at(-4.6F, 0.3F, -9, 0, 0, 0));
		Matrix4f loading = one ? at(-2, 2 + m.head.y, -8.5F, -0.35F, -0.35F, -0.35F) : at(-3.4F, 3.2F + m.head.y, -8, -0.3F, -0.25F, -0.4F);
		place = mix(mix(low, aimed, up).mul(lift), loading, busy).mul(kick);
		work();
		boolean both = !one || up > 0 || reload >= 0;
		float turn = seated ? 0 : (one ? 0 : 0.42F) - push * 0.05F; // the left shoulder goes ahead, so that the arm reaches
		if (turn != 0) m.body.yRot = turn;
		if (!seated) { // the blow goes through the shoulder into the body
			m.body.xRot -= lean;
			m.head.xRot -= lean * 0.35F;
		}
		m.head.xRot = Mth.lerp(busy * 0.7F, m.head.xRot, 0.45F); // eyes on the gun
		float x = 5 * Mth.cos(turn), z = 5 * Mth.sin(turn), y = arm.y, w = one ? Mth.clamp(Math.max(up, busy), 0, 1) : 1;
		if (one && up == 0 && reload < 0) return; // the arm swings freely
		DriverArms.reach(arm, right, 1, slim, new Vector3f(-x, y, z + push * 0.5F));
		if (both) {
			ModelPart l = m.leftArm;
			float ax = l.x, ay = l.y, az = l.z, rx = l.xRot, ry = l.yRot, rz = l.zRot;
			DriverArms.reach(l, left, -1, slim, new Vector3f(x, y, -z));
			l.setPos(Mth.lerp(w, ax, l.x), Mth.lerp(w, ay, l.y), Mth.lerp(w, az, l.z));
			l.setRotation(Mth.lerp(w, rx, l.xRot), Mth.lerp(w, ry, l.yRot), Mth.lerp(w, rz, l.zRot));
		}
	}

	/** Draws it on the model that took the pose; false if none did (somebody swims). */
	public boolean submit(PoseStack pose, SubmitNodeCollector collector, int light) {
		if (place == null) return false;
		draw(pose, collector, light, CarGpu.open());
		return true;
	}

	private void draw(PoseStack pose, SubmitNodeCollector collector, int light, boolean inWorld) {
		pose.pushPose();
		pose.mulPose(place);
		mesh.submit(pose, collector, moves, shown, light, inWorld);
		for (Shot s : shots) {
			Clip.Key c = fire.at("case", s.age);
			if (c.amount() > 0.5F) extra("gun_case", new Matrix4f().translation(c.at().x, c.at().y, c.at().z).translate(0.1F * s.side * s.age, 0, 0).rotate(c.turn()), pose, collector, light, inWorld);
		}
		float fire = shots.isEmpty() ? 0 : this.fire.at("flash", shots.getLast().age).amount();
		if (fire > 0.05F) {
			float big = fire * (gun == Guns.Gun.PISTOL || gun == Guns.Gun.SMG ? 0.75F : gun == Guns.Gun.RIFLE ? 1 : 1.35F) * (1 + 0.25F * shots.getLast().side);
			extra("gun_flash", new Matrix4f().translate(mesh.point(MUZZLE)).rotateZ(shots.getLast().side * 9).scale(big), pose, collector, light, inWorld);
		}
		pose.popPose();
	}

	/** A bullet on its way: a thin streak of the muzzle's light, at a place relative to the camera. */
	public static void streak(Vector3f at, Vector3f way, SubmitNodeCollector collector) {
		extra("gun_flash", new Matrix4f().rotate(new org.joml.Quaternionf().rotationTo(new Vector3f(0, 0, -1), way)).scale(0.07F, 0.07F, 9), at(at), collector, 0xF000F0, true);
	}

	private static PoseStack at(Vector3f place) {
		PoseStack pose = new PoseStack();
		pose.translate(place.x, place.y, place.z);
		return pose;
	}

	/** Something beside the gun, in its space. */
	private static void extra(String name, Matrix4f at, PoseStack pose, SubmitNodeCollector collector, int light, boolean inWorld) {
		CarMesh.named(name).submit(pose, collector, new Matrix4f[] {at}, new boolean[] {true}, light, inWorld);
	}

	/** Where the gun in a hand in VR points: so big that it looks the same at any distance. */
	public static void spot(Vector3f at, Vector3f way, float far, SubmitNodeCollector collector) {
		extra("gun_flash", new Matrix4f().rotate(new org.joml.Quaternionf().rotationTo(new Vector3f(0, 0, -1), way)).scale(0.08F * Mth.clamp(far, 1, 60)), at(at), collector, 0xF000F0, true);
	}

	/** How a gun lies in a hand in VR: the space of the controller has y up and points to -z, in metres. */
	private static Matrix4f held(CarMesh mesh) {
		Vector3f grip = mesh.point(RIGHT);
		return new Matrix4f().translation(-grip.x, -grip.y, -grip.z + 0.04F);
	}

	/** Where the muzzle is from a hand in VR. */
	public static Vector3f barrel(Guns.Gun gun) {
		CarMesh mesh = mesh(gun);
		return held(mesh).transformPosition(new Vector3f(mesh.point(MUZZLE)));
	}

	/** The gun in your own hand in VR; the hands are drawn by Vivecraft, and a full magazine comes up from below. */
	public void submitHand(PoseStack pose, SubmitNodeCollector collector, int light) {
		place = held(mesh).mul(kick);
		belt = new Vector3f(-0.1F, -0.5F, 0.1F);
		work();
		draw(pose, collector, light, false);
	}

	/** Looking through the scope: only what is seen in it is drawn (CityClient). */
	public static boolean scoped(Guns.Gun gun, float aim) {
		return gun == Guns.Gun.SNIPER && aim > 0.85F;
	}

	/** Your own arms and gun in your own view. lowered: how far it is still below the view after you took it out. */
	public void submitView(LocalPlayer player, PoseStack pose, SubmitNodeCollector collector, int light, float aim, float lowered) {
		boolean one = gun == Guns.Gun.PISTOL;
		float busy = reload < 0 ? 0 : Math.min(smooth(reload / 0.12F), smooth((1 - reload) / 0.1F));
		Vector3f eye = mesh.point(EYE);
		Matrix4f hip = at(-3.4F, 0.6F, one ? -10 : -8.5F, 0.05F, 0, 0), sights = new Matrix4f().translate(EYES).rotateZ(Mth.PI).translate(-eye.x, -eye.y, -eye.z);
		Matrix4f loading = one ? at(-1.4F, -2.4F, -11, -0.45F, -0.45F, -0.3F) : at(-3.2F, -2.2F, -11, -0.5F, -0.35F, -0.35F); // high, to see the magazine
		place = new Matrix4f().translate(0, lowered * 0.5F, 0).mul(mix(mix(hip, sights, smooth(aim)), loading, busy)).mul(mix(kick, new Matrix4f(), aim * 0.6F)); // through the sights it stays in line
		work();
		pose.pushPose();
		pose.scale(-DriverArms.SCALE, -DriverArms.SCALE, DriverArms.SCALE);
		pose.translate(-EYES.x, -EYES.y, -EYES.z);
		if (!scoped(gun, aim)) {
			draw(pose, collector, light, false);
			DriverArms.submit(player, left, right, pose, collector, light);
		}
		pose.popPose();
	}
}
