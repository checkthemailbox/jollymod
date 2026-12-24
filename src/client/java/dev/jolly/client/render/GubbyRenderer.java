package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.jolly.JollyMod;
import dev.jolly.entity.Gubby;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

/** The mesh of blender/convert_gubby.py, which looks at +z. */
public class GubbyRenderer extends EntityRenderer<Gubby, GubbyRenderer.State> {
	private static final Identifier TEXTURE = JollyMod.id("textures/entity/gubby.png");
	private static final JollySkinnedMesh MESH = JollySkinnedMesh.load("gubby");
	private static final int BODY = 0, HEAD = 1, LEGS = 2;

	public static class State extends EntityRenderState {
		float yaw, walk, speed, headYaw, headPitch, death, scale;
		boolean hurt, sitting;
	}

	public GubbyRenderer(EntityRendererProvider.Context ctx) {
		super(ctx);
		shadowRadius = 0.4F;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Gubby g, State s, float partialTicks) {
		super.extractRenderState(g, s, partialTicks);
		s.yaw = g.getPreciseBodyRotation(partialTicks);
		s.walk = g.walkAnimation.position(partialTicks);
		s.speed = Math.min(1, g.walkAnimation.speed(partialTicks));
		s.headYaw = Mth.clamp(Mth.wrapDegrees(g.getYHeadRot() - s.yaw), -50, 50) * Mth.DEG_TO_RAD;
		s.headPitch = Mth.clamp(g.getXRot(partialTicks), -30, 30) * Mth.DEG_TO_RAD;
		s.death = g.deathTime > 0 ? Math.min(1, (g.deathTime + partialTicks) / 18) : 0;
		s.hurt = g.hurtTime > 0 || g.deathTime > 0;
		s.sitting = g.isInSittingPose();
		s.scale = g.isBaby() ? 0.5F : 1;
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (!s.isInvisible && MESH.bones() > LEGS + 3) {
			pose.pushPose();
			pose.rotateDegrees(Axis.YP, -s.yaw);
			pose.scale(s.scale, s.scale, s.scale);
			pose.rotateDegrees(Axis.ZP, s.death * 90);
			pose.translate(0, Math.abs(Mth.sin(s.walk * 0.8F)) * 0.06F * s.speed - (s.sitting ? 0.17F : 0), 0);
			Quaternionf[] q = new Quaternionf[MESH.bones()];
			for (int i = 0; i < q.length; i++) q[i] = new Quaternionf();
			q[BODY].rotateX(Mth.sin(s.walk * 0.8F) * 0.05F * s.speed);
			q[HEAD].rotateY(s.headYaw).rotateX(s.headPitch + Mth.sin(s.ageInTicks * 0.08F) * 0.03F);
			for (int leg = 0; leg < 4; leg++) {
				float swing = Mth.sin(s.walk * 0.8F + (leg == 0 || leg == 3 ? 0 : Mth.PI)) * 0.7F * s.speed;
				q[LEGS + leg].rotateX(s.sitting ? leg < 2 ? -1.35F : 1.35F : swing); // tucked away: the front ones forwards, the back ones backwards
			}
			MESH.submit(pose, collector, RenderTypes.entityCutout(TEXTURE), s.lightCoords, OverlayTexture.pack(OverlayTexture.u(0), OverlayTexture.v(s.hurt)), MESH.matrices(q));
			pose.popPose();
		}
		super.submit(s, pose, collector, camera);
	}

	@Override
	protected float getShadowRadius(State s) {
		return shadowRadius * s.scale;
	}
}
