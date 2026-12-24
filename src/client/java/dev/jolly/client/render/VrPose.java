package dev.jolly.client.render;

import dev.jolly.net.Net;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.EnumSet;

/**
 * Somebody in VR on the player's model: the head is where theirs is, the hands hold what they hold just as they hold it, the
 * arms bend at the elbows to get there, and the body and legs follow the head down when they duck.
 */
public final class VrPose {
	/** The two halves of an arm that can bend. They are children of the arm, which itself is how the hand is turned. */
	private static final String UPPER = "jolly_upper", LOWER = "jolly_lower", SLEEVE = "sleeve";
	/** Down an arm from its joint, in pixels: the elbow and the palm. */
	private static final float ELBOW = 4, PALM = DriverArms.PALM;

	private final Vector3f head, main, off;
	private final Quaternionf headTurn, mainTurn, offTurn;
	private final boolean leftHanded, legless;
	private final float tall;
	private float yaw;
	private boolean crouching, sitting, arms;

	private VrPose(Net.Vr a, Net.Vr b, float t) {
		tall = Mth.lerp(t, a.tall(), b.tall());
		leftHanded = b.leftHanded();
		legless = b.legless();
		head = a.head().at().lerp(b.head().at(), t, new Vector3f());
		main = a.main().at().lerp(b.main().at(), t, new Vector3f());
		off = a.off().at().lerp(b.off().at(), t, new Vector3f());
		headTurn = a.head().turn().slerp(b.head().turn(), t, new Quaternionf());
		mainTurn = a.main().turn().slerp(b.main().turn(), t, new Quaternionf());
		offTurn = a.off().turn().slerp(b.off().turn(), t, new Quaternionf());
	}

	public static VrPose between(Net.Vr before, Net.Vr now, float partialTicks) {
		return new VrPose(before, now, partialTicks);
	}

	public boolean leftHanded() {
		return leftHanded;
	}

	/** Turns the whole player the way they stand and sizes them. False if the game has them do something where that makes no sense. */
	public boolean extract(AvatarRenderState state, float scale, boolean crouching, boolean arms) {
		if (state.isFallFlying || state.swimAmount > 0 || state.deathTime > 0 || state.isAutoSpinAttack || state.hasPose(net.minecraft.world.entity.Pose.SLEEPING)) return false;
		this.arms = arms;
		sitting = state.isPassenger;
		this.crouching = crouching;
		state.isCrouching = false; // that is done here
		if (!sitting) state.bodyRot = facing();
		yaw = state.bodyRot * Mth.DEG_TO_RAD;
		state.scale = scale * tall; // not *=: Lunar Client keeps a state for several frames, they would grow with each
		return true;
	}

	/** Where the body faces, in degrees: where the head does, and a bit to where the hands are. */
	private float facing() {
		Vector3f to = headTurn.transform(new Vector3f(0, 0, -1)), up = headTurn.transform(new Vector3f(0, 1, 0));
		to.sub(up.mul(to.y)); // looking straight down, the top of the head shows the way
		to.y = 0;
		if (to.lengthSquared() < 1e-4F) return 0;
		to.normalize();
		Vector3f hands = main.add(off, new Vector3f()).mul(0.5F).sub(head);
		hands.y = 0;
		if (hands.dot(to) > 0) to.add(hands.mul(0.8F));
		return (float) Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG;
	}

	/** From the world, seen from their feet, to the pixels of the model (y down, the front at -z). */
	private Vector3f at(Vector3fc v) {
		Vector3f u = v.rotateY(yaw - Mth.PI, new Vector3f()).mul(16 / DriverArms.SCALE / tall);
		return new Vector3f(-u.x, 24 - u.y, u.z);
	}

	private Quaternionf turn(Quaternionfc q) {
		Quaternionf t = new Quaternionf().rotationY(yaw - Mth.PI).mul(q);
		return new Quaternionf(-t.x, -t.y, t.z, t.w);
	}

	private static void put(ModelPart part, Vector3f at, Quaternionf turn) {
		Vector3f e = turn.getEulerAnglesZYX(new Vector3f());
		Matrix3f m = turn.get(new Matrix3f());
		if (Math.abs(m.m02) > 0.99999F) e.set(0, -Math.signum(m.m02) * Mth.HALF_PI, (float) Mth.atan2(-m.m10, m.m11)); // straight to a side two of the angles are the same turn
		part.setPos(at.x, at.y, at.z);
		part.setRotation(e.x, e.y, e.z);
	}

	/** After the game has posed the model. */
	public void apply(PlayerModel m, boolean slim) {
		Quaternionf look = turn(headTurn);
		if (legless) m.leftLeg.visible = m.rightLeg.visible = false;
		if (legless && !sitting) {
			Vector3f neck = at(head).add(look.transform(new Vector3f(0, 3.65F, 4)));
			put(m.head, neck, look);
			m.body.setPos(neck.x, neck.y, neck.z);
			m.body.setRotation(0, 0, 0);
			m.body.yScale = Mth.clamp((24 - neck.y) / 12, 0.3F, 1); // low as they are, the body ends at the ground
		} else if (sitting) {
			put(m.head, new Vector3f(m.head.x, m.head.y, m.head.z), look);
		} else {
			Vector3f neck = at(head).add(look.transform(new Vector3f(0, 3.65F, 4))); // from the eyes; 0 for whoever stands upright
			if (crouching) neck.y = Math.max(neck.y, 3);
			neck.set(Mth.clamp(neck.x, -8, 8), Mth.clamp(neck.y, -3, 17), Mth.clamp(neck.z, -8, 8));
			// they duck (a little bit is no more than a nod): the back leans forwards and the thighs come up as much, so that the feet stay under the head
			float low = Math.max(0, neck.y), bend = (float) Math.acos(1 - low * low / (low + 1) / 24), hip = neck.y + 12 * Mth.cos(bend), back = neck.z + 12 * Mth.sin(bend);
			put(m.head, neck, look);
			m.body.setPos(neck.x, neck.y, neck.z);
			m.body.setRotation(bend, 0, 0);
			m.rightLeg.setPos(neck.x - 1.9F, hip, back);
			m.leftLeg.setPos(neck.x + 1.9F, hip, back);
			m.rightLeg.xRot -= bend;
			m.leftLeg.xRot -= bend;
		}
		if (!arms) return;
		arm(m, leftHanded ? off : main, leftHanded ? offTurn : mainTurn, 1, slim);
		arm(m, leftHanded ? main : off, leftHanded ? mainTurn : offTurn, -1, slim);
	}

	/** side: 1 right, -1 left. */
	private void arm(PlayerModel m, Vector3f where, Quaternionf turned, int side, boolean slim) {
		ModelPart arm = side > 0 ? m.rightArm : m.leftArm, sleeve = side > 0 ? m.rightSleeve : m.leftSleeve;
		float middle = side * (slim ? -0.5F : -1); // the arm's middle is that far from its joint
		Vector3f hand = at(where);
		// the arm itself is the hand: what it holds hangs on it. A hand points to where an arm hanging down does
		Quaternionf grip = turn(turned).rotateX(-Mth.HALF_PI);
		Vector3f joint = new Vector3f(hand).sub(grip.transform(new Vector3f(middle, PALM, 0)));
		put(arm, joint, grip);
		if (!arm.hasChild(UPPER)) return;

		Quaternionf body = new Quaternionf().rotationZYX(m.body.zRot, m.body.yRot, m.body.xRot);
		Vector3f shoulder = body.transform(new Vector3f(side * -5 + middle, 2, 0)).add(m.body.x, m.body.y, m.body.z);
		Vector3f to = new Vector3f(hand).sub(shoulder);
		float far = Math.max(to.length(), 1.5F), longer = Mth.clamp(far / PALM, 1, 1.35F), upper = ELBOW * longer, lower = (PALM - ELBOW) * longer;
		if (to.lengthSquared() < 1e-4F) to.set(0, 1, 0);
		to.normalize();
		if (far > PALM * longer) shoulder.set(to).mul(-PALM * longer).add(hand); // out of reach: the shoulder goes along
		far = Math.min(far, PALM * longer);
		// elbows point down, out and back
		Vector3f out = new Vector3f(side * -0.6F, 1, 0.5F);
		out.sub(new Vector3f(to).mul(out.dot(to)));
		if (out.lengthSquared() < 1e-4F) out.set(side * -1, 0, 0);
		out.normalize();
		float along = (upper * upper - lower * lower + far * far) / (2 * far), aside = Mth.sqrt(Math.max(0, upper * upper - along * along));
		Vector3f elbow = new Vector3f(to).mul(along).add(new Vector3f(out).mul(aside)).add(shoulder);

		arm.skipDraw = sleeve.skipDraw = true;
		half(arm, UPPER, sleeve.visible, joint, grip, shoulder, new Vector3f(elbow).sub(shoulder), out, new Vector3f(middle, 0, 0), longer);
		half(arm, LOWER, sleeve.visible, joint, grip, elbow, new Vector3f(hand).sub(elbow), out, new Vector3f(middle, ELBOW * longer, 0), longer);
	}

	/** Puts half an arm so that its point `pivot` is at `at`, along `down`, with its back towards the elbow's side. */
	private static void half(ModelPart arm, String name, boolean sleeve, Vector3f joint, Quaternionf grip, Vector3f at, Vector3f down, Vector3f back, Vector3f pivot, float longer) {
		ModelPart part = arm.getChild(name);
		Vector3f y = down.normalize(), z = new Vector3f(back).sub(new Vector3f(y).mul(back.dot(y)));
		if (z.lengthSquared() < 1e-4F) z.set(0, 0, 1).sub(new Vector3f(y).mul(y.z));
		z.normalize();
		Quaternionf turn = new Matrix3f(new Vector3f(y).cross(z), y, z).getNormalizedRotation(new Quaternionf());
		Quaternionf undo = grip.conjugate(new Quaternionf()); // it hangs on the arm, which is turned like the hand
		put(part, undo.transform(new Vector3f(at).sub(turn.transform(pivot)).sub(joint)), undo.mul(turn, new Quaternionf()));
		part.yScale = longer;
		part.visible = true;
		part.getChild(SLEEVE).visible = sleeve;
	}

	/** Back to arms in one piece: the same model draws every player. Also for a player's model that was just made, `root` is all of it. */
	public static ModelPart whole(ModelPart root) {
		for (String side : new String[] {"right", "left"}) {
			ModelPart arm = root.getChild(side + "_arm");
			arm.skipDraw = arm.getChild(side + "_sleeve").skipDraw = false;
			if (arm.hasChild(UPPER)) arm.getChild(UPPER).visible = arm.getChild(LOWER).visible = false;
		}
		return root;
	}

	// ---------- the arms in two halves ----------

	/** Adds them to a player's model; slim: arms 3 pixels wide. */
	public static void split(MeshDefinition mesh, CubeDeformation grow, boolean slim) {
		PartDefinition root = mesh.getRoot();
		int wide = slim ? 3 : 4;
		split(root.getChild("right_arm"), 40, 16, 40, 32, slim ? -2 : -3, wide, grow, false);
		split(root.getChild("left_arm"), 32, 48, 48, 48, -1, wide, grow, false);
	}

	/** Adds them to a chestplate, which has no sleeves and the right arm mirrored on the left. */
	public static void splitArmor(MeshDefinition chest, CubeDeformation grow) {
		split(chest.getRoot().getChild("right_arm"), 40, 16, -1, 0, -3, 4, grow, false);
		split(chest.getRoot().getChild("left_arm"), 40, 16, -1, 0, -1, 4, grow, true);
	}

	private static void split(PartDefinition arm, int u, int v, int sleeveU, int sleeveV, int x, int wide, CubeDeformation grow, boolean mirror) {
		for (boolean upper : new boolean[] {true, false}) {
			PartDefinition part = arm.addOrReplaceChild(upper ? UPPER : LOWER, half(upper, u, v, x, wide, grow, mirror), PartPose.ZERO);
			part.addOrReplaceChild(SLEEVE, sleeveU < 0 ? CubeListBuilder.create() : half(upper, sleeveU, sleeveV, x, wide, grow.extend(0.25F), mirror), PartPose.ZERO);
		}
	}

	/** They overlap by two pixels, or a bent elbow would have a gap. */
	private static CubeListBuilder half(boolean upper, int u, int v, int x, int wide, CubeDeformation grow, boolean mirror) {
		CubeListBuilder cubes = CubeListBuilder.create().mirror(mirror);
		if (upper) return cubes.texOffs(u, v).addBox(x, -2, -2, wide, 7, 4, grow);
		// the end of the arm is painted at the top of its part of the skin: a box without height has only that
		return ((Boxes) ((Boxes) cubes.texOffs(u, v + 5)).jolly$box(x, 3, -2, wide, 7, 4, grow, EnumSet.complementOf(EnumSet.of(Direction.UP)))
			.texOffs(u, v)).jolly$box(x, 10, -2, wide, 0, 4, grow, EnumSet.of(Direction.UP));
	}

	/** A box with only some of its sides that also grows; the game's own builder has no such method. */
	public interface Boxes {
		CubeListBuilder jolly$box(float x, float y, float z, float w, float h, float d, CubeDeformation grow, java.util.Set<Direction> sides);
	}
}
