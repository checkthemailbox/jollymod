package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.jolly.JollyMod;
import dev.jolly.entity.Car;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.special.SpecialModelRenderers;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.function.Consumer;

/** A car item drawn as its own 3D model, in the inventory, in your hand and on the ground. Item JSON: type jollymod:car, car: the car's id. */
public class CarItemRenderer implements SpecialModelRenderer<Void> {
	private final CarMesh mesh;
	private final Vector3f[] bounds;
	/** The cars are real size (4.4 to 5.7 blocks long): each is shrunk to the same length, about a block. */
	private final float scale;

	private CarItemRenderer(CarMesh mesh) {
		this.mesh = mesh;
		this.bounds = mesh.bounds();
		this.scale = 0.95F / (bounds[1].z - bounds[0].z);
	}

	public static void register() {
		SpecialModelRenderers.ID_MAPPER.put(JollyMod.id("car"), Unbaked.MAP_CODEC);
	}

	/** Fits the car in the item's block (0..1), centred. */
	private void place(PoseStack pose) {
		pose.translate(0.5F, 0.3F, 0.5F);
		pose.scale(scale, scale, scale);
	}

	@Override
	public void submit(Void unused, PoseStack pose, SubmitNodeCollector collector, int light, int overlay, boolean foil, int outlineColor) {
		pose.pushPose();
		place(pose);
		CarRenderer.submit(mesh, pose, collector, CarRenderer.Wheels.STILL, light, false);
		pose.popPose();
	}

	@Override
	public void getExtents(Consumer<Vector3fc> output) {
		PoseStack pose = new PoseStack();
		place(pose);
		pose.rotate(Axis.YP.rotationDegrees(180));
		for (int i = 0; i < 8; i++) output.accept(pose.last().pose().transformPosition(bounds[i & 1].x, bounds[i >> 1 & 1].y, bounds[i >> 2].z, new Vector3f()));
	}

	@Override
	public Void extractArgument(ItemStack stack) {
		return null;
	}

	public record Unbaked(String car) implements SpecialModelRenderer.Unbaked<Void> {
		public static final MapCodec<Unbaked> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			Codec.STRING.fieldOf("car").forGetter(Unbaked::car)).apply(i, Unbaked::new));

		@Override
		public MapCodec<Unbaked> type() {
			return MAP_CODEC;
		}

		@Override
		public CarItemRenderer bake(SpecialModelRenderer.BakingContext context) {
			return new CarItemRenderer(CarMesh.of(Car.Kind.byName(car), true));
		}
	}
}
