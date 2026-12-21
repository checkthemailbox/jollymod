package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.jolly.entity.Car;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

/** How a car leans, for whoever sits in it and for the view out of it. */
public record CarTilt(float yaw, float flip, float nose) {
	private static final RenderStateDataKey<CarTilt> KEY = RenderStateDataKey.create(() -> "jollymod:car_tilt");
	/** How high a sitting rider's eyes are above where the rider is. */
	private static final float EYES = 1.62F;

	/** Of the car somebody sits in, or null. */
	public static @Nullable CarTilt of(Entity rider, float partialTicks) {
		return rider.getVehicle() instanceof Car car ? new CarTilt(car.getYRot(partialTicks), Mth.lerp(partialTicks, car.flipO, car.flip), Mth.lerp(partialTicks, car.noseO, car.nose)) : null;
	}

	/** The turn from an upright car to this one, in the world. */
	public Quaternionf turn() {
		float y = -yaw * Mth.DEG_TO_RAD;
		return new Quaternionf().rotateY(y).rotateX(-nose * Mth.DEG_TO_RAD).rotateZ(flip * Mth.DEG_TO_RAD).rotateY(-y);
	}

	public static void remember(Entity rider, EntityRenderState state, float partialTicks) {
		CarTilt tilt = of(rider, partialTicks);
		if (tilt != null || state.getData(KEY) != null) state.setData(KEY, tilt);
	}

	/** Leans a rider with the car, about the eyes (Car puts those in the right place). */
	public static void lean(EntityRenderState state, PoseStack pose) {
		CarTilt tilt = state.getData(KEY);
		if (tilt == null) return;
		pose.translate(0, EYES, 0);
		pose.rotate(tilt.turn());
		pose.translate(0, -EYES, 0);
	}

	/** Leans the car itself: at its pose with the front towards +Z. */
	static void lean(PoseStack pose, float flip, float nose, float raised) {
		pose.translate(0, 0.7F + raised, 0);
		pose.rotate(Axis.XP.rotationDegrees(-nose));
		pose.rotate(Axis.ZP.rotationDegrees(flip));
		pose.translate(0, -0.7F, 0);
	}
}
