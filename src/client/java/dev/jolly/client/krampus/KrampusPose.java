package dev.jolly.client.krampus;

import dev.jolly.entity.Krampus;
import org.joml.Quaternionf;

/**
 * Krampus's animations, as a rotation per bone of the rigged mesh (bone order from blender/rig_krampus.py).
 * Model space: y up, he faces +Z, his right is -X. A positive turn about X swings a hanging limb backwards
 * and tips an upright one forwards.
 */
public final class KrampusPose {
	public static final int ROOT = 0, SPINE = 1, HEAD = 2, R_ARM = 3, R_FOREARM = 4, R_HAND = 5, L_ARM = 6, L_FOREARM = 7,
		R_THIGH = 8, R_SHIN = 9, R_FOOT = 10, L_THIGH = 11, L_SHIN = 12, L_FOOT = 13, TAIL = 14, BONES = 15;

	/** Whole-body offsets that go with a pose: how high he bobs. */
	public float lift;

	/**
	 * @param walk      walk cycle position, {@code walkAnimation.position}
	 * @param speed     how fast he walks, 0 to 1
	 * @param stateAge  ticks since he entered his current state
	 * @param age       ticks he has lived, for breathing and the tail
	 * @param headYaw   head turn relative to the body, radians
	 * @param headPitch head pitch, radians (positive looks down)
	 */
	public Quaternionf[] pose(int state, float walk, float speed, float stateAge, float age, float headYaw, float headPitch) {
		Quaternionf[] q = new Quaternionf[BONES];
		for (int i = 0; i < BONES; i++) q[i] = new Quaternionf();
		boolean chasing = state == Krampus.CHASING;
		float run = chasing ? 1F : 0.6F;
		speed = Math.min(1, speed * (chasing ? 1 : 1.6F));
		float phase = walk * (chasing ? 0.5F : 0.6662F);
		float swing = (float) Math.sin(phase) * run * speed, step = (float) Math.cos(phase);
		float rFlex = Math.max(0, step) * run * speed, lFlex = Math.max(0, -step) * run * speed;
		float breath = (float) Math.sin(age * 0.08F);

		// legs: thighs swing, knees fold back as the leg comes forward, hooves stay flat
		q[R_THIGH].rotateX(-swing * 0.75F);
		q[L_THIGH].rotateX(swing * 0.75F);
		q[R_SHIN].rotateX(rFlex * 0.9F);
		q[L_SHIN].rotateX(lFlex * 0.9F);
		q[R_FOOT].rotateX(-rFlex * 0.5F);
		q[L_FOOT].rotateX(-lFlex * 0.5F);
		lift = Math.abs(step) * 0.07F * run * speed;

		// body: a hunched walk, a low lean when he runs, breathing when he stands
		float lean = chasing ? 0.38F : 0.06F + breath * 0.02F;
		q[SPINE].rotateX(lean).rotateY(swing * 0.12F);
		q[ROOT].rotateZ(swing * 0.05F);
		q[TAIL].rotateY((float) Math.sin(age * (chasing ? 0.35F : 0.09F)) * (chasing ? 0.5F : 0.3F)).rotateX((float) Math.sin(age * 0.07F) * 0.12F);

		// arms: the broom arm swings, the sack arm only a little; running, he reaches out for you
		if (chasing) {
			q[R_ARM].rotateX(-1.25F + swing * 0.35F).rotateZ(-0.15F);
			q[R_FOREARM].rotateX(-0.35F);
			q[L_ARM].rotateX(-swing * 0.2F);
		} else {
			q[R_ARM].rotateX(swing * 0.6F + breath * 0.03F);
			q[R_FOREARM].rotateX(-Math.abs(swing) * 0.25F);
			q[L_ARM].rotateX(-swing * 0.15F);
		}

		// the head follows whoever he is looking at
		q[HEAD].rotateY(clamp(headYaw, 1.1F)).rotateX(clamp(headPitch, 0.7F));

		if (state == Krampus.SCARING) scare(q, stateAge);
		return q;
	}

	/** The jumpscare: in three ticks he is bent down to your face, arms up, his head rattling while he screams. */
	private void scare(Quaternionf[] q, float t) {
		float lunge = smooth(t / 3), rattle = (float) Math.sin(t * 5.1F) * 0.12F, jerk = (float) Math.sin(t * 3.3F) * 0.08F;
		q[SPINE].slerp(new Quaternionf().rotateX(0.5F + jerk * 0.5F), lunge);
		q[HEAD] = new Quaternionf().slerp(new Quaternionf().rotateY(-0.6F + jerk).rotateX(-0.45F).rotateZ(rattle), lunge); // the model's head is turned to his left
		q[R_ARM].slerp(new Quaternionf().rotateX(-1.5F + jerk).rotateZ(-0.2F), lunge); // (wide swings tear his armpit)
		q[R_FOREARM].slerp(new Quaternionf().rotateX(-0.9F + rattle), lunge);
		q[L_ARM].slerp(new Quaternionf().rotateX(-0.3F).rotateZ(0.15F), lunge); // still holding the sack
		q[R_THIGH].slerp(new Quaternionf().rotateX(-0.2F), lunge);
		q[L_THIGH].slerp(new Quaternionf().rotateX(0.25F), lunge);
		q[L_SHIN].slerp(new Quaternionf().rotateX(0.2F), lunge);
	}

	private static float smooth(float t) {
		t = Math.max(0, Math.min(1, t));
		return t * t * (3 - 2 * t);
	}

	private static float clamp(float v, float max) {
		return Math.max(-max, Math.min(max, v));
	}
}
