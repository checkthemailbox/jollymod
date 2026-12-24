package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.jolly.JollyMod;
import dev.jolly.JollyRegistry;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.VehicleEntity;

/** Draws things that are one model from Blender: the sled. */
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
		register(JollyRegistry.SLED, 0.8F);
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
		if (e instanceof VehicleEntity v) {
			float hurt = v.getHurtTime() - partialTicks;
			if (hurt > 0) s.pitch = Mth.sin(hurt) * hurt * Math.max(v.getDamage() - partialTicks, 0) / 10 * v.getHurtDir();
		}
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		pose.pushPose();
		pose.rotateDegrees(Axis.YP, s.yaw);
		pose.rotateDegrees(Axis.XP, s.pitch);
		collector.submitModel(model, JollyEntityModel.Anim.NONE, pose, shape.model.texture, s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor);
		pose.popPose();
		super.submit(s, pose, collector, camera);
	}
}
