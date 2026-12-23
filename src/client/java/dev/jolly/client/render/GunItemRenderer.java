package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.jolly.JollyMod;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.special.SpecialModelRenderers;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.Arrays;
import java.util.function.Consumer;

/** A gun in the inventory, on the ground and in a frame (in somebody's hands: GunPose). Item JSON: type jollymod:gun, gun: its id. */
public class GunItemRenderer implements SpecialModelRenderer<Void> {
	private final CarMesh mesh;
	private final Vector3f[] bounds;
	private final float scale;
	private final Matrix4f[] moves;
	private final boolean[] shown;

	private GunItemRenderer(CarMesh mesh) {
		this.mesh = mesh;
		this.bounds = mesh.bounds();
		this.scale = 0.98F / Math.max(0.6F, bounds[1].z - bounds[0].z); // a pistol stays smaller than a rifle
		moves = new Matrix4f[mesh.centres.length];
		Arrays.setAll(moves, i -> new Matrix4f());
		shown = new boolean[moves.length];
		Arrays.fill(shown, true);
		shown[GunPose.SHELL] = false;
	}

	public static void register() {
		SpecialModelRenderers.ID_MAPPER.put(JollyMod.id("gun"), Unbaked.MAP_CODEC);
	}

	private void place(PoseStack pose) {
		pose.translate(0.5F, 0.5F, 0.5F);
		pose.scale(scale, scale, scale);
		pose.translate(0, -(bounds[0].y + bounds[1].y) / 2, -(bounds[0].z + bounds[1].z) / 2);
	}

	@Override
	public void submit(Void unused, PoseStack pose, SubmitNodeCollector collector, int light, int overlay, boolean foil, int outlineColor) {
		pose.pushPose();
		place(pose);
		mesh.submit(pose, collector, moves, shown, light, false);
		pose.popPose();
	}

	@Override
	public void getExtents(Consumer<Vector3fc> output) {
		PoseStack pose = new PoseStack();
		place(pose);
		for (int i = 0; i < 8; i++) output.accept(pose.last().pose().transformPosition(bounds[i & 1].x, bounds[i >> 1 & 1].y, bounds[i >> 2].z, new Vector3f()));
	}

	@Override
	public Void extractArgument(ItemStack stack) {
		return null;
	}

	public record Unbaked(String gun) implements SpecialModelRenderer.Unbaked<Void> {
		public static final MapCodec<Unbaked> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			Codec.STRING.fieldOf("gun").forGetter(Unbaked::gun)).apply(i, Unbaked::new));

		@Override
		public MapCodec<Unbaked> type() {
			return MAP_CODEC;
		}

		@Override
		public GunItemRenderer bake(SpecialModelRenderer.BakingContext context) {
			return new GunItemRenderer(CarMesh.named("gun_" + gun));
		}
	}
}
