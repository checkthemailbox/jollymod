package dev.jolly.client.render;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;

/**
 * A Blender-made mob model (JollyModel, baked with createLayer(true)) with vanilla-style walking:
 * bones named head, leg_l/leg_r and arm_l/arm_r turn and swing like a villager's.
 */
public class JollyMobModel<S extends LivingEntityRenderState> extends EntityModel<S> {
	private final ModelPart head, legL, legR, armL, armR;
	private final float stride;

	/** stride: how far the legs swing (1 for people, less for short-legged animals). */
	public JollyMobModel(ModelPart root, JollyModel source, float stride) {
		super(root);
		this.head = source.find(root, "head");
		this.legL = source.find(root, "leg_l");
		this.legR = source.find(root, "leg_r");
		this.armL = source.find(root, "arm_l");
		this.armR = source.find(root, "arm_r");
		this.stride = stride;
	}

	@Override
	public void setupAnim(S state) {
		super.setupAnim(state);
		// the model hangs under a part turned 180 degrees about Z, which flips the sign of yaw and pitch
		if (head != null) {
			head.yRot = -state.yRot * Mth.DEG_TO_RAD;
			head.xRot = -state.xRot * Mth.DEG_TO_RAD;
		}
		float swing = Mth.cos(state.walkAnimationPos * 0.6662F) * 1.4F * stride * state.walkAnimationSpeed;
		if (legL != null) legL.xRot = swing;
		if (legR != null) legR.xRot = -swing;
		if (armL != null) armL.xRot = -swing * 0.7F;
		if (armR != null) armR.xRot = swing * 0.7F;
	}
}
