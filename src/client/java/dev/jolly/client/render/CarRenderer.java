package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.jolly.entity.Car;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;

/**
 * Draws a car from its Blender model (see CarMesh): the wheels spin with the speed and, in front, turn with the steering,
 * and so does the steering wheel. The body leans out of a slide, the gear lever moves through its H pattern, parts that
 * broke off in a crash are gone, and a flying part (a client-only copy of the car, see CarDebris) draws only itself, tumbling.
 */
public class CarRenderer extends EntityRenderer<Car, CarRenderer.State> {
	/** Closer than this (blocks, squared) a car is drawn with its whole interior. */
	private static final double NEAR = 8 * 8;

	/**
	 * How to pose and show it: wheel spin (radians), front wheel angle (degrees), the gear (for the lever), the parts that
	 * broke off or hang loose (see Car.lost) and, for a flying part, the only part to draw (-1: the whole car).
	 */
	public record Wheels(float spin, float steer, int gear, int lost, int only) {
		public static final Wheels STILL = new Wheels(0, 0, Car.NEUTRAL, 0, -1);
	}

	/** Draws a car at the current pose: y up from the ground, the front towards +Z (the way the entity faces at yaw 0). */
	static void submit(CarMesh mesh, PoseStack pose, SubmitNodeCollector collector, Wheels wheels, int light, boolean inWorld) {
		pose.pushPose();
		pose.rotate(Axis.YP.rotationDegrees(180)); // the Blender model's front is -z
		if (wheels.only() >= 0) { // a flying part: it tumbles about its own middle, where the entity is
			float[] c = mesh.centres[wheels.only()];
			pose.translate(-c[0], -c[1], -c[2]);
		}
		mesh.submit(pose, collector, wheels, light, inWorld);
		pose.popPose();
	}

	public static class State extends EntityRenderState {
		Car.Kind kind = Car.Kind.values()[0];
		float yaw, spin, steer, roll, hurt, tumbleX, tumbleY, flip, nose, raised, time;
		int police;
		int hurtDir, gear, lost, only = -1;
		/** You, when you drive it and look out of your own eyes: then your arms are drawn on the steering wheel. */
		net.minecraft.client.player.LocalPlayer driver;
	}

	public CarRenderer(EntityRendererProvider.Context ctx) {
		super(ctx);
		this.shadowRadius = 1.3F;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Car car, State state, float partialTicks) {
		super.extractRenderState(car, state, partialTicks);
		state.kind = car.kind();
		state.yaw = car.getYRot(partialTicks);
		state.spin = Mth.lerp(partialTicks, car.wheelSpinO, car.wheelSpin);
		state.steer = Mth.lerp(partialTicks, car.steerO, car.steer);
		state.roll = Mth.lerp(partialTicks, car.rollO, car.roll);
		state.hurt = car.getHurtTime() - partialTicks;
		state.flip = Mth.lerp(partialTicks, car.flipO, car.flip);
		state.nose = Mth.lerp(partialTicks, car.noseO, car.nose);
		state.raised = Mth.lerp(partialTicks, car.rideO, car.ride) + Car.lift(state.flip, state.nose);
		state.police = car.police();
		state.time = car.tickCount + partialTicks;
		state.hurtDir = car.getHurtDir();
		state.gear = car.gear();
		state.lost = car.lost();
		state.only = car.debrisPart;
		state.driver = car.getControllingPassenger() instanceof net.minecraft.client.player.LocalPlayer p && DriverArms.firstPerson(p) ? p : null;
		if (car.debrisPart >= 0) {
			float[] t = dev.jolly.client.CarDebris.tumble(car, partialTicks);
			state.tumbleX = t[0];
			state.tumbleY = t[1];
		}
	}

	@Override
	protected boolean affectedByCulling(Car car) {
		return true;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		pose.pushPose();
		pose.rotate(Axis.YP.rotationDegrees(-state.yaw));
		if (state.only < 0) CarTilt.lean(pose, state.flip, state.nose, state.raised);
		if (state.hurt > 0) pose.rotate(Axis.ZP.rotationDegrees(Mth.sin(state.hurt) * state.hurt * 0.4F * state.hurtDir)); // wobbles when hit, like a boat
		pose.rotate(Axis.ZP.rotationDegrees(-state.roll));
		if (state.only >= 0) {
			pose.translate(0, Car.isWheel(state.only) ? 0.16F : 0.08F, 0); // it lies on the ground, not in it
			pose.rotate(Axis.YP.rotationDegrees(state.tumbleY));
			pose.rotate((dev.jolly.client.CarDebris.onSide(state.only) ? Axis.ZP : Axis.XP).rotationDegrees(state.tumbleX));
		}
		submit(CarMesh.of(state.kind, state.distanceToCameraSq > NEAR), pose, collector, new Wheels(state.spin, state.steer, state.gear, state.lost, state.only), state.lightCoords, true);
		if (state.police > 0) PoliceLights.submit(CarMesh.of(state.kind, true), state.police > 1, state.time, pose, collector, state.lightCoords);
		if (state.driver != null) DriverArms.submit(state.driver, state.kind, state.steer, pose, collector, state.lightCoords);
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
