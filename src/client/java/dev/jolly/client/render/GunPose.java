package dev.jolly.client.render;

import dev.jolly.feature.Guns;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * How somebody holds, fires and reloads a gun: both arms, on players and on the people of Calora.
 *
 * @param up     how far it is raised, 0 to 1
 * @param reload how far they are with reloading, 0 to 1, or -1
 * @param since  ticks since they last fired
 */
public record GunPose(Guns.Gun gun, float up, float reload, float since) {
	/** When (0 to 1), then x, y and z of the right arm and of the left: down to the magazine, to the belt, back in, and the slide. */
	private static final float[][] MAGAZINE = {
		{0.12F, -1.05F, -0.4F, 0.05F, -1.1F, 0.75F, 0}, {0.3F, -1.0F, -0.4F, 0.2F, -0.1F, 0.35F, -0.1F}, {0.46F, -1.0F, -0.4F, 0.2F, 0.05F, 0.35F, -0.1F},
		{0.62F, -1.1F, -0.4F, 0.05F, -1.12F, 0.75F, 0}, {0.68F, -1.2F, -0.4F, 0, -1.25F, 0.72F, 0}, {0.78F, -1.15F, -0.35F, 0, -1.4F, 0.6F, 0}, {0.88F, -1.12F, -0.35F, 0, -1.0F, 0.8F, 0}};

	private static float smooth(float t) {
		t = Mth.clamp(t, 0, 1);
		return t * t * (3 - 2 * t);
	}

	public void apply(HumanoidModel<?> m) {
		boolean one = gun == Guns.Gun.PISTOL;
		float raised = smooth(up), low = one ? 0 : 1;
		// held across the body, and up at the eyes
		float swing = m.rightArm.xRot * 0.12F;
		float rx = Mth.lerp(low, m.rightArm.xRot, -0.62F + swing), ry = Mth.lerp(low, m.rightArm.yRot, -0.5F), rz = Mth.lerp(low, m.rightArm.zRot, 0);
		float lx = Mth.lerp(low, m.leftArm.xRot, -0.9F + swing), ly = Mth.lerp(low, m.leftArm.yRot, 0.72F), lz = Mth.lerp(low, m.leftArm.zRot, 0);
		float aim = (float) -Math.PI / 2 + m.head.xRot;
		rx = Mth.lerp(raised, rx, aim);
		ry = Mth.lerp(raised, ry, -0.12F + m.head.yRot);
		rz = Mth.lerp(raised, rz, 0);
		lx = Mth.lerp(raised, lx, aim + (one ? 0 : 0.06F));
		ly = Mth.lerp(raised, ly, (one ? 0.62F : 0.55F) + m.head.yRot);
		lz = Mth.lerp(raised, lz, 0);
		if (since < 5) { // the kick
			float k = (1 - since / 5) * (gun == Guns.Gun.SNIPER || gun == Guns.Gun.SHOTGUN ? 0.4F : one ? 0.3F : 0.12F);
			rx -= k;
			lx -= k;
		}
		if (gun == Guns.Gun.SHOTGUN && since > 4 && since < 14) lx += Mth.sin((since - 4) / 10 * Mth.PI) * 0.4F; // the pump
		if (gun == Guns.Gun.SNIPER && since > 6 && since < 22) { // the bolt
			float k = Mth.sin((since - 6) / 16 * Mth.PI);
			rx += k * 0.35F;
			rz += k * 0.35F;
		}
		if (reload >= 0) {
			float w = Math.min(smooth(reload / 0.12F), smooth((1 - reload) / 0.12F));
			float[] a = MAGAZINE[0], b = a;
			for (float[] key : MAGAZINE) {
				b = key;
				if (key[0] > reload) break;
				a = key;
			}
			float t = a == b ? 0 : smooth((reload - a[0]) / (b[0] - a[0])), in = 0;
			if (gun == Guns.Gun.SHOTGUN && reload > 0.12F && reload < 0.88F) { // shell by shell
				in = 0.5F - 0.5F * Mth.cos((reload - 0.12F) / 0.76F * Mth.TWO_PI * 4);
				a = MAGAZINE[0];
				b = MAGAZINE[2];
				t = smooth(in) * 0.8F;
			}
			rx = Mth.lerp(w, rx, Mth.lerp(t, a[1], b[1]));
			ry = Mth.lerp(w, ry, Mth.lerp(t, a[2], b[2]));
			rz = Mth.lerp(w, rz, Mth.lerp(t, a[3], b[3]));
			lx = Mth.lerp(w, lx, Mth.lerp(t, a[4], b[4]));
			ly = Mth.lerp(w, ly, Mth.lerp(t, a[5], b[5]));
			lz = Mth.lerp(w, lz, Mth.lerp(t, a[6], b[6]));
			m.head.xRot = Mth.lerp(w * 0.7F, m.head.xRot, 0.35F); // eyes on the gun
		}
		turn(m.rightArm, rx, ry, rz);
		if (!one || raised > 0 || reload >= 0) turn(m.leftArm, lx, ly, lz);
	}

	private static void turn(ModelPart arm, float x, float y, float z) {
		arm.xRot = x;
		arm.yRot = y;
		arm.zRot = z;
	}
}
