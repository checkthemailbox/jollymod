package dev.jolly.client.render;

import dev.jolly.JollyMod;
import dev.jolly.entity.Car;
import dev.jolly.entity.Motorist;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** A villager at the wheel: a villager's head and nose, arms that hold the steering wheel, and an outfit or a police uniform with a cap. */
public class MotoristRenderer extends HumanoidMobRenderer<Motorist, MotoristRenderer.State, MotoristRenderer.Model> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(JollyMod.id("motorist"), "main");
	private static final Identifier[] TEXTURES = new Identifier[Motorist.RAGER + 1];

	static {
		for (int i = 0; i < TEXTURES.length; i++) TEXTURES[i] = JollyMod.id("textures/entity/motorist_" + i + ".png");
	}

	public static class State extends HumanoidRenderState {
		int look;
		Vector3f left, right;
	}

	public static class Model extends HumanoidModel<State> {
		Model(ModelPart root) {
			super(root);
		}

		public static LayerDefinition create() {
			MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0);
			var root = mesh.getRoot();
			var head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -10, -4, 8, 10, 8).texOffs(24, 0).addBox(-1, -3, -6, 2, 4, 2), PartPose.ZERO);
			head.addOrReplaceChild("hat", CubeListBuilder.create().texOffs(64, 0).addBox(-4.5F, -11, -4.5F, 9, 4, 9).texOffs(64, 14).addBox(-4.5F, -7.6F, -7.5F, 9, 1, 3), PartPose.ZERO);
			root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(16, 20).addBox(-4, 0, -3, 8, 12, 6), PartPose.ZERO);
			for (int side = -1; side <= 1; side += 2) {
				boolean left = side > 0;
				root.addOrReplaceChild(left ? "left_arm" : "right_arm", CubeListBuilder.create().texOffs(44, 22).mirror(left).addBox(left ? -1 : -3, -2, -2, 4, 12, 4), PartPose.offset(5 * side, 2, 0));
				root.addOrReplaceChild(left ? "left_leg" : "right_leg", CubeListBuilder.create().texOffs(0, 22).mirror(left).addBox(-2, 0, -2, 4, 12, 4), PartPose.offset(1.9F * side, 12, 0));
			}
			return LayerDefinition.create(mesh, 128, 64);
		}

		@Override
		public void setupAnim(State state) {
			super.setupAnim(state);
			hat.visible = state.look == Motorist.COP;
			head.yScale = !state.isPassenger ? 1 : state.look == Motorist.COP ? 0.72F : 0.8F; // a villager's tall head has to fit under the roof
			if (state.left != null) DriverArms.reach(leftArm, state.left, -1, false);
			if (state.right != null) DriverArms.reach(rightArm, state.right, 1, false);
		}
	}

	public MotoristRenderer(EntityRendererProvider.Context ctx) {
		super(ctx, new Model(ctx.bakeLayer(LAYER)), 0.5F);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Motorist m, State state, float partialTicks) {
		super.extractRenderState(m, state, partialTicks);
		state.look = m.look();
		boolean drives = m.getVehicle() instanceof Car car && car.getFirstPassenger() == m;
		state.left = state.right = null;
		if (drives) {
			Car car = (Car) m.getVehicle();
			float steer = Mth.lerp(partialTicks, car.steerO, car.steer);
			state.left = DriverArms.hand(car.kind(), steer, -1);
			state.right = DriverArms.hand(car.kind(), steer, 1);
		}
	}

	@Override
	protected void scale(State state, com.mojang.blaze3d.vertex.PoseStack pose) {
		pose.scale(0.9375F, 0.9375F, 0.9375F);
	}

	@Override
	public Identifier getTextureLocation(State state) {
		return TEXTURES[Mth.clamp(state.look, 0, TEXTURES.length - 1)];
	}
}
