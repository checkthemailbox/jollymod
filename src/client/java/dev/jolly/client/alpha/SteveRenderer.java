package dev.jolly.client.alpha;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jolly.JollyMod;
import dev.jolly.client.render.Figure;
import dev.jolly.entity.Steve;
import dev.jolly.feature.Clip;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

/** Steve as he was in Alpha. He walks like everybody else; all else he does comes from blender/build_steve.py. */
public class SteveRenderer extends HumanoidMobRenderer<Steve, SteveRenderer.State, SteveRenderer.Model> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(JollyMod.id("steve"), "main");
	/** How many ticks he takes to get from one thing he does into the next. */
	private static final float BLEND = 7;

	public static class State extends HumanoidRenderState {
		boolean watcher, jolly;
		/** What he did and what he does, or null when he walks; and how far he is from one to the other. */
		@Nullable Figure before, now;
		float blend;

		/** Has a scene move him and turn him. */
		void show(Figure f, boolean hurt) {
			before = null;
			now = f;
			blend = 1;
			hasRedOverlay = hurt;
			setData(Figure.KEY, f);
		}
	}

	public static class Model extends HumanoidModel<State> {
		Model(ModelPart root) {
			super(root);
		}

		public static LayerDefinition create() {
			return LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE, 0), 64, 64);
		}

		@Override
		public void setupAnim(State state) {
			super.setupAnim(state);
			float left = head.yRot, up = head.xRot;
			hat.visible = false;
			if (state.before != null && state.blend < 1) pose(state.before, state.now == null ? 1 - state.blend : 1, left, up);
			if (state.now != null) pose(state.now, state.blend, left, up);
		}

		private void pose(Figure f, float blend, float left, float up) {
			new Figure(f.clip(), f.who(), f.time(), f.turn(), blend).apply(this);
			head.yRot += left * blend;
			head.xRot += up * blend;
		}
	}

	private static final class Eyes extends EyesLayer<State, Model> {
		private static final RenderType WHITE = RenderTypes.eyes(JollyMod.id("textures/entity/watcher_eyes.png"));

		private Eyes(SteveRenderer parent) {
			super(parent);
		}

		@Override
		public RenderType renderType() {
			return WHITE;
		}

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector collector, int light, State state, float yRot, float xRot) {
			if (state.watcher) super.submit(pose, collector, light, state, yRot, xRot);
		}
	}

	/** The Christmas hat: its tip hangs back and swings. */
	private static final class Hat extends net.minecraft.client.renderer.entity.layers.RenderLayer<State, Model> {
		private final dev.jolly.client.render.Puppet hat;

		private Hat(SteveRenderer parent, dev.jolly.client.render.Puppet hat) {
			super(parent);
			this.hat = hat;
		}

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector collector, int light, State state, float yRot, float xRot) {
			if (!state.jolly) return;
			pose.pushPose();
			getParentModel().head.translateAndRotate(pose);
			pose.scale(-1, -1, 1);
			float t = state.ageInTicks;
			collector.submitModel(hat, bone -> bone.equals("head") ? new Clip.Key(new org.joml.Vector3f(), new Quaternionf(), 1)
				: new Clip.Key(new org.joml.Vector3f(0, 10.6F, 0), new Quaternionf().rotationZYX(0.5F + Mth.sin(t * 0.25F) * 0.12F, 0, Mth.sin(t * 0.17F) * 0.1F), 1),
				pose, dev.jolly.client.Visit.HAT.model().texture, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, state.outlineColor);
			pose.popPose();
		}
	}

	public SteveRenderer(EntityRendererProvider.Context ctx) {
		super(ctx, new Model(ctx.bakeLayer(LAYER)), 0.5F);
		addLayer(new Eyes(this));
		addLayer(new Hat(this, new dev.jolly.client.render.Puppet(ctx.bakeLayer(dev.jolly.client.Visit.HAT.layer()), dev.jolly.client.Visit.HAT.model())));
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Steve s, State state, float partialTicks) {
		super.extractRenderState(s, state, partialTicks);
		state.watcher = s.watcher();
		state.jolly = s.isJolly();
		Quaternionf turn = new Quaternionf().rotationY((180 - state.bodyRot) * Mth.DEG_TO_RAD);
		float t = (s.tickCount - s.since + partialTicks) / 20;
		state.now = figure(s.act(), t, turn);
		state.before = figure(s.before, s.before.ticks() / 20F + t, turn);
		state.blend = Mth.smoothstep(Math.min(t * 20 / BLEND, 1));
		state.setData(Figure.KEY, new Figure(Clip.of(Steve.Act.IDLE.clip), "steve", 0, turn, 1)); // only turns him
		state.bodyRot = 180;
	}

	private static @Nullable Figure figure(Steve.Act act, float t, Quaternionf turn) {
		if (act == Steve.Act.WALK || act == Steve.Act.FIGHT) return null; // the fight has its own (Glimpse.cast)
		Clip clip = Clip.of(act.clip);
		return new Figure(clip, "steve", act == Steve.Act.IDLE || act == Steve.Act.SHOW || act == Steve.Act.DANCE ? t % clip.seconds : t, turn, 1);
	}

	@Override
	protected void scale(State state, PoseStack pose) {
		pose.scale(0.9375F, 0.9375F, 0.9375F);
	}

	@Override
	public Identifier getTextureLocation(State state) {
		return AlphaLook.steve();
	}
}
