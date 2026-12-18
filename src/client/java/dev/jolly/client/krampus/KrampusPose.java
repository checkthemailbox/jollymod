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
	/** Ticks of the roar after he is spotted, before he runs (the server waits as long). */
	public static final int ROAR_TICKS = Krampus.ROAR_TICKS;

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

		if (chasing && stateAge < ROAR_TICKS) roar(q, stateAge / ROAR_TICKS);
		if (state == Krampus.GRABBING) grab(q, stateAge);
		return q;
	}

	/** Spotted: he rears back with his arms out and roars, then drops into the run. */
	private void roar(Quaternionf[] q, float t) {
		float k = smooth(t < 0.25F ? t / 0.25F : t > 0.8F ? (1 - t) / 0.2F : 1);
		float shake = (float) Math.sin(t * 60) * 0.05F * k;
		q[SPINE].slerp(new Quaternionf().rotateX(-0.3F + shake), k);
		q[HEAD].slerp(new Quaternionf().rotateX(-0.55F).rotateY(shake), k);
		q[R_ARM].slerp(new Quaternionf().rotateX(-0.9F).rotateZ(-0.2F), k); // broom raised (wide swings tear his armpit)
		q[R_FOREARM].slerp(new Quaternionf().rotateX(-1.2F), k);
		q[L_ARM].slerp(new Quaternionf().rotateX(-0.3F).rotateZ(0.15F), k); // still holding the sack
		q[TAIL].slerp(new Quaternionf().rotateX(-0.5F).rotateY(shake * 6), k);
	}

	/**
	 * The grab (Krampus.SCARE_TICKS long): he lunges, lifts you by the neck to his face, nods out a "ho ho ho",
	 * tilts his head for "merry Christmas", then puts you down and is gone.
	 */
	private void grab(Quaternionf[] q, float t) {
		float reach = t < Krampus.LIFT_TICKS ? smooth(t / Krampus.LIFT_TICKS)
			: t > Krampus.DROP_TICK ? 1 - smooth(Math.min(1, (t - Krampus.DROP_TICK) / 6F)) : 1;
		float tremble = (float) Math.sin(t * 2.3F) * 0.03F;
		q[R_ARM].slerp(new Quaternionf().rotateX(-1.3F + tremble).rotateZ(0.55F), reach); // fist in front of his chest
		q[R_FOREARM].slerp(new Quaternionf().rotateX(-0.15F), reach);
		q[R_HAND].slerp(new Quaternionf().rotateX(0.6F), reach); // claw bent down round your neck
		q[SPINE].slerp(new Quaternionf().rotateX(0.12F), reach);
		q[R_THIGH].slerp(new Quaternionf().rotateX(-0.2F), reach); // braced
		q[L_THIGH].slerp(new Quaternionf().rotateX(0.25F), reach);
		q[L_SHIN].slerp(new Quaternionf().rotateX(0.2F), reach);
		// "ho... ho... ho...": three nods with the voice, then a slow tilt for "merry Christmas"
		float ho = t - Krampus.VOICE_TICK;
		float nod = ho > 0 && ho < 30 ? (float) Math.pow(Math.abs(Math.sin(ho / 10F * Math.PI)), 2) * 0.3F : 0;
		float tilt = ho >= 30 && ho < 70 ? (float) Math.sin((ho - 30) / 40F * Math.PI) * 0.3F : 0;
		// the model's head is turned to his left: in the grab he turns it back to stare you in the face
		q[HEAD] = new Quaternionf().slerp(new Quaternionf().rotateY(-0.6F), reach).rotateX(nod - 0.1F * reach).rotateZ(tilt);
		q[SPINE].rotateX(nod * 0.3F);
	}

	private static float smooth(float t) {
		t = Math.max(0, Math.min(1, t));
		return t * t * (3 - 2 * t);
	}

	private static float clamp(float v, float max) {
		return Math.max(-max, Math.min(max, v));
	}
}
