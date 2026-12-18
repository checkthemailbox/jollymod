package dev.jolly.client.render;

import dev.jolly.JollyMod;
import dev.jolly.entity.Duck;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;

public class DuckRenderer extends MobRenderer<Duck, DuckRenderer.State, JollyMobModel<DuckRenderer.State>> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(JollyMod.id("duck"), "main");
	public static JollyModel MODEL;

	public static class State extends LivingEntityRenderState {
		boolean hasCard;
	}

	public DuckRenderer(EntityRendererProvider.Context ctx) {
		super(ctx, new JollyMobModel<>(ctx.bakeLayer(LAYER), MODEL, 0.8F) {
			private final ModelPart gpu = MODEL.find(root(), "gpu");
			private final ModelPart[] fans = {MODEL.find(root(), "gpu_fan0"), MODEL.find(root(), "gpu_fan1"), MODEL.find(root(), "gpu_fan2")};

			@Override
			public void setupAnim(State state) {
				super.setupAnim(state);
				gpu.visible = state.hasCard;
				for (int i = 0; i < fans.length; i++) fans[i].yRot = state.ageInTicks * 0.9F + i; // the fans spin
			}
		}, 0.3F);
	}

	@Override
	protected void scale(State state, com.mojang.blaze3d.vertex.PoseStack pose) {
		if (state.isBaby) pose.scale(0.5F, 0.5F, 0.5F);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Duck duck, State state, float partialTicks) {
		super.extractRenderState(duck, state, partialTicks);
		state.hasCard = duck.hasCard();
	}

	@Override
	public Identifier getTextureLocation(State state) {
		return MODEL.texture;
	}
}
