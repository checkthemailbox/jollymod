package dev.jolly.client.render;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;

/** Draws the mobs from blender/build_mobs.py, playing their Blender "idle", "walk" and "attack" animations. */
public class ChristmasMobRenderer extends MobRenderer<Mob, ChristmasMobRenderer.State, ChristmasMobRenderer.Model> {
	public static class State extends LivingEntityRenderState {
		float attack;
	}

	public static class Model extends EntityModel<State> {
		private final JollyModel source;
		private final ModelPart head;

		Model(ModelPart root, JollyModel source) {
			super(root);
			this.source = source;
			this.head = source.find(root, "head");
		}

		@Override
		public void setupAnim(State state) {
			super.setupAnim(state);
			source.animate(root(), "idle", state.ageInTicks);
			// one walk cycle per vanilla leg swing (cos(pos * 0.6662)), faded in as the mob starts to move
			float cycle = state.walkAnimationPos * 0.6662F / Mth.TWO_PI;
			source.animate(root(), "walk", cycle * source.animations.get("walk").frames(), Math.min(1, state.walkAnimationSpeed * 2.5F));
			if (state.attack > 0 && source.animations.containsKey("attack")) {
				float edge = Math.min(1, Math.min(state.attack, 1 - state.attack) * 5); // blends in and out of the walk
				source.animate(root(), "attack", state.attack * (source.animations.get("attack").frames() - 1), edge);
			}
			// the model hangs under a part turned 180 degrees about Z, which flips the sign of yaw and pitch
			head.yRot -= state.yRot * Mth.DEG_TO_RAD;
			head.xRot -= state.xRot * Mth.DEG_TO_RAD;
		}
	}

	private final JollyModel source;

	public ChristmasMobRenderer(EntityRendererProvider.Context ctx, ModelLayerLocation layer, JollyModel source, float shadow) {
		super(ctx, new Model(ctx.bakeLayer(layer), source), shadow);
		this.source = source;
		addLayer(new EyesLayer<>(this) { // fairy lights, stars and evil eyes shine in the dark
			@Override
			public RenderType renderType() {
				return RenderTypes.eyes(source.glowTexture);
			}
		});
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
	public void extractRenderState(Mob mob, State state, float partialTicks) {
		super.extractRenderState(mob, state, partialTicks);
		state.attack = mob.getSwingAnimation(partialTicks);
	}

	@Override
	public Identifier getTextureLocation(State state) {
		return source.texture;
	}
}
