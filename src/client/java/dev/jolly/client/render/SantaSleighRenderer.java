package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.jolly.JollyMod;
import dev.jolly.entity.SantaSleigh;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;

public class SantaSleighRenderer extends EntityRenderer<SantaSleigh, SantaSleighRenderer.State> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(JollyMod.id("santa_sleigh"), "main");
	public static JollyModel MODEL;
	private static final int FULL_BRIGHT = 15728880;

	public static class State extends EntityRenderState {
		public float yaw;
	}

	private final JollyEntityModel body, glow;

	public SantaSleighRenderer(EntityRendererProvider.Context ctx) {
		super(ctx);
		this.body = new JollyEntityModel(ctx.bakeLayer(LAYER), MODEL, false);
		this.glow = new JollyEntityModel(ctx.bakeLayer(LAYER), MODEL, true);
		this.shadowRadius = 0F;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(SantaSleigh entity, State state, float partialTicks) {
		super.extractRenderState(entity, state, partialTicks);
		state.yaw = entity.getYRot(partialTicks);
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		pose.pushPose();
		pose.rotate(Axis.YP.rotationDegrees(180F - state.yaw));
		pose.scale(2.2F, 2.2F, 2.2F); // the Blender model is in pixels; scale it up so it reads from the ground
		JollyEntityModel.Anim anim = new JollyEntityModel.Anim("fly", state.ageInTicks);
		// lit by its own lanterns: never darker than block light 12, so the sleigh reads against the night sky
		int light = Math.max(state.lightCoords & 0xFFFF, 12 << 4) | (state.lightCoords & 0xFFFF0000);
		collector.submitModel(body, anim, pose, MODEL.texture, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
		collector.submitModel(glow, anim, pose, MODEL.texture, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, state.outlineColor);
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
