package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;

/** Draws pocket items holstered on each thigh and the JollyPhone in the hand when it is out. */
public class JollyPlayerLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	public static JollyEntityModel phoneBody, phoneGlow;
	public static JollyModel PHONE;
	private static final int FULL_BRIGHT = 15728880;

	public JollyPlayerLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
		JollyAvatarData data = state.getData(JollyAvatarData.KEY);
		if (data == null || state.isInvisible) return;
		PlayerModel model = getParentModel();
		pocket(pose, collector, light, state, model.leftLeg, data.left, 1);
		pocket(pose, collector, light, state, model.rightLeg, data.right, -1);
		if (data.phoneOut && phoneBody != null) {
			pose.pushPose();
			model.translateToHand(state, HumanoidArm.RIGHT, pose);
			// model space is y-down here; the phone model is y-up and faces +Z
			pose.translate(-1F / 16F, 9F / 16F, -2.5F / 16F);
			pose.rotate(Axis.XP.rotationDegrees(-110F));
			pose.rotate(Axis.ZP.rotationDegrees(180F));
			pose.rotate(Axis.YP.rotationDegrees(180F));
			collector.submitModel(phoneBody, JollyEntityModel.Anim.NONE, pose, PHONE.texture, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
			collector.submitModel(phoneGlow, JollyEntityModel.Anim.NONE, pose, PHONE.texture, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, state.outlineColor);
			pose.popPose();
		}
	}

	private static void pocket(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, ModelPart leg, ItemStackRenderState item, int side) {
		if (item.isEmpty()) return;
		pose.pushPose();
		leg.translateAndRotate(pose);
		// outside of the thigh, a little below the hip
		pose.translate(side * 2.3F / 16F, 3.2F / 16F, 0F);
		pose.rotate(Axis.YP.rotationDegrees(side * 45F)); // angled so it reads from the front and the side
		pose.rotate(Axis.ZP.rotationDegrees(180F));
		pose.scale(0.6F, 0.6F, 0.6F);
		item.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
		pose.popPose();
	}
}
