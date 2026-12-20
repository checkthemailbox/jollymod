package dev.jolly.client.world;

import dev.jolly.world.Fiend.Move;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

/** How the creatures of the dimensions move. The bones are those of blender/worlds/creatures.py. Turning about x by a positive angle moves what hangs down backwards. */
final class CreaturePose {
	private CreaturePose() {}

	enum Kind {BIPED, FLOATING, FOUR_LEGS, MANY_LEGS}

	/** A value that moves smoothly through time, value, time, value... */
	static float key(float t, float... keys) {
		if (t <= keys[0]) return keys[1];
		for (int i = 2; i < keys.length; i += 2) {
			if (t > keys[i]) continue;
			float f = (t - keys[i - 2]) / (keys[i] - keys[i - 2]);
			return Mth.lerp(f * f * (3 - 2 * f), keys[i - 1], keys[i + 1]);
		}
		return keys[keys.length - 1];
	}

	/** How high it is in the air: it leaps before it strikes the ground. */
	static float leap(Move move, float t, float heavy) {
		return move == Move.SLAM ? key(t, 0.28F, 0, 0.48F, 0.9F + heavy * 0.5F, 0.62F, 0) : 0;
	}

	/** Attacks, on top of how it walks. They land at {@link Move#lands}. */
	private static void fight(Quaternionf[] q, Kind kind, Move move, float t, float age) {
		float shake = Mth.sin(age * 1.9F) * 0.07F * key(t, 0.2F, 0, 0.35F, 1, 0.75F, 1, 1, 0);
		switch (kind) {
			case BIPED, FLOATING -> {
				switch (move) {
					case CHOP -> { // over the head and down
						q[3].rotateX(key(t, 0, 0, 0.34F, -2.75F, 0.43F, -2.85F, 0.53F, -0.55F, 0.72F, -0.35F, 1, 0));
						q[4].rotateX(key(t, 0, 0, 0.34F, -0.9F, 0.43F, -0.9F, 0.53F, 0.1F, 1, 0));
						q[5].rotateX(key(t, 0, 0, 0.4F, -0.5F, 0.53F, 0.6F, 1, 0));
						q[1].rotateX(key(t, 0, 0, 0.4F, -0.3F, 0.53F, 0.6F, 0.75F, 0.5F, 1, 0)).rotateY(key(t, 0, 0, 0.4F, 0.3F, 0.53F, -0.35F, 1, 0));
						q[2].rotateX(key(t, 0, 0, 0.4F, 0.2F, 0.53F, -0.4F, 1, 0));
					}
					case SWEEP -> { // from one side to the other
						q[3].rotateX(key(t, 0, 0, 0.34F, -1.35F, 0.7F, -1.35F, 1, 0)).rotateZ(key(t, 0, 0, 0.34F, -0.9F, 0.43F, -1, 0.56F, 0.9F, 0.75F, 0.8F, 1, 0));
						q[4].rotateX(key(t, 0, 0, 0.36F, -0.7F, 0.53F, 0.1F, 1, 0));
						q[5].rotateX(key(t, 0, 0, 0.36F, -0.8F, 0.55F, 0.5F, 1, 0));
						q[1].rotateY(key(t, 0, 0, 0.36F, 0.85F, 0.43F, 0.9F, 0.56F, -0.85F, 0.75F, -0.7F, 1, 0)).rotateX(key(t, 0, 0, 0.53F, 0.3F, 1, 0));
						q[2].rotateY(key(t, 0, 0, 0.36F, -0.7F, 0.56F, 0.7F, 1, 0));
					}
					case SLAM -> {
						float arms = key(t, 0, 0, 0.3F, -2.4F, 0.5F, -3, 0.62F, -0.6F, 0.8F, -0.5F, 1, 0);
						q[3].rotateX(arms);
						q[5].rotateX(arms);
						q[1].rotateX(key(t, 0, 0, 0.25F, 0.4F, 0.48F, -0.45F, 0.62F, 0.85F, 0.8F, 0.75F, 1, 0));
						q[2].rotateX(key(t, 0, 0, 0.48F, 0.2F, 0.62F, -0.5F, 1, 0));
					}
					case ROAR -> {
						float open = key(t, 0, 0, 0.3F, 1, 0.75F, 1, 1, 0);
						q[1].rotateX(-0.35F * open);
						q[2].rotateX(-0.55F * open + shake);
						q[3].rotateX(0.35F * open + shake).rotateZ(-0.95F * open);
						q[5].rotateX(0.35F * open - shake).rotateZ(0.95F * open);
						q[4].rotateX(-0.5F * open);
						q[6].rotateX(-0.5F * open);
					}
					default -> {}
				}
				if (kind == Kind.BIPED) { // a step into the blow, knees bent
					float step = move == Move.ROAR ? 0 : key(t, 0.1F, 0, 0.36F, -0.25F, move.lands + 0.03F, 0.55F, 0.8F, 0.45F, 1, 0);
					q[7].rotateX(step * 0.8F);
					q[9].rotateX(-step);
					q[8].rotateX(Math.max(0, step) * 0.3F);
					q[10].rotateX(Math.max(0, step) * 0.9F);
				}
			}
			case FOUR_LEGS -> {
				if (move == Move.ROAR) { // a howl
					float up = key(t, 0, 0, 0.3F, 1, 0.75F, 1, 1, 0);
					q[1].rotateX(-0.75F * up);
					q[2].rotateX(-0.5F * up + shake);
					return;
				}
				float turn = move == Move.SWEEP ? 1 : 0;
				float crouch = key(t, 0, 0, 0.38F, 1, 0.5F, -1, 0.65F, -0.5F, 1, 0);
				q[0].rotateX(crouch * 0.22F);
				q[1].rotateX(key(t, 0, 0, 0.38F, -0.5F, 0.5F, 0.55F, 0.7F, 0.45F, 1, 0)).rotateY(turn * key(t, 0, 0, 0.38F, 0.6F, 0.5F, -0.6F, 1, 0));
				q[2].rotateX(key(t, 0, 0, 0.38F, -0.35F, 0.5F, 0.35F, 1, 0)).rotateZ(turn * key(t, 0.45F, 0, 0.58F, 0.5F, 0.7F, -0.5F, 0.82F, 0.3F, 1, 0)); // it tears at you
				for (int leg = 0; leg < 4; leg++) {
					q[3 + leg * 2].rotateX((leg < 2 ? -0.75F : 0.6F) * Math.max(0, -crouch) + (leg < 2 ? -0.2F : 0.3F) * Math.max(0, crouch));
					q[4 + leg * 2].rotateX(0.5F * Math.max(0, crouch));
				}
			}
			case MANY_LEGS -> {
				float rear = move == Move.ROAR ? key(t, 0, 0, 0.3F, 1, 0.75F, 1, 1, 0) : key(t, 0, 0, move.lands * 0.75F, 1, move.lands, -0.35F, 0.8F, -0.2F, 1, 0);
				float turn = move == Move.SWEEP ? key(t, 0, 0, 0.38F, 0.6F, 0.52F, -0.6F, 1, 0) : 0;
				q[0].rotateX(-0.5F * rear).rotateY(turn);
				q[1].rotateX(-0.3F * rear + shake);
				for (int side = -1; side <= 1; side += 2) // the front legs reach up, then come down
					for (int i = 0; i < 2; i++) {
						int bone = 3 + i * 4 + (side > 0 ? 2 : 0);
						q[bone].rotateZ(side * (rear * (i == 0 ? 0.95F : 0.5F) + shake * 2)).rotateY(-side * Math.max(0, -rear) * 1.2F);
						q[bone + 1].rotateZ(-side * rear * 0.35F);
					}
			}
		}
	}

	/** Dying: the legs give way. */
	private static void collapse(Quaternionf[] q, Kind kind, float death) {
		float f = Math.min(1, death * 1.6F);
		if (kind == Kind.MANY_LEGS) {
			for (int i = 3; i + 1 < q.length; i += 2) {
				int side = (i - 3) / 2 % 2 == 0 ? -1 : 1;
				q[i].rotateZ(side * 0.7F * f);
				q[i + 1].rotateZ(-side * 1.5F * f);
			}
			return;
		}
		q[1].rotateX(0.35F * f);
		q[2].rotateX(0.5F * f);
		if (kind == Kind.BIPED) for (int i = 7; i <= 9; i += 2) {
			q[i].rotateX(-0.5F * f);
			q[i + 1].rotateX(1.3F * f);
		}
	}

	/** @param walk how far it has walked; @param go 0 standing to 1 running; @param swing 0 to 1 through an attack; @param heavy 0 for a nimble one, 1 for a giant; @param time 0 to 1 through its move; @param flinch 1 when just hurt; @param death 0 to 1 */
	static Quaternionf[] pose(Kind kind, int bones, float walk, float go, float age, float swing, float headYaw, float headPitch, float heavy, Move move, float time, float flinch, float death) {
		Quaternionf[] q = new Quaternionf[bones];
		for (int i = 0; i < bones; i++) q[i] = new Quaternionf();
		if (bones == 0) return q;
		float breath = Mth.sin(age * 0.07F), blow = swing <= 0 ? 0 : swing < 0.4F ? -Mth.sin(swing / 0.4F * Mth.HALF_PI) : Mth.cos((swing - 0.4F) / 0.6F * Mth.HALF_PI) * 1.2F - Math.max(0, 1 - (swing - 0.4F) / 0.15F) * 2.2F;
		switch (kind) {
			case BIPED, FLOATING -> {
				boolean floats = kind == Kind.FLOATING;
				float p = walk * 0.62F, stride = Mth.cos(p) * 0.62F * go;
				q[0].rotateY(stride * 0.16F).rotateZ(Mth.sin(p) * 0.04F * go * (1 + heavy));
				q[1].rotateX(0.04F + breath * 0.025F + 0.12F * go + (blow > 0 ? blow * 0.3F : blow * 0.18F)).rotateY(-stride * 0.2F + blow * 0.35F);
				q[2].rotateY(headYaw).rotateX(headPitch - 0.08F * go + breath * 0.02F);
				q[3].rotateX(stride * 0.65F - 0.05F + (blow < 0 ? blow * 2.5F : -blow * 1.1F)).rotateZ(-0.08F - breath * 0.03F);
				q[4].rotateX(-0.22F - 0.2F * go + (blow < 0 ? blow * 0.7F : 0));
				q[5].rotateX(-stride * 0.65F - 0.05F - Math.max(0, blow) * 0.4F).rotateZ(0.08F + breath * 0.03F);
				q[6].rotateX(-0.28F - 0.2F * go);
				if (floats) { // its robe drags behind and flutters
					for (int i = 7; i <= 10; i++) q[i].rotateX(0.5F * go + Mth.sin(age * 0.11F + i * 1.7F) * 0.09F).rotateZ(Mth.cos(age * 0.08F + i) * 0.05F);
					q[3].rotateX(-0.25F);
					q[5].rotateX(-0.5F);
				} else {
					q[7].rotateX(-stride);
					q[9].rotateX(stride);
					q[8].rotateX(Math.max(0, -Mth.sin(p + 0.4F)) * 0.85F * go + 0.03F);
					q[10].rotateX(Math.max(0, Mth.sin(p + 0.4F)) * 0.85F * go + 0.03F);
				}
				q[11].rotateX(0.05F + 0.45F * go + Mth.sin(age * 0.13F) * 0.05F);
			}
			case FOUR_LEGS -> {
				float p = walk * 0.75F;
				for (int leg = 0; leg < 4; leg++) {
					float at = p + (leg == 0 || leg == 3 ? 0 : Mth.PI);
					q[3 + leg * 2].rotateX(Mth.cos(at) * 0.6F * go);
					q[4 + leg * 2].rotateX(Math.max(0, Mth.sin(at)) * 0.75F * go);
				}
				q[0].rotateX(Mth.sin(p * 2) * 0.03F * go);
				q[1].rotateX(Mth.sin(p * 2 + 0.8F) * 0.06F * go + breath * 0.03F + 0.1F * go + blow * 0.55F).rotateY(headYaw * 0.4F);
				q[2].rotateY(headYaw * 0.6F).rotateX(headPitch * 0.8F - blow * 0.35F);
				q[11].rotateY(Mth.sin(age * 0.12F) * 0.25F).rotateX(-0.2F * go);
			}
			case MANY_LEGS -> {
				int pairs = (bones - 3) / 4;
				float p = walk * 1.1F;
				for (int i = 0; i < pairs; i++)
					for (int side = -1; side <= 1; side += 2) {
						int bone = 3 + i * 4 + (side > 0 ? 2 : 0);
						float at = p + ((i + (side > 0 ? 1 : 0)) % 2 == 0 ? 0 : Mth.PI) + i * 0.25F;
						float lift = Math.max(0, Mth.sin(at)) * 0.38F * go + (i == 0 ? Math.max(0, -blow) * 0.8F : 0);
						q[bone].rotateY(Mth.cos(at) * 0.34F * go * -side).rotateZ(side * lift);
						q[bone + 1].rotateZ(-side * lift * 0.7F + side * breath * 0.02F);
					}
				q[0].rotateX(Math.min(0, blow) * 0.3F + Math.max(0, blow) * 0.2F).rotateZ(Mth.sin(p) * 0.03F * go);
				q[1].rotateY(headYaw * 0.5F).rotateX(headPitch * 0.4F + breath * 0.04F);
				q[2].rotateX(breath * 0.06F).rotateY(Mth.sin(p) * 0.08F * go);
			}
		}
		if (move != Move.NONE) fight(q, kind, move, time, age);
		if (flinch > 0) {
			q[1].rotateX(-0.3F * flinch).rotateZ(0.18F * flinch);
			q[2].rotateX(-0.25F * flinch);
		}
		if (death > 0) collapse(q, kind, death);
		return q;
	}
}
