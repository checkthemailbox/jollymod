package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.jolly.entity.ThrownShield;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;

/** The shield's own model with its banner, lying flat in the air and spinning. */
public class ThrownShieldRenderer extends EntityRenderer<ThrownShield, ThrownShieldRenderer.State> {
	public static class State extends EntityRenderState {
		final ItemStackRenderState item = new ItemStackRenderState();
	}

	private final ItemModelResolver items;

	public ThrownShieldRenderer(EntityRendererProvider.Context ctx) {
		super(ctx);
		items = ctx.getItemModelResolver();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(ThrownShield shield, State state, float partialTicks) {
		super.extractRenderState(shield, state, partialTicks);
		items.updateForNonLiving(state.item, shield.getItem(), ItemDisplayContext.NONE, shield);
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		pose.pushPose();
		pose.translate(0, 0.2, 0);
		pose.rotateDegrees(Axis.XP, 12); // tilted a little, so that it is no thin line from behind
		pose.rotateDegrees(Axis.YP, state.ageInTicks * 55);
		pose.rotateDegrees(Axis.XP, -90);
		pose.translate(0.5, 0.5, 0.5); // the item is drawn around the corner of its block
		state.item.submit(pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
