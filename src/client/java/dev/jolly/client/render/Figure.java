package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jolly.feature.Clip;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Somebody who is moved by an animation (see Clip and Scenes) instead of by the game.
 *
 * @param who   their name in it
 * @param time  how far it is, in seconds
 * @param turn  how their whole body is turned in the world, the front at -z
 * @param blend how much of it is the animation, 0 to 1; the rest is how they stood before
 */
public record Figure(Clip clip, String who, float time, Quaternionf turn, float blend) {
	public static final RenderStateDataKey<Figure> KEY = RenderStateDataKey.create(() -> "jollymod:figure");

	/** Turns the whole body, before the game does with a body rotation of 180. */
	public static void turn(EntityRenderState state, PoseStack pose) {
		Figure f = state.getData(KEY);
		if (f != null) pose.rotate(f.turn);
	}

	/** Moves every part of a model; the animation is in pixels from the feet with y up, the model has y down and x the other way. */
	public void apply(HumanoidModel<?> m) {
		part(m.head, "head");
		part(m.body, "body");
		part(m.rightArm, "right_arm");
		part(m.leftArm, "left_arm");
		part(m.rightLeg, "right_leg");
		part(m.leftLeg, "left_leg");
	}

	private void part(ModelPart p, String name) {
		Clip.Key k = clip.at(who + "." + name, time);
		Quaternionf q = new Quaternionf(-k.turn().x, -k.turn().y, k.turn().z, k.turn().w);
		if (blend < 1) q = new Quaternionf().rotationZYX(p.zRot, p.yRot, p.xRot).slerp(q, blend);
		Vector3f e = q.getEulerAnglesZYX(new Vector3f());
		p.setPos(Mth.lerp(blend, p.x, -k.at().x), Mth.lerp(blend, p.y, 24 - k.at().y), Mth.lerp(blend, p.z, k.at().z));
		p.setRotation(e.x, e.y, e.z);
	}

	/** How much of the way into a car they are, 0 to 1. */
	public float sits() {
		return clip.at(who + ".root", time).amount();
	}
}
