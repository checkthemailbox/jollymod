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
	 * broke off or hang loose (see Car.lost), for a flying part, the only part to draw (-1: the whole car), and how far the left
	 * and the right front door are open (radians).
	 */
	public record Wheels(float spin, float steer, int gear, int lost, int only, float left, float right) {
		public static final Wheels STILL = new Wheels(0, 0, Car.NEUTRAL, 0, -1, 0, 0);
	}

	/** Jensen's car (see Scenes), at a pose with its front at -z. */
	public static void submitRide(PoseStack pose, SubmitNodeCollector collector, float spin, float door, int light) {
		CarMesh.named("car_rtx").submit(pose, collector, new Wheels(spin, 0, 1, 0, -1, 0, door), light, true);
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
		float yaw, spin, steer, door, hurt, tumbleX, tumbleY, flip, nose, raised, time;
		int police;
		dev.jolly.entity.Tune tune = dev.jolly.entity.Tune.of(0);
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
		state.hurt = car.getHurtTime() - partialTicks;
		state.flip = Mth.lerp(partialTicks, car.flipO, car.flip);
		state.nose = Mth.lerp(partialTicks, car.noseO, car.nose);
		state.raised = Mth.lerp(partialTicks, car.rideO, car.ride) + Car.lift(state.flip, state.nose);
		state.police = car.police();
		state.time = car.tickCount + partialTicks;
		state.hurtDir = car.getHurtDir();
		state.gear = car.gear();
		state.lost = car.lost();
		state.tune = car.tune();
		state.only = car.debrisPart;
		state.door = dev.jolly.client.Scenes.door(car, partialTicks);
		state.driver = car.getControllingPassenger() instanceof net.minecraft.client.player.LocalPlayer p && DriverArms.firstPerson(p) ? p : null;
		if (car.level().getEntity(car.towedBy()) instanceof Car tow) { // the rope from its nose to the back of the mechanic's car
			var rope = new EntityRenderState.LeashState();
			rope.offset = new net.minecraft.world.phys.Vec3(0, 0.4, 2.2).yRot(-state.yaw * Mth.DEG_TO_RAD);
			rope.start = car.getPosition(partialTicks).add(rope.offset);
			rope.end = tow.getPosition(partialTicks).add(new net.minecraft.world.phys.Vec3(0, 0.6, -2.7).yRot(-tow.getYRot(partialTicks) * Mth.DEG_TO_RAD));
			rope.slack = false;
			state.leashStates = java.util.List.of(rope);
		}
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
		if (state.only >= 0) {
			pose.translate(0, Car.isWheel(state.only) ? 0.16F : 0.08F, 0); // it lies on the ground, not in it
			pose.rotate(Axis.YP.rotationDegrees(state.tumbleY));
			pose.rotate((dev.jolly.client.CarDebris.onSide(state.only) ? Axis.ZP : Axis.XP).rotationDegrees(state.tumbleX));
		}
		submit(CarMesh.of(state.kind, state.distanceToCameraSq > NEAR, state.tune.paint()), pose, collector, new Wheels(state.spin, state.steer, state.gear, state.lost, state.only, state.door, 0), state.lightCoords, true);
		if (state.tune.neon() > 0 && state.only < 0) Neon.submit(CarMesh.of(state.kind, true), dev.jolly.entity.Tune.COLOURS[state.tune.neon() - 1], pose, collector);
		if (state.police > 0) PoliceLights.submit(CarMesh.of(state.kind, true), state.police > 1, state.time, pose, collector, state.lightCoords);
		if (state.driver != null) DriverArms.submit(state.driver, state.kind, state.steer, pose, collector, state.lightCoords);
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
