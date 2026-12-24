package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.jolly.JollyMod;
import dev.jolly.JollyRegistry;
import dev.jolly.entity.GrappleHook;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Draws things that are one model from Blender: the huge snowball, the sled, and the grappling hook with its rope. */
public class ThingRenderer extends EntityRenderer<Entity, ThingRenderer.State> {
	/** A model and where it is baked. Its front is north. */
	public record Shape(JollyModel model, ModelLayerLocation layer) {
		/** Loads a model from Blender and takes care of its layer and texture. */
		public static Shape of(String name) {
			JollyModel model = JollyModel.load(name);
			ModelLayerLocation layer = new ModelLayerLocation(JollyMod.id(name), "main");
			ModelLayerRegistry.registerModelLayer(layer, model::createLayer);
			ClientLifecycleEvents.CLIENT_STARTED.register(mc -> model.registerTexture());
			return new Shape(model, layer);
		}

		public JollyEntityModel bake() {
			return new JollyEntityModel(Minecraft.getInstance().getEntityModels().bakeLayer(layer), model, false);
		}
	}

	public static class State extends EntityRenderState {
		float yaw, pitch, roll;
		@Nullable Vec3 rope;
	}

	private final Shape shape;
	private final JollyEntityModel model;

	private ThingRenderer(EntityRendererProvider.Context ctx, Shape shape, float shadow) {
		super(ctx);
		this.shape = shape;
		model = new JollyEntityModel(ctx.bakeLayer(shape.layer), shape.model, false);
		shadowRadius = shadow;
	}

	public static void init() {
		register(JollyRegistry.HUGE_SNOWBALL, 0.5F);
		register(JollyRegistry.SLED, 0.8F);
		register(JollyRegistry.GRAPPLE_HOOK, 0);
	}

	private static void register(EntityType<? extends Entity> type, float shadow) {
		Shape shape = Shape.of(EntityType.getKey(type).getPath());
		EntityRendererRegistry.register(type, ctx -> new ThingRenderer(ctx, shape, shadow));
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Entity e, State s, float partialTicks) {
		super.extractRenderState(e, s, partialTicks);
		s.yaw = 180 - e.getYRot(partialTicks);
		s.pitch = s.roll = 0;
		s.rope = null;
		if (e instanceof VehicleEntity v) {
			float hurt = v.getHurtTime() - partialTicks;
			if (hurt > 0) s.pitch = Mth.sin(hurt) * hurt * Math.max(v.getDamage() - partialTicks, 0) / 10 * v.getHurtDir();
			return;
		}
		if (e.getType() == JollyRegistry.HUGE_SNOWBALL) {
			s.pitch = -s.ageInTicks * 28; // it rolls through the air
			return;
		}
		s.yaw = 180 + e.getYRot(partialTicks); // projectiles count their turn the other way round
		s.pitch = e.getXRot(partialTicks);
		if (e instanceof GrappleHook hook && hook.getOwner() instanceof Player p) s.rope = hand(p, partialTicks).subtract(e.getPosition(partialTicks));
	}

	/** Where the hand with the rope is, as with a fishing rod. */
	private Vec3 hand(Player p, float partialTicks) {
		int side = p.getMainHandItem().is(JollyRegistry.GRAPPLING_HOOK) == (p.getMainArm() == HumanoidArm.RIGHT) ? 1 : -1;
		if (entityRenderDispatcher.options.getCameraType().isFirstPerson() && p == Minecraft.getInstance().player) {
			dev.jolly.client.VrPlayers.Hand hand = dev.jolly.client.VrPlayers.hand();
			if (hand != null) return hand.at();
			float fov = entityRenderDispatcher.options.fov().get();
			return p.getEyePosition(partialTicks).add(entityRenderDispatcher.camera.getNearPlane(fov).getPointOnPlane(side * 0.5F, -0.45F).scale(960.0 / fov));
		}
		float turn = Mth.lerp(partialTicks, p.yBodyRotO, p.yBodyRot) * Mth.DEG_TO_RAD;
		double sin = Mth.sin(turn), cos = Mth.cos(turn);
		return p.getEyePosition(partialTicks).add(-cos * side * 0.35 - sin * 0.6, (p.isCrouching() ? -0.19 : 0) - 0.65, -sin * side * 0.35 + cos * 0.6);
	}

	@Override
	public boolean shouldRender(Entity e, net.minecraft.client.renderer.culling.Frustum culler, double x, double y, double z, float partialTicks) {
		return e instanceof GrappleHook || super.shouldRender(e, culler, x, y, z, partialTicks); // its rope may still be in view
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		pose.pushPose();
		boolean rolls = shape.model.name.equals("huge_snowball");
		if (rolls) pose.translate(0, 0.45, 0);
		pose.rotateDegrees(Axis.YP, s.yaw);
		pose.rotateDegrees(Axis.XP, s.pitch);
		if (rolls) pose.translate(0, -0.45, 0);
		collector.submitModel(model, JollyEntityModel.Anim.NONE, pose, shape.model.texture, s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor);
		pose.popPose();
		if (s.rope != null) rope(s.rope.toVector3f(), pose, collector);
		super.submit(s, pose, collector, camera);
	}

	private static void rope(org.joml.Vector3f to, PoseStack pose, SubmitNodeCollector collector) {
		float width = Minecraft.getInstance().gameRenderer.gameRenderState().windowRenderState.appropriateLineWidth * 2.2F;
		collector.submitCustomGeometry(pose, RenderTypes.lines(), (at, out) -> {
			int parts = 24;
			var along = new org.joml.Vector3f(to).normalize();
			for (int i = 0; i < parts; i++) for (int end = 0; end < 2; end++) {
				float f = (i + end) / (float) parts;
				out.addVertex(at, to.x * f, to.y * f, to.z * f).setColor(i % 2 == 0 ? 0xFFB08A52 : 0xFF8A683A).setNormal(at, along.x, along.y, along.z).setLineWidth(width);
			}
		});
	}
}
