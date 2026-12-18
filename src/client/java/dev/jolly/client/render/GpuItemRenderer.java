package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;
import dev.jolly.JollyMod;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.special.SpecialModelRenderers;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3fc;

import java.util.function.Consumer;

/**
 * The 3D Radeon RX 9070 XT item (Blender model "gpu") with spinning fans. Item JSON: type jollymod:gpu.
 * Hands and the world draw it every frame; the argument changes every tick so inventory icons spin too.
 */
public class GpuItemRenderer implements SpecialModelRenderer<Integer> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(JollyMod.id("gpu"), "main");
	public static JollyModel MODEL;
	private static final int FULL_BRIGHT = 0xF000F0;

	/** The card at a given fan angle; glowPass draws only the red light strips. */
	static final class Card extends Model<Float> {
		private final ModelPart[] fans;
		private final boolean glowPass;

		Card(ModelPart root, boolean glowPass) {
			super(root, RenderTypes::entityCutout);
			this.fans = new ModelPart[] {MODEL.find(root, "gpu_fan0"), MODEL.find(root, "gpu_fan1"), MODEL.find(root, "gpu_fan2")};
			this.glowPass = glowPass;
		}

		@Override
		public void setupAnim(Float angle) {
			super.setupAnim(angle);
			for (int i = 0; i < fans.length; i++) fans[i].yRot = angle + i;
			MODEL.setGlowPass(root(), glowPass);
		}
	}

	private final Card body, glow;

	private GpuItemRenderer(Card body, Card glow) {
		this.body = body;
		this.glow = glow;
	}

	public static void register() {
		SpecialModelRenderers.ID_MAPPER.put(JollyMod.id("gpu"), Unbaked.MAP_CODEC);
	}

	private static void place(PoseStack pose) {
		// centred in the item's block space, lying flat with the fans up and the long side along X
		pose.translate(0.5F, 0.44F, 0.5F);
		pose.rotate(com.mojang.math.Axis.YP.rotationDegrees(90));
	}

	@Override
	public void submit(Integer tick, PoseStack pose, SubmitNodeCollector collector, int light, int overlay, boolean foil, int outlineColor) {
		float angle = (Util.getMillis() % 3_600_000L) / 1000F * 18F; // about 3 turns a second
		pose.pushPose();
		place(pose);
		collector.submitModel(body, angle, pose, MODEL.texture, light, overlay, outlineColor);
		collector.submitModel(glow, angle, pose, MODEL.texture, FULL_BRIGHT, overlay, outlineColor);
		pose.popPose();
	}

	@Override
	public void getExtents(Consumer<Vector3fc> output) {
		PoseStack pose = new PoseStack();
		place(pose);
		body.root().getExtentsForGui(pose, output);
	}

	@Override
	public Integer extractArgument(ItemStack stack) {
		return (int) (Util.getMillis() / 50L); // a new value every tick, so the cached inventory icon is redrawn
	}

	public record Unbaked() implements SpecialModelRenderer.Unbaked<Integer> {
		public static final MapCodec<Unbaked> MAP_CODEC = MapCodec.unit(new Unbaked());

		@Override
		public MapCodec<Unbaked> type() {
			return MAP_CODEC;
		}

		@Override
		public GpuItemRenderer bake(SpecialModelRenderer.BakingContext context) {
			return new GpuItemRenderer(new Card(context.entityModelSet().bakeLayer(LAYER), false),
				new Card(context.entityModelSet().bakeLayer(LAYER), true));
		}
	}
}
